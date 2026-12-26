package com.project.moviebooking;

import com.project.moviebooking.model.Booking;
import com.project.moviebooking.model.Show;
import com.project.moviebooking.patterns.CardPaymentStrategy;
import com.project.moviebooking.patterns.TicketFactory;
import com.project.moviebooking.patterns.VIPTicket;
import com.project.moviebooking.patterns.chain.BookingStatusHandler;
import com.project.moviebooking.patterns.chain.CancellationChain;
import com.project.moviebooking.patterns.chain.ShowTimePassedHandler;
import com.project.moviebooking.patterns.chain.WithinTwoHoursHandler;
import com.project.moviebooking.service.RefundService;
import java.time.LocalDateTime;
import com.project.moviebooking.patterns.state.BookingContext;
import com.project.moviebooking.patterns.state.InvalidStateTransitionException;
import com.project.moviebooking.service.PricingService;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.*;

class BookingRulesTest {
    @Test
    void terminalStatesCannotBeConfirmed() {
        BookingContext lifecycle = new BookingContext();
        assertThat(lifecycle.transition("PENDING", "CONFIRMED")).isEqualTo("CONFIRMED");
        for (String terminal : List.of("CANCELLED", "EXPIRED", "CONFIRMED")) {
            assertThatThrownBy(() -> lifecycle.transition(terminal, "CONFIRMED"))
                    .isInstanceOf(InvalidStateTransitionException.class);
        }
    }

    @Test
    void pricingIncludesPerSeatFee() {
        PricingService pricing = new PricingService();
        assertThat(pricing.calculateConvenienceFee(2)).isEqualTo(40);
        assertThat(pricing.calculateTotal(500, 2)).isEqualTo(540);
    }

    @Test
    void ticketFactoryUsesStoredCategoryAndCopiesBookingReference() {
        Booking booking = new Booking();
        booking.setId("reference");
        booking.setSeatNumbers(List.of("J1"));
        booking.setTotalAmount(420);
        var ticket = new TicketFactory().createTicket("VIP", booking, "Fictional Film",
                "Demo Cinema", "2030-01-01", "12:00", "Demo Customer");
        assertThat(ticket).isInstanceOf(VIPTicket.class);
        assertThat(ticket.getTicketCode()).startsWith("VIP-");
        assertThat(ticket.getSeatNumbers()).containsExactly("J1");
        assertThat(ticket.getBookingId()).isEqualTo("reference");
        assertThat(ticket.getTotalAmount()).isEqualTo(420);
    }

    @Test
    void refundPolicyUsesBookingTotalAndShowtime() {
        RefundService refunds = new RefundService(new CancellationChain(List.of(
                new BookingStatusHandler(), new ShowTimePassedHandler(), new WithinTwoHoursHandler())));
        Booking booking = new Booking();
        booking.setStatus("CONFIRMED");
        booking.setTotalAmount(440);
        Show show = new Show();
        LocalDateTime start = LocalDateTime.now().plusHours(3);
        show.setShowDate(start.toLocalDate());
        show.setShowTime(start.toLocalTime());
        assertThat(refunds.evaluate(booking, show).getRefundAmount()).isEqualTo(220);

        start = LocalDateTime.now().plusMinutes(30);
        show.setShowDate(start.toLocalDate());
        show.setShowTime(start.toLocalTime());
        assertThat(refunds.evaluate(booking, show).getRefundAmount()).isZero();
    }

    @Test
    void simulatedCardValidationAcceptsOnlyItsDemoToken() {
        CardPaymentStrategy card = new CardPaymentStrategy();
        assertThat(card.validate("DEMO_CARD")).isTrue();
        assertThat(card.validate(null)).isFalse();
        assertThat(card.validate("invalid")).isFalse();
    }
}
