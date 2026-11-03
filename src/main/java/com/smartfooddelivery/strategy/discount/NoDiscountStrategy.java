package com.smartfooddelivery.strategy.discount;

import java.math.BigDecimal;

/** Returns no discount for a valid eligible subtotal. */
public final class NoDiscountStrategy implements DiscountStrategy {

    /**
     * Returns zero without changing the eligible subtotal.
     *
     * @param eligibleSubtotal non-null, nonnegative amount eligible for discount
     * @return zero discount with two decimal places
     * @throws IllegalArgumentException if the subtotal is null or negative
     */
    @Override
    public BigDecimal calculateDiscount(BigDecimal eligibleSubtotal) {
        if (eligibleSubtotal == null || eligibleSubtotal.signum() < 0) {
            throw new IllegalArgumentException("Eligible subtotal must not be null or negative.");
        }
        return BigDecimal.ZERO.setScale(2);
    }
}
