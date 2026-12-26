package com.project.moviebooking;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.project.moviebooking.model.*;
import com.project.moviebooking.repository.*;
import com.project.moviebooking.service.BookingHoldExpiration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "jwt.secret=integration-test-only-secret-at-least-32-bytes",
        "cinebook.expiration-scan-ms=3600000",
        "cinebook.admin-email=operator@example.test",
        "cinebook.admin-password=integration-operator-password"
})
@AutoConfigureMockMvc
class MoviebookingApplicationTests {
    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        String host = System.getenv().getOrDefault("CINEBOOK_TEST_MONGO_HOST", "localhost:27028");
        String database = "cinebook_it_" + UUID.randomUUID().toString().replace("-", "");
        registry.add("spring.data.mongodb.uri", () -> "mongodb://" + host + "/" + database
                + "?replicaSet=rs0&directConnection=true&serverSelectionTimeoutMS=5000");
    }

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired MovieRepository movies;
    @Autowired TheatreRepository theatres;
    @Autowired ShowRepository shows;
    @Autowired SeatRepository seats;
    @Autowired BookingRepository bookings;
    @Autowired PaymentRepository payments;
    @Autowired TicketRepository tickets;
    @Autowired BookingHoldExpiration expiration;

    @Test
    void registrationCannotGrantAdminRole() throws Exception {
        String customer = customer();
        mvc.perform(get("/api/admin/bookings").header("Authorization", customer))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/admin/bookings").header("Authorization",
                        login("operator@example.test", "integration-operator-password")))
                .andExpect(status().isOk());
        mvc.perform(get("/api/bookings/my")).andExpect(status().isUnauthorized());
    }

    @Test
    void adminCanCreateACatalogEntryAndShowWithPublicSeatMap() throws Exception {
        String operator = login("operator@example.test", "integration-operator-password");
        var movie = mvc.perform(post("/api/admin/movies").header("Authorization", operator)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("title", "The Test Projection",
                                "genre", "Drama", "language", "English", "durationMinutes", 99))))
                .andExpect(status().isOk()).andReturn();
        Theatre theatre = new Theatre();
        theatre.setName("Fixture Theatre");
        theatres.save(theatre);
        String movieId = json.readTree(movie.getResponse().getContentAsString()).at("/data/id").asText();
        var show = mvc.perform(post("/api/admin/shows").header("Authorization", operator)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("movieId", movieId, "theatreId", theatre.getId(),
                                "showDate", LocalDate.now().plusDays(2), "showTime", "16:00", "price", 180))))
                .andExpect(status().isOk()).andReturn();
        String showId = json.readTree(show.getResponse().getContentAsString()).at("/data/id").asText();
        mvc.perform(get("/api/shows/" + showId + "/seats"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.availableCount").value(150))
                .andExpect(jsonPath("$.data.seats[0].bookedByUserId").doesNotExist());
        mvc.perform(get("/api/admin/reports/summary").header("Authorization", operator))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.metrics.simulatedNet").isNumber());
    }

    @Test
    void competingCustomersCanOnlyReserveOneSeatAndOtherSeatsRemainAvailable() throws Exception {
        Show show = show();
        String left = customer();
        String right = customer();
        var ready = new CountDownLatch(2);
        var start = new CountDownLatch(1);
        var executor = Executors.newFixedThreadPool(2);
        try {
            var first = executor.submit(() -> compete(ready, start, left, show, List.of("A1", "A2")));
            var second = executor.submit(() -> compete(ready, start, right, show, List.of("A1")));
            assertThat(ready.await(10, TimeUnit.SECONDS)).isTrue();
            start.countDown();
            assertThat(List.of(first.get(10, TimeUnit.SECONDS), second.get(10, TimeUnit.SECONDS)))
                    .containsExactlyInAnyOrder(201, 409);
        } finally {
            executor.shutdownNow();
        }

        List<Booking> saved = bookings.findByShowId(show.getId());
        assertThat(saved).hasSize(1);
        Booking winner = saved.get(0);
        assertThat(seats.findByShowId(show.getId()))
                .filteredOn(Seat::isBooked)
                .allMatch(seat -> winner.getId().equals(seat.getBookingId()))
                .extracting(Seat::getSeatNumber)
                .containsExactlyInAnyOrderElementsOf(winner.getSeatNumbers());
        assertThat(shows.findById(show.getId()).orElseThrow().getAvailableSeats())
                .isEqualTo(2 - winner.getSeatNumbers().size());
    }

    @Test
    void invalidBatchDoesNotPersistAnySeatOrBooking() throws Exception {
        Show show = show();
        String customer = customer();
        assertThat(reserve(customer, show, List.of("A1", "A1")).getResponse().getStatus()).isEqualTo(400);
        assertThat(reserve(customer, show, List.of("A1", "A9")).getResponse().getStatus()).isEqualTo(409);
        assertThat(bookings.findByShowId(show.getId())).isEmpty();
        assertThat(seats.findByShowId(show.getId())).noneMatch(Seat::isBooked);
        assertThat(shows.findById(show.getId()).orElseThrow().getAvailableSeats()).isEqualTo(2);
    }

    @Test
    void paymentTicketAndSimulatedRefundRespectBookingOwnership() throws Exception {
        Show show = show();
        String owner = customer();
        String stranger = customer();
        String id = dataId(reserve(owner, show, List.of("A1")));
        assertThat(pay(stranger, id).getResponse().getStatus()).isEqualTo(403);
        mvc.perform(post("/api/payments/process").header("Authorization", owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("bookingId", id, "paymentMethod", "CARD",
                                "simulateDecline", true))))
                .andExpect(status().isBadRequest());
        assertThat(payments.findByBookingId(id).orElseThrow().getStatus()).isEqualTo("FAILED");
        assertThat(bookings.findById(id).orElseThrow().getStatus()).isEqualTo("PENDING");
        var payment = pay(owner, id);
        assertThat(payment.getResponse().getStatus()).isEqualTo(200);
        assertThat(pay(owner, id).getResponse().getStatus()).isEqualTo(409);
        String ticketId = json.readTree(payment.getResponse().getContentAsString())
                .at("/data/ticket/id").asText();
        assertThat(ticketId).isNotBlank();
        mvc.perform(get("/api/tickets/" + ticketId)).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/tickets/" + ticketId).header("Authorization", stranger))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/bookings/" + id).header("Authorization", stranger))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/tickets/" + ticketId).header("Authorization", owner))
                .andExpect(status().isOk());
        mvc.perform(put("/api/bookings/" + id + "/cancel").header("Authorization", owner))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.status").value("CANCELLED"));
        assertThat(payments.findByBookingId(id).orElseThrow().getStatus()).isEqualTo("REFUNDED");
        assertThat(seats.findByShowId(show.getId())).noneMatch(Seat::isBooked);
    }

    @Test
    void simultaneousPaymentsCreateExactlyOnePaymentAndOneTicket() throws Exception {
        Show show = show();
        String owner = customer();
        String id = dataId(reserve(owner, show, List.of("A1")));
        var ready = new CountDownLatch(2);
        var start = new CountDownLatch(1);
        var executor = Executors.newFixedThreadPool(2);
        java.util.concurrent.Callable<Integer> request = () -> {
            ready.countDown();
            if (!start.await(10, TimeUnit.SECONDS)) {
                throw new IllegalStateException("Concurrent payments failed to start");
            }
            return pay(owner, id).getResponse().getStatus();
        };
        try {
            var first = executor.submit(request);
            var second = executor.submit(request);
            assertThat(ready.await(10, TimeUnit.SECONDS)).isTrue();
            start.countDown();
            assertThat(List.of(first.get(10, TimeUnit.SECONDS), second.get(10, TimeUnit.SECONDS)))
                    .containsExactlyInAnyOrder(200, 409);
        } finally {
            executor.shutdownNow();
        }
        assertThat(bookings.findById(id).orElseThrow().getStatus()).isEqualTo("CONFIRMED");
        assertThat(payments.findAll()).filteredOn(row -> id.equals(row.getBookingId())).hasSize(1);
        assertThat(tickets.findAll()).filteredOn(row -> id.equals(row.getBookingId())).hasSize(1);
    }

    @Test
    void expiredHoldRejectsPaymentAndCanBeReservedAgain() throws Exception {
        Show show = show();
        String owner = customer();
        String id = dataId(reserve(owner, show, List.of("A1")));
        Booking booking = bookings.findById(id).orElseThrow();
        booking.setHoldExpiresAt(LocalDateTime.now().minusSeconds(3));
        bookings.save(booking);

        assertThat(pay(owner, id).getResponse().getStatus()).isEqualTo(409);
        expiration.expireHolds();
        assertThat(bookings.findById(id).orElseThrow().getStatus()).isEqualTo("EXPIRED");
        String replacement = dataId(reserve(customer(), show, List.of("A1")));
        expiration.expireHolds();
        assertThat(seats.findByShowIdAndSeatNumber(show.getId(), "A1").orElseThrow().getBookingId())
                .isEqualTo(replacement);
    }

    private int compete(CountDownLatch ready, CountDownLatch start, String auth, Show show, List<String> selected)
            throws Exception {
        ready.countDown();
        if (!start.await(10, TimeUnit.SECONDS)) {
            throw new IllegalStateException("Concurrent requests failed to start");
        }
        return reserve(auth, show, selected).getResponse().getStatus();
    }

    private String customer() throws Exception {
        String email = UUID.randomUUID() + "@example.test";
        String password = "integration-customer-password";
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("name", "Demo Customer", "email", email,
                                "password", password, "role", "ADMIN"))))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.data.role").value("USER"));
        return login(email, password);
    }

    private String login(String email, String password) throws Exception {
        var result = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("email", email, "password", password))))
                .andExpect(status().isOk()).andReturn();
        return "Bearer " + json.readTree(result.getResponse().getContentAsString()).at("/data/token").asText();
    }

    private MvcResult reserve(String auth, Show show, List<String> selected) throws Exception {
        return mvc.perform(post("/api/bookings").header("Authorization", auth)
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("showId", show.getId(), "seatNumbers", selected))))
                .andReturn();
    }

    private MvcResult pay(String auth, String id) throws Exception {
        return mvc.perform(post("/api/payments/process").header("Authorization", auth)
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("bookingId", id, "paymentMethod", "CARD"))))
                .andReturn();
    }

    private String dataId(MvcResult result) throws Exception {
        assertThat(result.getResponse().getStatus()).isEqualTo(201);
        return json.readTree(result.getResponse().getContentAsString()).at("/data/id").asText();
    }

    private Show show() {
        Movie movie = new Movie();
        movie.setTitle("Fictional Feature");
        Theatre theatre = new Theatre();
        theatre.setName("Fictional Cinema");
        theatre.setCity("Bengaluru");
        Show show = new Show();
        show.setMovieId(movies.save(movie).getId());
        show.setTheatreId(theatres.save(theatre).getId());
        show.setShowDate(LocalDate.now().plusDays(2));
        show.setShowTime(LocalTime.NOON);
        show.setActive(true);
        show.setAvailableSeats(2);
        shows.save(show);
        for (String number : List.of("A1", "A2")) {
            Seat seat = new Seat();
            seat.setShowId(show.getId());
            seat.setSeatNumber(number);
            seat.setRow("A");
            seat.setSeatType("REGULAR");
            seat.setPrice(200);
            seats.save(seat);
        }
        return show;
    }
}
