package com.smartfooddelivery.domain.model;

import com.smartfooddelivery.domain.enums.PaymentStatus;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * Payment information with a fixed amount and controlled status transitions.
 * Under Payment Policy v1.0, PAID records confirmed cash collection.
 */
public class Payment {

    /** Stable payment identifier. */
    private final UUID id;

    /** Identifier of the order being paid for. */
    private final UUID orderId;

    /** Strictly positive amount, preserved without implicit rounding. */
    private final BigDecimal amount;

    /** Current payment state; PAID and FAILED are terminal. */
    private PaymentStatus status;

    /**
     * Creates a pending payment with the supplied identifiers and amount.
     *
     * @param id non-null payment identifier
     * @param orderId non-null order identifier
     * @param amount strictly positive payment amount
     * @throws IllegalArgumentException if an identifier is null or the amount
     *         is null, zero, or negative
     */
    public Payment(UUID id, UUID orderId, BigDecimal amount) {
        if (id == null) {
            throw new IllegalArgumentException("Payment id must not be null.");
        }
        if (orderId == null) {
            throw new IllegalArgumentException("Order id must not be null.");
        }
        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("Payment amount must be positive.");
        }
        this.id = id;
        this.orderId = orderId;
        this.amount = amount;
        this.status = PaymentStatus.PENDING;
    }

    /**
     * Returns the current payment status.
     *
     * @return payment status
     */
    public PaymentStatus getStatus() {
        return status;
    }

    /**
     * Returns the fixed payment amount.
     *
     * @return payment amount
     */
    public BigDecimal getAmount() {
        return amount;
    }

    /** Allows Order to validate payment ownership without adding a public accessor. */
    boolean belongsToOrder(UUID candidateOrderId) {
        return orderId.equals(candidateOrderId);
    }

    /**
     * Records confirmed cash collection for a pending payment.
     * Accepting a cash-payment request alone does not authorize this transition.
     *
     * @throws IllegalStateException if the payment is already PAID or FAILED
     */
    public void markPaid() {
        requirePending();
        status = PaymentStatus.PAID;
    }

    /**
     * Records failure of a pending payment.
     *
     * @throws IllegalStateException if the payment is already PAID or FAILED
     */
    public void markFailed() {
        requirePending();
        status = PaymentStatus.FAILED;
    }

    /**
     * Guards both terminal states against subsequent transitions.
     *
     * @throws IllegalStateException if the payment is not PENDING
     */
    private void requirePending() {
        if (status != PaymentStatus.PENDING) {
            throw new IllegalStateException("Only a PENDING payment can change status.");
        }
    }
}
