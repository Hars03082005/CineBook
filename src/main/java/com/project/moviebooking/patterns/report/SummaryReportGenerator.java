package com.project.moviebooking.patterns.report;

import com.project.moviebooking.model.Booking;
import com.project.moviebooking.model.Report;
import com.project.moviebooking.repository.BookingRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Pattern: Strategy (concrete report strategy)
 */
@Component
@RequiredArgsConstructor
public class SummaryReportGenerator implements ReportGenerator {
    private final BookingRepository bookingRepository;
    private final com.project.moviebooking.repository.PaymentRepository payments;
    private final com.project.moviebooking.repository.SeatRepository seats;

    @Override
    public String type() {
        return "summary";
    }

    @Override
    public Report generate() {
        List<Booking> bookings = bookingRepository.findAll();
        long confirmed = bookings.stream().filter(b -> "CONFIRMED".equals(b.getStatus())).count();
        long cancelled = bookings.stream().filter(b -> "CANCELLED".equals(b.getStatus())).count();

        Map<String, Object> metrics = new LinkedHashMap<>();
        metrics.put("totalBookings", bookings.size());
        metrics.put("confirmedBookings", confirmed);
        metrics.put("cancelledBookings", cancelled);
        var ledger = payments.findAll();
        double gross = ledger.stream().filter(entry -> "SUCCESS".equals(entry.getStatus())
                        || "REFUNDED".equals(entry.getStatus()))
                .mapToDouble(com.project.moviebooking.model.Payment::getTotalAmount).sum();
        double refunded = ledger.stream().filter(entry -> "REFUNDED".equals(entry.getStatus()))
                .mapToDouble(com.project.moviebooking.model.Payment::getRefundAmount).sum();
        long totalSeats = seats.count();
        metrics.put("reservedSeats", seats.countByBooked(true));
        metrics.put("totalSeats", totalSeats);
        metrics.put("simulatedGross", gross);
        metrics.put("simulatedRefunds", refunded);
        metrics.put("simulatedNet", gross - refunded);
        var trend = bookings.stream().filter(booking -> booking.getBookingTime() != null)
                .collect(java.util.stream.Collectors.groupingBy(
                        booking -> booking.getBookingTime().toLocalDate().toString(),
                        java.util.TreeMap::new, java.util.stream.Collectors.counting()));
        metrics.put("bookingsByDate", trend);

        return new Report("Booking and Revenue Summary", LocalDateTime.now(), metrics);
    }
}
