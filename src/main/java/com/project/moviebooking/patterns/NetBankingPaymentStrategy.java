package com.project.moviebooking.patterns;

import org.springframework.stereotype.Component;


/**
 * Net banking payment strategy.
 */
@Component
public class NetBankingPaymentStrategy implements PaymentStrategy {


    @Override
    public String getMethodName() {
        return "NETBANKING";
    }

    @Override
    public boolean validate(String details) {
        return details != null && !details.isBlank();
    }
}
