package com.smartfooddelivery.strategy.pricing;

import com.smartfooddelivery.domain.model.Order;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneId;

/** Calculates a surcharge within a configured daily local-time interval. */
public final class PeakHourPricingStrategy implements DynamicPricingStrategy {

    /** Decimal places for finalized adjustments. */
    private static final int MONETARY_SCALE = 2;

    /** Explicit zone used to interpret the supplied pricing instant. */
    private final ZoneId zoneId;

    /** Inclusive start of the daily peak interval. */
    private final LocalTime peakStart;

    /** Exclusive end of the daily peak interval. */
    private final LocalTime peakEnd;

    /** Unrounded, nonnegative multiplier applied to the food subtotal. */
    private final BigDecimal surchargeRate;

    /**
     * Creates a daily peak interval, which may cross midnight.
     *
     * @param zoneId non-null pricing time zone
     * @param peakStart non-null inclusive start time
     * @param peakEnd non-null exclusive end time, different from the start
     * @param surchargeRate non-null, nonnegative rate with no maximum
     * @throws IllegalArgumentException if configuration is missing or invalid
     */
    public PeakHourPricingStrategy(ZoneId zoneId, LocalTime peakStart,
                                   LocalTime peakEnd, BigDecimal surchargeRate) {
        if (zoneId == null || peakStart == null || peakEnd == null) {
            throw new IllegalArgumentException("Peak time zone, start, and end must not be null.");
        }
        if (peakStart.equals(peakEnd)) {
            throw new IllegalArgumentException("Peak start and end must differ.");
        }
        if (surchargeRate == null || surchargeRate.signum() < 0) {
            throw new IllegalArgumentException("Surcharge rate must not be null or negative.");
        }
        this.zoneId = zoneId;
        this.peakStart = peakStart;
        this.peakEnd = peakEnd;
        this.surchargeRate = surchargeRate;
    }

    @Override
    public boolean supports(Order order) {
        return order != null && !order.requiresExpressPricing();
    }

    /**
     * Evaluates only the supplied instant, using start-inclusive/end-exclusive
     * local wall time. Repeated local times during a DST overlap are evaluated
     * by the same interval. Multiplication is exact until final rounding.
     *
     * @throws IllegalArgumentException if the order is missing or incompatible,
     *         the subtotal is null or negative, or the pricing instant is null
     */
    @Override
    public BigDecimal calculateAdjustment(Order order, BigDecimal subtotal, Instant atTime) {
        if (!supports(order)) {
            throw new IllegalArgumentException("Peak pricing requires a non-express order.");
        }
        if (subtotal == null || subtotal.signum() < 0) {
            throw new IllegalArgumentException("Subtotal must not be null or negative.");
        }
        if (atTime == null) {
            throw new IllegalArgumentException("Pricing instant must not be null.");
        }

        LocalTime localTime = atTime.atZone(zoneId).toLocalTime();
        if (!isWithinPeakInterval(localTime)) {
            return BigDecimal.ZERO.setScale(MONETARY_SCALE);
        }
        return subtotal.multiply(surchargeRate).setScale(MONETARY_SCALE, RoundingMode.HALF_UP);
    }

    /** Checks the configured daily interval, including intervals crossing midnight. */
    private boolean isWithinPeakInterval(LocalTime localTime) {
        if (peakStart.isBefore(peakEnd)) {
            return !localTime.isBefore(peakStart) && localTime.isBefore(peakEnd);
        }
        return !localTime.isBefore(peakStart) || localTime.isBefore(peakEnd);
    }
}
