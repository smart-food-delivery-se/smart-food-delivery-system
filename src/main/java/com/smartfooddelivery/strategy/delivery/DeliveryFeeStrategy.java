package com.smartfooddelivery.strategy.delivery;

import java.math.BigDecimal;

/**
 * Calculates a delivery charge using restaurant-to-customer distance.
 * Dynamic surcharges and promotional discounts are handled separately.
 */
public interface DeliveryFeeStrategy {

    /**
     * Calculates the delivery fee for the supplied delivery distance.
     *
     * @param deliveryDistanceKm finite, nonnegative restaurant-to-customer
     *                           distance in kilometres
     * @return non-null, nonnegative delivery fee
     * @throws IllegalArgumentException if the distance is invalid or unsupported
     */
    BigDecimal calculateFee(double deliveryDistanceKm);
}
