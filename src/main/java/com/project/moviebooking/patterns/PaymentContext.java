package com.project.moviebooking.patterns;

import com.project.moviebooking.patterns.proxy.PaymentProxy;
import org.springframework.stereotype.Component;

/** Selects and validates a demo payment method before invoking the simulated gateway. */
@Component
public class PaymentContext {
    private final PaymentStrategyFactory strategyFactory;
    private final PaymentProxy paymentGateway;

    public PaymentContext(PaymentStrategyFactory strategyFactory, PaymentProxy paymentGateway) {
        this.strategyFactory = strategyFactory;
        this.paymentGateway = paymentGateway;
    }

    public String executePayment(String method, String userId, double amount, String details) {
        PaymentStrategy strategy = strategyFactory.getStrategy(method);
        if (!strategy.validate(details)) {
            return null;
        }
        return paymentGateway.processPayment(userId, amount, method);
    }
}
