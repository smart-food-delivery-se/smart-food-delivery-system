package com.smartfooddelivery.domain.model;

import java.math.BigDecimal;

/**
 * Immutable pricing components and their derived total.
 * Amounts are retained without rounding; currency policy belongs at the
 * approved monetary boundary rather than in this value object.
 */
public final class PriceBreakdown {

    /** Food subtotal before fees and adjustments. */
    private final BigDecimal subtotal;

    /** Delivery charge. */
    private final BigDecimal deliveryFee;

    /** Nonnegative surcharge amount. */
    private final BigDecimal surcharge;

    /** Nonnegative discount amount to subtract. */
    private final BigDecimal discount;

    /** Subtotal plus delivery fee and surcharge, minus discount. */
    private final BigDecimal total;

    /**
     * Creates a breakdown from nonnegative monetary components.
     *
     * @param subtotal food subtotal
     * @param deliveryFee delivery charge
     * @param surcharge surcharge to add
     * @param discount discount to subtract
     * @throws IllegalArgumentException if any component is null or negative,
     *         or the resulting total is negative
     */
    public PriceBreakdown(BigDecimal subtotal, BigDecimal deliveryFee,
                          BigDecimal surcharge, BigDecimal discount) {
        requireNonNegative(subtotal, "Subtotal");
        requireNonNegative(deliveryFee, "Delivery fee");
        requireNonNegative(surcharge, "Surcharge");
        requireNonNegative(discount, "Discount");

        BigDecimal calculatedTotal = subtotal.add(deliveryFee).add(surcharge).subtract(discount);
        if (calculatedTotal.signum() < 0) {
            throw new IllegalArgumentException("Total must not be negative.");
        }

        this.subtotal = subtotal;
        this.deliveryFee = deliveryFee;
        this.surcharge = surcharge;
        this.discount = discount;
        this.total = calculatedTotal;
    }

    /**
     * Returns the food subtotal.
     *
     * @return subtotal before fees and adjustments
     */
    public BigDecimal getSubtotal() {
        return subtotal;
    }

    /**
     * Returns the delivery charge.
     *
     * @return delivery fee
     */
    public BigDecimal getDeliveryFee() {
        return deliveryFee;
    }

    /**
     * Returns the surcharge to add.
     *
     * @return nonnegative surcharge
     */
    public BigDecimal getSurcharge() {
        return surcharge;
    }

    /**
     * Returns the discount to subtract.
     *
     * @return nonnegative discount
     */
    public BigDecimal getDiscount() {
        return discount;
    }

    /**
     * Returns the derived final amount.
     *
     * @return nonnegative total
     */
    public BigDecimal getTotal() {
        return total;
    }

    /**
     * Validates a monetary component without changing its value or scale.
     *
     * @param amount component to validate
     * @param name component name for the error message
     * @throws IllegalArgumentException if the amount is null or negative
     */
    private static void requireNonNegative(BigDecimal amount, String name) {
        if (amount == null || amount.signum() < 0) {
            throw new IllegalArgumentException(name + " must not be null or negative.");
        }
    }
}
