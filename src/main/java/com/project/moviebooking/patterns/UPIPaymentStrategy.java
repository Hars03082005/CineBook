package com.project.moviebooking.patterns;

import org.springframework.stereotype.Component;

/**
 * UPI Payment Strategy
 * SOLID: O (Open/Closed) — NEW payment type added as NEW class, no existing code changed
 */
@Component
public class UPIPaymentStrategy implements PaymentStrategy {


    @Override
    public String getMethodName() { return "UPI"; }

    @Override
    public boolean validate(String details) {
        // UPI ID must contain @ symbol
        return details != null && details.contains("@");
    }
}
