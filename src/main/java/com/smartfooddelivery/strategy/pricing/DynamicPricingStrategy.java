package com.smartfooddelivery.strategy.pricing;

import com.smartfooddelivery.domain.model.Order;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * Calculates the single dynamic pricing adjustment selected for an order.
 * Implementations calculate amounts without changing the order or applying
 * the adjustment to an existing bill.
 */
public interface DynamicPricingStrategy {

    /**
     * Reports whether the strategy is compatible with the order type.
     *
     * @param order order to check
     * @return whether this strategy supports the order
     */
    boolean supports(Order order);

    /**
     * Calculates a signed adjustment for the supplied food subtotal and time.
     * The caller selects one compatible strategy and includes its result once:
     * positive values are surcharges, negative values are discounts.
     *
     * @param order order being priced
     * @param subtotal non-null, nonnegative food subtotal
     * @param atTime explicit pricing instant
     * @return adjustment, finalized to two decimal places using HALF_UP
     */
    BigDecimal calculateAdjustment(Order order, BigDecimal subtotal, Instant atTime);
}
