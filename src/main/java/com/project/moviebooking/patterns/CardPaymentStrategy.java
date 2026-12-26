package com.project.moviebooking.patterns;

import org.springframework.stereotype.Component;


@Component
public class CardPaymentStrategy implements PaymentStrategy {

    @Override
    public String getMethodName() {
        return "CARD";
    }

    @Override
    public boolean validate(String details) {
        return "DEMO_CARD".equals(details);
    }
}
