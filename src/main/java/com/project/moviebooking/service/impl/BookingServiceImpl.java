package com.project.moviebooking.service.impl;

import com.project.moviebooking.dto.BookingRequest;
import com.project.moviebooking.dto.CancellationPreview;
import com.project.moviebooking.model.*;
import com.project.moviebooking.patterns.*;
import com.project.moviebooking.patterns.builder.BookingBuilder;
import com.project.moviebooking.patterns.state.BookingContext;
import com.project.moviebooking.repository.*;
import com.project.moviebooking.service.BookingService;
import com.project.moviebooking.service.PricingService;
import com.project.moviebooking.service.RefundService;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;
import org.bson.types.ObjectId;
import org.springframework.context.ApplicationEventPublisher;
import com.project.moviebooking.service.UserProfileService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class BookingServiceImpl implements BookingService {

    private final BookingRepository  bookingRepository;
    private final ShowRepository     showRepository;
    private final SeatRepository     seatRepository;
    private final MovieRepository    movieRepository;
    private final TheatreRepository  theatreRepository;
    private final TicketRepository   ticketRepository;
    private final TicketFactory      ticketFactory;        // FACTORY Pattern
    private final UserProfileService userProfileService;
    private final PaymentRepository  paymentRepository;
    private final PricingService pricingService;
    private final RefundService refundService;
    private final ApplicationEventPublisher events;

    @Value("${cinebook.hold-minutes}")
    private int holdMinutes;

    private final BookingContext bookingContext = new BookingContext();

    // ─────────────────────────────────────────────────────────────
    // CREATE BOOKING — Atomic seat locking (all-or-nothing)
    // ─────────────────────────────────────────────────────────────
    @Override
    @Transactional
    public Booking createBooking(BookingRequest request, String userId) {

        Show show = showRepository.findById(request.getShowId())
                .orElseThrow(() -> new RuntimeException("Show not found: " + request.getShowId()));

        if (!show.isActive())
            throw new RuntimeException("This show is no longer available.");

        LocalDateTime showStart = LocalDateTime.of(show.getShowDate(), show.getShowTime());
        if (!showStart.isAfter(LocalDateTime.now())) {
            throw new RuntimeException("Cannot book seats for a show that has already started/passed.");
        }

        List<String> requested = request.getSeatNumbers();
        if (requested == null || requested.isEmpty())
            throw new RuntimeException("Please select at least one seat.");
        if (requested.size() > 8)
            throw new RuntimeException("Cannot book more than 8 seats at once.");

        Set<String> uniqueSeats = Set.copyOf(requested);
        if (uniqueSeats.size() != requested.size()) {
            throw new IllegalArgumentException("Duplicate seat numbers are not allowed.");
        }
        List<Seat> seats = seatRepository.findByShowIdAndSeatNumberIn(show.getId(), requested);
        if (seats.size() != requested.size() || seats.stream().anyMatch(Seat::isBooked)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Some selected seats are unavailable.");
        }
        double totalAmount = seats.stream().mapToDouble(Seat::getPrice).sum();
        // ── PHASE 4: Create PENDING booking ──
        double convenienceFee = pricingService.calculateConvenienceFee(requested.size());
        Booking booking = new BookingBuilder()
            .setUser(userId)
            .setShow(show.getId())
            .setMovie(show.getMovieId())
            .setTheatre(show.getTheatreId())
            .setSeats(requested)
            .setConvenienceFee(convenienceFee)
            .setTotalAmount(pricingService.calculateTotal(totalAmount, requested.size()))
            .setPaymentTimeoutMinutes(holdMinutes)
            .build();

        // Use the same reservation identity on each seat and the booking.
        booking.setId(new ObjectId().toHexString());
        if (booking.getHoldExpiresAt().isAfter(showStart)) {
            booking.setHoldExpiresAt(showStart);
        }
        for (Seat seat : seats) {
            seat.hold(userId);
            seat.setBookingId(booking.getId());
        }
        seatRepository.saveAll(seats);
        refreshAvailability(show);
        return bookingRepository.save(booking);
    }

    // ─────────────────────────────────────────────────────────────
    // CONFIRM BOOKING — called after payment success
    // ─────────────────────────────────────────────────────────────
    @Override
    @Transactional
    public Ticket confirmBookingAndIssueTicket(String bookingId, String paymentId, String userEmail) {

        Booking booking = bookingRepository.findById(bookingId)
                .orElseThrow(() -> new RuntimeException("Booking not found: " + bookingId));
        requirePayable(booking);
        booking.setStatus(bookingContext.transition(booking.getStatus(), "CONFIRMED"));
        booking.setBookingState("TicketBooked");
        booking.setPaymentState("PaymentSuccess");
        booking.setCancellationState("TicketBooked");
        booking.setPaymentId(paymentId);
        bookingRepository.save(booking);

        Show    show    = showRepository.findById(booking.getShowId()).orElseThrow();
        Movie   movie   = movieRepository.findById(booking.getMovieId()).orElseThrow();
        Theatre theatre = theatreRepository.findById(booking.getTheatreId()).orElseThrow();

        String userName = "Guest";
        try { userName = userProfileService.getUserById(booking.getUserId()).getName(); }
        catch (Exception ignored) {}

        // ── FACTORY PATTERN: create correct ticket type ──
        List<Seat> bookedSeats = seatRepository.findByShowIdAndSeatNumberIn(
                booking.getShowId(), booking.getSeatNumbers());
        String category = bookedSeats.stream().anyMatch(seat -> "VIP".equals(seat.getSeatType())) ? "VIP"
                : bookedSeats.stream().anyMatch(seat -> "PREMIUM".equals(seat.getSeatType())) ? "PREMIUM"
                : "REGULAR";
        AbstractTicket abstractTicket = ticketFactory.createTicket(
                category, booking,
                movie.getTitle(),
                theatre.getName() + " — " + theatre.getCity(),
                show.getShowDate().toString(),
                show.getShowTime().toString(),
                userName
        );

        Ticket ticket = new Ticket();
        ticket.setBookingId(booking.getId());
        ticket.setUserId(booking.getUserId());
        ticket.setUserName(abstractTicket.getUserName());
        ticket.setMovieTitle(abstractTicket.getMovieTitle());
        ticket.setTheatreName(abstractTicket.getTheatreName());
        ticket.setShowDate(abstractTicket.getShowDate());
        ticket.setShowTime(abstractTicket.getShowTime());
        ticket.setSeatNumbers(abstractTicket.getSeatNumbers());
        ticket.setTotalAmount(abstractTicket.getTotalAmount());
        ticket.setTicketCode(abstractTicket.getTicketCode());
        ticket.setQrCode("CINEBOOK|" + booking.getId() + "|" + abstractTicket.getTicketCode());
        ticket.setStatus("VALID");
        ticket.setIssuedAt(abstractTicket.getIssuedAt());

        Ticket savedTicket = ticketRepository.save(ticket);

        events.publishEvent(new BookingCompleted(booking, savedTicket, userEmail));
        return savedTicket;
    }

    // ─────────────────────────────────────────────────────────────
    // CANCEL BOOKING
    // ─────────────────────────────────────────────────────────────
    @Override
    @Transactional
    public Booking cancelBooking(String bookingId, String userId) {
        Booking booking = bookingRepository.findById(bookingId)
                .orElseThrow(() -> new RuntimeException("Booking not found"));

        if (!booking.getUserId().equals(userId))
            throw new org.springframework.security.access.AccessDeniedException("Unauthorized to cancel this booking.");
        if ("CANCELLED".equals(booking.getStatus()))
            throw new RuntimeException("Booking already cancelled.");
        if ("EXPIRED".equals(booking.getStatus()))
            throw new RuntimeException("Booking already expired.");

        booking.setCancellationState("CancellationRequested");
        CancellationPreview preview = getCancellationPreview(bookingId, userId);
        booking.setCancellationState("CheckingPolicy");
        if (!preview.isCancellable()) {
            throw new RuntimeException(preview.getReason());
        }

        booking.setCancellationState("CancellationApproved");

        releaseSeatsForBooking(booking);

        // Cancel ticket
        ticketRepository.findByBookingId(bookingId).ifPresent(t -> {
            t.setStatus("CANCELLED");
            ticketRepository.save(t);
        });

        paymentRepository.findByBookingId(bookingId).ifPresent(payment -> {
            booking.setCancellationState("RefundProcessing");
            double refundAmount = preview.getRefundAmount();
            payment.setRefundAmount(refundAmount);
            payment.setRefundStatus("PROCESSED");
            payment.setRefundReason(preview.getReason());
            payment.setStatus("REFUNDED");
            paymentRepository.save(payment);
        });

        booking.setStatus(bookingContext.transition(booking.getStatus(), "CANCELLED"));
        booking.setCancellationState("CancellationCompleted");
        return bookingRepository.save(booking);
    }

    @Override
    public CancellationPreview getCancellationPreview(String bookingId, String userId) {
        Booking booking = bookingRepository.findById(bookingId)
                .orElseThrow(() -> new RuntimeException("Booking not found"));

        if (!booking.getUserId().equals(userId)) {
            throw new org.springframework.security.access.AccessDeniedException("Unauthorized to view cancellation policy for this booking.");
        }

        Show show = showRepository.findById(booking.getShowId())
                .orElseThrow(() -> new RuntimeException("Show not found for this booking."));

        return refundService.evaluate(booking, show);
    }

    public static void requirePayable(Booking booking) {
        if (!"PENDING".equals(booking.getStatus()) || booking.getHoldExpiresAt() == null
                || !booking.getHoldExpiresAt().isAfter(LocalDateTime.now())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "This booking has no active payment hold.");
        }
    }

    @Transactional
    public void expireBooking(String id) {
        bookingRepository.findById(id)
                .filter(b -> "PENDING".equals(b.getStatus()))
                .filter(b -> b.getHoldExpiresAt() != null && !b.getHoldExpiresAt().isAfter(LocalDateTime.now()))
                .ifPresent(booking -> {
                    releaseSeatsForBooking(booking);
                    booking.setStatus(bookingContext.transition(booking.getStatus(), "EXPIRED"));
                    booking.setPaymentState("PaymentFailed");
                    bookingRepository.save(booking);
                });
    }

    private void releaseSeatsForBooking(Booking booking) {
        // Legacy seats have a user ID but no reservation ID. Release only unambiguous matches.
        List<Booking> competitors = bookingRepository.findByShowId(booking.getShowId()).stream()
                .filter(other -> !booking.getId().equals(other.getId()))
                .filter(other -> "PENDING".equals(other.getStatus()) || "CONFIRMED".equals(other.getStatus()))
                .toList();
        List<Seat> seats = seatRepository.findByShowIdAndSeatNumberIn(
                booking.getShowId(), booking.getSeatNumbers()).stream()
                .filter(seat -> booking.getId().equals(seat.getBookingId())
                        || (seat.getBookingId() == null && seat.isBooked()
                        && booking.getUserId().equals(seat.getBookedByUserId())
                        && competitors.stream().noneMatch(other -> other.getSeatNumbers().contains(seat.getSeatNumber()))))
                .toList();
        seats.forEach(Seat::release);
        seatRepository.saveAll(seats);
        showRepository.findById(booking.getShowId()).ifPresent(this::refreshAvailability);
    }

    private void refreshAvailability(Show show) {
        List<Seat> seats = seatRepository.findByShowId(show.getId());
        List<String> booked = seats.stream().filter(Seat::isBooked).map(Seat::getSeatNumber).toList();
        show.setBookedSeats(booked);
        show.setAvailableSeats(seats.size() - booked.size());
        showRepository.save(show);
    }

    public record BookingCompleted(Booking booking, Ticket ticket, String email) {}

    @Override public Booking getBookingById(String id) {
        return bookingRepository.findById(id).orElseThrow(() -> new RuntimeException("Booking not found"));
    }
    @Override public List<Booking> getBookingsByUser(String userId) { return bookingRepository.findByUserId(userId); }
    @Override public Ticket getTicketByBookingId(String bookingId) {
        return ticketRepository.findByBookingId(bookingId).orElseThrow(() -> new RuntimeException("Ticket not found"));
    }
    @Override public Ticket getTicketById(String ticketId) {
        return ticketRepository.findById(ticketId).orElseThrow(() -> new RuntimeException("Ticket not found"));
    }
    @Override public List<Ticket> getTicketsByUser(String userId) { return ticketRepository.findByUserId(userId); }
    @Override public List<Booking> getAllBookings() { return bookingRepository.findAll(); }
}
