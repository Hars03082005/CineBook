package com.project.moviebooking.patterns;

import org.springframework.stereotype.Component;

@Component
public class PaymentGatewayAdapter implements PaymentGateway {

    // Local simulator with a different transaction interface
    private final ExternalPaymentAPI externalAPI;

    // Fixed merchant ID for our CineBook system
    private static final String MERCHANT_ID = "CINEBOOK_MERCHANT_001";

    public PaymentGatewayAdapter() {
        this.externalAPI = new ExternalPaymentAPI();
    }

    /**
     * ADAPTER: translates our processPayment() call
     * → ExternalPaymentAPI.initiateTransaction()
     *
     * Our interface:  processPayment(userId, amount, method)
     * External API:   initiateTransaction(merchantId, customerId, rupees, mode)
     */
    @Override
    public String processPayment(String userId, double amount, String method) {

        // ── TRANSLATION: our params → external API params ──
        String merchantId = MERCHANT_ID;
        String customerId = "CUST_" + userId;
        String externalMode = translatePaymentMode(method);  // translate naming

        // ── CALL external incompatible API ──
        String externalResponse = externalAPI.initiateTransaction(
                merchantId, customerId, amount, externalMode);

        // ── TRANSLATE response back to our format ──
        if (externalResponse != null && externalResponse.startsWith("TXN_SUCCESS_")) {
            String txnId = externalResponse.replace("TXN_SUCCESS_", "");
            return txnId;
        }

        return null;
    }

    /**
     * ADAPTER: translates our refundPayment() call
     * → ExternalPaymentAPI.reverseTransaction()
     */
    @Override
    public boolean refundPayment(String transactionId) {
        return externalAPI.reverseTransaction(transactionId);
    }

    /**
     * ADAPTER: translates our getPaymentStatus() call
     * → ExternalPaymentAPI.fetchTransactionStatus()
     */
    @Override
    public String getPaymentStatus(String transactionId) {
        String externalStatus = externalAPI.fetchTransactionStatus(transactionId);

        // Translate external status to our enum-like strings
        return switch (externalStatus) {
            case "COMPLETED" -> "SUCCESS";
            case "PENDING"   -> "PENDING";
            default          -> "FAILED";
        };
    }

    /**
     * TRANSLATION helper: maps our payment method names to external API's naming
     * External API uses: "NET_BANKING", "CREDIT", "EWALLET"
     * Our system uses:   "UPI", "CARD", "WALLET"
     */
    private String translatePaymentMode(String ourMethod) {
        return switch (ourMethod.toUpperCase()) {
            case "UPI"                          -> "NET_BANKING";
            case "CREDIT_CARD", "DEBIT_CARD",
                 "CARD"                         -> "CREDIT";
            case "WALLET"                       -> "EWALLET";
            default                             -> "NET_BANKING";
        };
    }
}
