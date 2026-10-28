package com.smartfooddelivery.integration;

import com.smartfooddelivery.domain.enums.PaymentStatus;
import com.smartfooddelivery.domain.model.Payment;

/**
 * Accepts pending cash-payment requests without confirming cash collection.
 * The future payment service owns duplicate-request checks, failure recording,
 * and collection confirmation.
 */
public class CashPaymentProcessor implements PaymentProcessor {

    /**
     * Accepts a pending payment whose amount was validated on construction.
     * The payment status remains unchanged, including when a request is rejected.
     *
     * @param payment payment request to process
     * @return true for a PENDING payment; false for a PAID or FAILED payment
     * @throws IllegalArgumentException if payment is null
     */
    @Override
    public boolean process(Payment payment) {
        if (payment == null) {
            throw new IllegalArgumentException("Payment must not be null.");
        }
        return payment.getStatus() == PaymentStatus.PENDING;
    }
}
