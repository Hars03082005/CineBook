package com.project.moviebooking.service.impl;

import com.project.moviebooking.dto.PaymentRequest;
import com.project.moviebooking.model.Booking;
import com.project.moviebooking.model.Payment;
import com.project.moviebooking.patterns.PaymentContext;
import com.project.moviebooking.repository.BookingRepository;
import com.project.moviebooking.repository.PaymentRepository;
import com.project.moviebooking.repository.UserRepository;
import com.project.moviebooking.service.BookingService;
import com.project.moviebooking.service.PaymentService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

/**
 * PaymentServiceImpl — Handles payment processing
 * =================================================
 * SOLID: S — ONLY payment logic
 * SOLID: D — depends on BookingService (interface), PaymentContext (abstraction)
 *
 * DESIGN PATTERNS USED:
 *   Strategy → PaymentContext selects UPI/Card/Wallet at runtime
 *   Adapter  → PaymentGatewayAdapter wraps ExternalPaymentAPI (inside PaymentContext)
 * =================================================
 */
@Service
@RequiredArgsConstructor
public class PaymentServiceImpl implements PaymentService {

    private final PaymentRepository paymentRepository;
    private final BookingRepository bookingRepository;
    private final UserRepository    userRepository;

    // SOLID: D — interface injected
    private final BookingService    bookingService;
    private final PaymentContext    paymentContext;   // STRATEGY pattern

    /**
     * Full payment flow:
     * 1. Validate booking
     * 2. Execute payment via Strategy (UPI/Card/Wallet) + Adapter (ExternalAPI)
     * 3. On success → confirm booking + issue ticket (FactoryPattern inside BookingService)
     * 4. Save payment record to MongoDB
     */
    @Override
    @Transactional
    public Payment processPayment(PaymentRequest request, String userId) {

        Booking booking = bookingRepository.findById(request.getBookingId())
                .orElseThrow(() -> new RuntimeException(
                        "Booking not found: " + request.getBookingId()));

        if (!booking.getUserId().equals(userId)) {
            throw new org.springframework.security.access.AccessDeniedException("Not authorized to pay for this booking.");
        }
        BookingServiceImpl.requirePayable(booking);
        String detail = switch (request.getPaymentMethod()) {
            case "CARD" -> "DEMO_CARD";
            case "NET_BANKING" -> "Demo Bank";
            case "UPI" -> "demo@cinebook";
            case "WALLET" -> "Demo Wallet";
            default -> throw new IllegalArgumentException("Unsupported simulated payment method.");
        };

        // ── STRATEGY PATTERN: PaymentContext selects correct algorithm ──
        // ── ADAPTER PATTERN: runs through PaymentGatewayAdapter to ExternalPaymentAPI ──
        String transactionId = request.isSimulateDecline() ? null : paymentContext.executePayment(
                request.getPaymentMethod(), userId, booking.getTotalAmount(), detail);

        // ── Build payment record ──
        Payment payment = new Payment();
        paymentRepository.findByBookingId(booking.getId())
                .ifPresent(previous -> payment.setId(previous.getId()));
        payment.setBookingId(booking.getId());
        payment.setUserId(userId);
        payment.setBaseAmount(booking.getTotalAmount());
        payment.setTotalAmount(booking.getTotalAmount());
        payment.setPaymentMethod(request.getPaymentMethod());
        payment.setPaymentTime(LocalDateTime.now());

        if (transactionId != null) {
            payment.setStatus("SUCCESS");
            payment.setTransactionId(transactionId);
            Payment saved = paymentRepository.save(payment);

            booking.setPaymentState("PaymentSuccess");
            bookingRepository.save(booking);

            // Get user email for observer notification
            String userEmail = userRepository.findById(userId)
                    .map(u -> u.getEmail()).orElse("customer@cinebook.com");

            // ── Confirm booking + issue ticket via FACTORY PATTERN ──
            bookingService.confirmBookingAndIssueTicket(
                    booking.getId(), saved.getId(), userEmail);

            return saved;
        } else {
            payment.setStatus("FAILED");
            payment.setTransactionId("FAILED_" + System.currentTimeMillis());
            booking.setPaymentState("PaymentFailed");
            bookingRepository.save(booking);
            return paymentRepository.save(payment);
        }
    }

    @Override
    public Payment getPaymentByBookingId(String bookingId) {
        return paymentRepository.findByBookingId(bookingId)
                .orElseThrow(() -> new RuntimeException(
                        "Payment not found for booking: " + bookingId));
    }

    @Override
    public List<Payment> getPaymentsByUser(String userId) {
        return paymentRepository.findByUserId(userId);
    }

    @Override
    public Payment processRefund(String bookingId) {
        Payment payment = paymentRepository.findByBookingId(bookingId)
                .orElseThrow(() -> new RuntimeException(
                        "No payment for booking: " + bookingId));
        if ("SUCCESS".equals(payment.getStatus())) {
            payment.setStatus("REFUNDED");
            return paymentRepository.save(payment);
        }
        throw new RuntimeException("Only successful payments can be refunded.");
    }

}
