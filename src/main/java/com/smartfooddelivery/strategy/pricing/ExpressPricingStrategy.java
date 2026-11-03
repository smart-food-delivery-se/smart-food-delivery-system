package com.smartfooddelivery.strategy.pricing;

import com.smartfooddelivery.domain.model.Order;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;

/** Calculates one configured express surcharge without modifying the order. */
public final class ExpressPricingStrategy implements DynamicPricingStrategy {

    /** Unrounded configured charge for express delivery. */
    private final BigDecimal expressSurcharge;

    /**
     * Creates an express pricing strategy with a caller-supplied surcharge.
     *
     * @param expressSurcharge non-null, nonnegative express charge
     * @throws IllegalArgumentException if the surcharge is null or negative
     */
    public ExpressPricingStrategy(BigDecimal expressSurcharge) {
        if (expressSurcharge == null || expressSurcharge.signum() < 0) {
            throw new IllegalArgumentException("Express surcharge must not be null or negative.");
        }
        this.expressSurcharge = expressSurcharge;
    }

    @Override
    public boolean supports(Order order) {
        return order != null && order.requiresExpressPricing();
    }

    /**
     * Returns the configured surcharge finalized once to two decimal places.
     * Repeated calculations do not accumulate charges. The caller includes
     * the returned adjustment once when constructing the bill.
     *
     * @throws IllegalArgumentException if the order is missing or incompatible,
     *         the subtotal is null or negative, or the pricing instant is null
     */
    @Override
    public BigDecimal calculateAdjustment(Order order, BigDecimal subtotal, Instant atTime) {
        if (!supports(order)) {
            throw new IllegalArgumentException("Express pricing requires an express order.");
        }
        if (subtotal == null || subtotal.signum() < 0) {
            throw new IllegalArgumentException("Subtotal must not be null or negative.");
        }
        if (atTime == null) {
            throw new IllegalArgumentException("Pricing instant must not be null.");
        }
        return expressSurcharge.setScale(2, RoundingMode.HALF_UP);
    }
}
