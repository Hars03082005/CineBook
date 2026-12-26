package com.project.moviebooking.patterns;

import com.project.moviebooking.model.Booking;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.UUID;

/** Creates a ticket subtype and assigns the reference used by the digital ticket. */
@Component
public class TicketFactory {

    /**
     * FACTORY METHOD — creates the right ticket type
     *
     * @param seatType  "REGULAR" | "PREMIUM" | "VIP"
     * @param booking   confirmed booking document
     * @param movieTitle   movie name for ticket display
     * @param theatreName  theatre name for ticket display
     * @param showDate     show date string
     * @param showTime     show time string
     * @param userName     ticket holder name
     * @return AbstractTicket (RegularTicket / PremiumTicket / VIPTicket)
     */
    public AbstractTicket createTicket(String seatType,
                                       Booking booking,
                                       String  movieTitle,
                                       String  theatreName,
                                       String  showDate,
                                       String  showTime,
                                       String  userName) {

        // ── FACTORY SWITCH — decides which class to instantiate ──
        AbstractTicket ticket = switch (seatType.toUpperCase()) {
            case "VIP" -> new VIPTicket();
            case "PREMIUM" -> new PremiumTicket();
            default        -> {
                System.out.println("🎟️ [FACTORY] Creating REGULAR ticket");
                yield new RegularTicket();
            }
        };

        // ── Populate common fields ──
        ticket.setBookingId(booking.getId());
        ticket.setUserId(booking.getUserId());
        ticket.setUserName(userName);
        ticket.setMovieTitle(movieTitle);
        ticket.setTheatreName(theatreName);
        ticket.setShowDate(showDate);
        ticket.setShowTime(showTime);
        ticket.setSeatNumbers(booking.getSeatNumbers());
        ticket.setTotalAmount(booking.getTotalAmount());
        ticket.setStatus("VALID");
        ticket.setIssuedAt(LocalDateTime.now());

        // ── Generate unique ticket code with type prefix ──
        String prefix = switch (seatType.toUpperCase()) {
            case "VIP"     -> "VIP";
            case "PREMIUM" -> "PRE";
            default        -> "REG";
        };
        ticket.setTicketCode(prefix + "-" +
                UUID.randomUUID().toString().replace("-", "")
                        .substring(0, 10).toUpperCase());

        System.out.println("✅ [FACTORY] Ticket created: " + ticket.getTicketCode() +
                " | Category: " + ticket.getTicketCategory() +
                " | Amount: ₹" + ticket.getTotalAmount());
        return ticket;
    }

}
