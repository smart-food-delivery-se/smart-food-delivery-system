package com.smartfooddelivery.integration;

import com.smartfooddelivery.domain.model.Payment;

/**
 * Defines the payment-processing boundary used by application services.
 */
public interface PaymentProcessor {

    /**
     * Processes a payment request. Acceptance alone does not confirm collection.
     *
     * @param payment payment request to process
     * @return true if the request is accepted; false if it is rejected
     * @throws IllegalArgumentException if payment is null
     */
    boolean process(Payment payment);
}
