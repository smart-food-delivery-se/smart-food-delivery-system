package com.smartfooddelivery.service;

import com.smartfooddelivery.domain.enums.OrderStatus;
import com.smartfooddelivery.domain.enums.PaymentStatus;
import com.smartfooddelivery.domain.model.Order;
import com.smartfooddelivery.domain.model.Payment;
import com.smartfooddelivery.domain.model.PriceBreakdown;
import com.smartfooddelivery.integration.PaymentProcessor;
import com.smartfooddelivery.repository.OrderRepository;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.NoSuchElementException;
import java.util.UUID;

/** Records one cash-payment request without treating acceptance as cash collection. */
public final class PaymentService {

    /** Decimal places required for an already-finalized bill. */
    private static final int MONETARY_SCALE = 2;

    /** Order lookup and persistence boundary. */
    private final OrderRepository orders;

    /** Cash request acceptance boundary. */
    private final PaymentProcessor processor;

    /**
     * Creates cash-payment coordination with explicit dependencies.
     *
     * @param orders non-null order repository
     * @param processor non-null payment processor
     * @throws IllegalArgumentException if a dependency is null
     */
    public PaymentService(OrderRepository orders, PaymentProcessor processor) {
        if (orders == null || processor == null) {
            throw new IllegalArgumentException("Order repository and payment processor must not be null.");
        }
        this.orders = orders;
        this.processor = processor;
    }

    /**
     * Processes an existing priced order's cash request. Acceptance leaves the
     * payment PENDING; rejection records FAILED. A processor exception propagates
     * before any payment is attached or saved. This method never confirms collection.
     *
     * @param orderId non-null order identifier
     * @return the attached and persisted PENDING or FAILED payment
     * @throws IllegalArgumentException if the order ID is null
     * @throws NoSuchElementException if the order is missing
     * @throws IllegalStateException if the order is delivered, already has a payment,
     *         lacks valid finalized pricing, or the processor changes payment state
     */
    public Payment processCash(UUID orderId) {
        if (orderId == null) {
            throw new IllegalArgumentException("Order id must not be null.");
        }
        Order order = orders.findById(orderId)
                .orElseThrow(() -> new NoSuchElementException("Order " + orderId + " was not found."));
        if (!orderId.equals(order.getId())) {
            throw new IllegalStateException("Retrieved order must match the requested order id.");
        }
        if (order.getStatus() == OrderStatus.DELIVERED) {
            throw new IllegalStateException("Delivered orders cannot receive payment requests.");
        }
        if (order.getPayment().isPresent()) {
            throw new IllegalStateException("A payment is already attached to this order.");
        }
        PriceBreakdown pricing = order.getPriceBreakdown()
                .orElseThrow(() -> new IllegalStateException("Order must have pricing before payment."));
        BigDecimal amount = requireFinalizedPositiveTotal(pricing.getTotal());
        Payment payment = new Payment(UUID.randomUUID(), orderId, amount);

        boolean accepted = processor.process(payment);
        if (payment.getStatus() != PaymentStatus.PENDING) {
            throw new IllegalStateException("Cash request processing must not change payment status.");
        }
        if (!accepted) {
            payment.markFailed();
        }
        order.attachPayment(payment);
        orders.save(order);
        return payment;
    }

    /** Validates finalized pricing without changing the agreed bill by rounding again. */
    private static BigDecimal requireFinalizedPositiveTotal(BigDecimal total) {
        if (total == null || total.signum() <= 0) {
            throw new IllegalStateException("Payment total must be positive.");
        }
        try {
            return total.setScale(MONETARY_SCALE, RoundingMode.UNNECESSARY);
        } catch (ArithmeticException exception) {
            throw new IllegalStateException("Payment total must already be finalized to cents.", exception);
        }
    }
}
