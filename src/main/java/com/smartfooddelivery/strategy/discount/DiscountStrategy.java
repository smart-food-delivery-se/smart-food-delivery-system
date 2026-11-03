package com.smartfooddelivery.strategy.discount;

import java.math.BigDecimal;

/** Calculates a discount amount without applying it to an order or bill. */
public interface DiscountStrategy {

    /**
     * Calculates a nonnegative discount no greater than the eligible subtotal.
     *
     * @param eligibleSubtotal non-null, nonnegative amount eligible for discount
     * @return discount amount finalized to two decimal places using HALF_UP
     */
    BigDecimal calculateDiscount(BigDecimal eligibleSubtotal);
}
