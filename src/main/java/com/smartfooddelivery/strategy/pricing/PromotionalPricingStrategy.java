package com.smartfooddelivery.strategy.pricing;

import com.smartfooddelivery.domain.model.Order;
import com.smartfooddelivery.strategy.discount.DiscountStrategy;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;

/** Converts one delegated discount into a negative pricing adjustment. */
public final class PromotionalPricingStrategy implements DynamicPricingStrategy {

    /** Decimal places required by the discount strategy contract. */
    private static final int MONETARY_SCALE = 2;

    /** Injected calculator responsible for the selected discount rule. */
    private final DiscountStrategy discountStrategy;

    /**
     * Creates promotional pricing with one discount calculator.
     *
     * @param discountStrategy non-null discount calculator
     * @throws IllegalArgumentException if the calculator is null
     */
    public PromotionalPricingStrategy(DiscountStrategy discountStrategy) {
        if (discountStrategy == null) {
            throw new IllegalArgumentException("Discount strategy must not be null.");
        }
        this.discountStrategy = discountStrategy;
    }

    @Override
    public boolean supports(Order order) {
        return order != null && !order.requiresExpressPricing();
    }

    /**
     * Invokes the discount strategy exactly once and negates its finalized
     * result. Does not modify the order, subtotal, or an existing bill, so
     * repeated calculations do not accumulate discounts. The caller includes
     * this adjustment once in the final breakdown.
     *
     * @throws IllegalArgumentException if the order is missing or incompatible,
     *         the subtotal is null or negative, the instant is null, or the
     *         subtotal violates the injected calculator's input requirements
     * @throws IllegalStateException if the calculator returns an invalid discount
     */
    @Override
    public BigDecimal calculateAdjustment(Order order, BigDecimal subtotal, Instant atTime) {
        if (!supports(order)) {
            throw new IllegalArgumentException("Promotional pricing requires a non-express order.");
        }
        if (subtotal == null || subtotal.signum() < 0) {
            throw new IllegalArgumentException("Subtotal must not be null or negative.");
        }
        if (atTime == null) {
            throw new IllegalArgumentException("Pricing instant must not be null.");
        }

        BigDecimal discount = discountStrategy.calculateDiscount(subtotal);
        if (discount == null || discount.signum() < 0 || discount.compareTo(subtotal) > 0) {
            throw new IllegalStateException("Discount must be nonnegative and no greater than the subtotal.");
        }
        try {
            // The discount is already finalized; do not round it a second time.
            return discount.setScale(MONETARY_SCALE, RoundingMode.UNNECESSARY).negate();
        } catch (ArithmeticException exception) {
            throw new IllegalStateException("Discount must be exactly representable in cents.", exception);
        }
    }
}
