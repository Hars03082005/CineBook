package com.project.moviebooking.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/**
 * DTO: Payment request from payment page
 */
@Data
public class PaymentRequest {

    @NotBlank(message = "Booking ID is required")
    private String bookingId;

    @NotBlank(message = "Payment method is required")
    @jakarta.validation.constraints.Pattern(regexp = "UPI|CARD|WALLET|NET_BANKING")
    private String paymentMethod;  // UPI, CARD, WALLET, NET_BANKING

    private boolean simulateDecline;
}
