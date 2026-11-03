package com.smartfooddelivery.strategy.discount;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** Calculates a configured percentage discount on a subtotal representable in cents. */
public final class PercentageDiscountStrategy implements DiscountStrategy {

    /** Decimal places for finalized discounts and eligible subtotals. */
    private static final int MONETARY_SCALE = 2;

    /** Unrounded discount fraction, inclusive of zero and one. */
    private final BigDecimal rate;

    /**
     * Creates a discount strategy with a caller-supplied fraction.
     *
     * @param rate non-null discount fraction in [0, 1]
     * @throws IllegalArgumentException if the rate is null or outside [0, 1]
     */
    public PercentageDiscountStrategy(BigDecimal rate) {
        if (rate == null || rate.signum() < 0 || rate.compareTo(BigDecimal.ONE) > 0) {
            throw new IllegalArgumentException("Discount rate must be between zero and one, inclusive.");
        }
        this.rate = rate;
    }

    /**
     * Multiplies the eligible subtotal by the rate and rounds the result once.
     * Cent-representable subtotals and a rate at most one ensure that HALF_UP
     * rounding cannot produce a discount above the eligible subtotal.
     *
     * @param eligibleSubtotal non-null, nonnegative subtotal without nonzero
     *                         fractional cents; trailing zeros are accepted
     * @return discount with two decimal places, no greater than the subtotal
     * @throws IllegalArgumentException if the subtotal is null, negative,
     *         or contains nonzero fractional cents
     */
    @Override
    public BigDecimal calculateDiscount(BigDecimal eligibleSubtotal) {
        if (eligibleSubtotal == null || eligibleSubtotal.signum() < 0) {
            throw new IllegalArgumentException("Eligible subtotal must not be null or negative.");
        }
        if (eligibleSubtotal.stripTrailingZeros().scale() > MONETARY_SCALE) {
            throw new IllegalArgumentException("Eligible subtotal must be exactly representable in cents.");
        }
        return eligibleSubtotal.multiply(rate).setScale(MONETARY_SCALE, RoundingMode.HALF_UP);
    }
}
