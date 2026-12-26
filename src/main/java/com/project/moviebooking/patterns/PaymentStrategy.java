package com.project.moviebooking.patterns;

/** Validates the fictional inputs for one simulated payment method. */
public interface PaymentStrategy {
    String getMethodName();

    boolean validate(String details);
}
