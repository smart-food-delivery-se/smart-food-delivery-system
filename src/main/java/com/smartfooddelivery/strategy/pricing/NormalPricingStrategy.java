package com.smartfooddelivery.strategy.pricing;

import com.smartfooddelivery.domain.model.Order;

import java.math.BigDecimal;
import java.time.Instant;

/** Applies no dynamic adjustment to an order that does not require express pricing. */
public final class NormalPricingStrategy implements DynamicPricingStrategy {

    @Override
    public boolean supports(Order order) {
        return order != null && !order.requiresExpressPricing();
    }

    /**
     * Returns a zero adjustment after validating the supplied pricing inputs.
     *
     * @throws IllegalArgumentException if the order is missing or incompatible,
     *         the subtotal is null or negative, or the pricing instant is null
     */
    @Override
    public BigDecimal calculateAdjustment(Order order, BigDecimal subtotal, Instant atTime) {
        if (!supports(order)) {
            throw new IllegalArgumentException("Normal pricing requires a non-express order.");
        }
        if (subtotal == null || subtotal.signum() < 0) {
            throw new IllegalArgumentException("Subtotal must not be null or negative.");
        }
        if (atTime == null) {
            throw new IllegalArgumentException("Pricing instant must not be null.");
        }
        return BigDecimal.ZERO.setScale(2);
    }
}
