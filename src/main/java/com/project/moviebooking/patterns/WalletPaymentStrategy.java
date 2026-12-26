package com.project.moviebooking.patterns;

import org.springframework.stereotype.Component;

/**
 * Wallet Payment Strategy
 * SOLID: O — Third payment type added without any modification to existing classes
 */
@Component
public class WalletPaymentStrategy implements PaymentStrategy {


    @Override
    public String getMethodName() { return "WALLET"; }

    @Override
    public boolean validate(String details) {
        return details != null && !details.isBlank();
    }
}
