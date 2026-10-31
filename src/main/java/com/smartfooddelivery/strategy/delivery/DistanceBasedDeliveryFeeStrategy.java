package com.smartfooddelivery.strategy.delivery;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Calculates a configurable base fee plus a charge per delivery kilometre,
 * according to Delivery Pricing Policy v1.0.
 */
public final class DistanceBasedDeliveryFeeStrategy implements DeliveryFeeStrategy {

    /** Decimal places required for a finalized delivery fee. */
    private static final int MONETARY_SCALE = 2;

    /** Fixed charge, including for zero-distance deliveries. */
    private final BigDecimal baseFee;

    /** Charge per kilometre of restaurant-to-customer distance. */
    private final BigDecimal feePerKm;

    /**
     * Creates a strategy with caller-supplied rates, preserved without rounding.
     *
     * @param baseFee non-null, nonnegative fixed delivery charge
     * @param feePerKm non-null, nonnegative charge per kilometre
     * @throws IllegalArgumentException if either rate is null or negative
     */
    public DistanceBasedDeliveryFeeStrategy(BigDecimal baseFee, BigDecimal feePerKm) {
        requireNonNegative(baseFee, "Base fee");
        requireNonNegative(feePerKm, "Fee per kilometre");
        this.baseFee = baseFee;
        this.feePerKm = feePerKm;
    }

    /**
     * Adds the base fee to the distance charge and rounds only the final sum.
     * Zero distance returns the base fee rounded by the same policy.
     *
     * @param deliveryDistanceKm finite, nonnegative restaurant-to-customer
     *                           distance in kilometres
     * @return delivery fee with two decimal places, rounded with HALF_UP
     * @throws IllegalArgumentException if the distance is negative, NaN,
     *         or infinite
     */
    @Override
    public BigDecimal calculateFee(double deliveryDistanceKm) {
        if (!Double.isFinite(deliveryDistanceKm) || deliveryDistanceKm < 0) {
            throw new IllegalArgumentException("Delivery distance must be finite and nonnegative.");
        }

        BigDecimal distanceKm = BigDecimal.valueOf(deliveryDistanceKm);
        return baseFee.add(feePerKm.multiply(distanceKm))
                .setScale(MONETARY_SCALE, RoundingMode.HALF_UP);
    }

    /**
     * Validates a configured rate without changing its value or scale.
     *
     * @param amount configured rate
     * @param name rate name used in the error message
     * @throws IllegalArgumentException if the rate is null or negative
     */
    private static void requireNonNegative(BigDecimal amount, String name) {
        if (amount == null || amount.signum() < 0) {
            throw new IllegalArgumentException(name + " must not be null or negative.");
        }
    }
}
