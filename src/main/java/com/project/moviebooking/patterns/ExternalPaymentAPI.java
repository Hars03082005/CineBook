package com.project.moviebooking.patterns;

/** Local stand-in with a different interface so the adapter has a concrete boundary. */
public class ExternalPaymentAPI {
    public String initiateTransaction(String merchantId, String customerId, double rupees, String mode) {
        return "TXN_SUCCESS_EXT_" + java.util.UUID.randomUUID();
    }

    public boolean reverseTransaction(String externalTxnId) {
        return true;
    }

    public String fetchTransactionStatus(String transactionId) {
        return "COMPLETED";
    }
}
