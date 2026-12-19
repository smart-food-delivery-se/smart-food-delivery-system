package com.smartfooddelivery.service;

import com.smartfooddelivery.domain.model.Order;
import com.smartfooddelivery.domain.model.PriceBreakdown;
import com.smartfooddelivery.domain.model.Restaurant;
import com.smartfooddelivery.strategy.delivery.DeliveryFeeStrategy;
import com.smartfooddelivery.strategy.pricing.DynamicPricingStrategy;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;

/** Coordinates delivery fees and one dynamic adjustment without changing the order. */
public final class PricingService {

    /** Decimal places for finalized bill components. */
    private static final int MONETARY_SCALE = 2;

    /** Configured distance-based fee calculation boundary. */
    private final DeliveryFeeStrategy deliveryFeeStrategy;

    /** Injected source of the pricing instant. */
    private final Clock clock;

    /**
     * Creates pricing coordination with explicit calculation and time dependencies.
     *
     * @param deliveryFeeStrategy non-null delivery fee calculator
     * @param clock non-null pricing clock
     * @throws IllegalArgumentException if a dependency is null
     */
    public PricingService(DeliveryFeeStrategy deliveryFeeStrategy, Clock clock) {
        if (deliveryFeeStrategy == null || clock == null) {
            throw new IllegalArgumentException("Delivery fee strategy and clock must not be null.");
        }
        this.deliveryFeeStrategy = deliveryFeeStrategy;
        this.clock = clock;
    }

    /**
     * Sums recorded item prices exactly, finalizes the completed food subtotal,
     * then calculates one delivery fee and one compatible dynamic adjustment.
     * Express compatibility is determined by the strategy's supports contract.
     *
     * @param order non-null order to price
     * @param restaurant non-null restaurant matching the order's restaurant ID
     * @param pricingStrategy non-null compatible dynamic pricing strategy
     * @return a finalized breakdown whose components and total have two decimal places
     * @throws IllegalArgumentException if input or strategy compatibility is invalid
     * @throws IllegalStateException if a calculator produces an invalid monetary result
     */
    public PriceBreakdown calculatePrice(Order order, Restaurant restaurant, DynamicPricingStrategy pricingStrategy) {
        if (order == null || restaurant == null || pricingStrategy == null) {
            throw new IllegalArgumentException("Order, restaurant, and pricing strategy must not be null.");
        }
        if (!order.getRestaurantId().equals(restaurant.getId())) {
            throw new IllegalArgumentException("Restaurant must match the order's restaurant.");
        }
        if (!pricingStrategy.supports(order)) {
            throw new IllegalArgumentException("Pricing strategy does not support this order.");
        }
        if (order.getDeliveryAddress().getLocation() == null) {
            throw new IllegalArgumentException("Delivery address must contain a location.");
        }

        BigDecimal subtotal = finalizeNonnegative(order.calculateSubtotal(), "Subtotal");
        double deliveryDistanceKm = restaurant.getLocation().distanceKmTo(order.getDeliveryAddress().getLocation());
        BigDecimal deliveryFee = finalizeNonnegative(deliveryFeeStrategy.calculateFee(deliveryDistanceKm), "Delivery fee");
        Instant atTime = clock.instant();
        if (atTime == null) {
            throw new IllegalStateException("Pricing clock must supply an instant.");
        }
        BigDecimal adjustment = pricingStrategy.calculateAdjustment(order, subtotal, atTime);
        if (adjustment == null) {
            throw new IllegalStateException("Pricing strategy must return an adjustment.");
        }
        if (adjustment.signum() < 0) {
            if (adjustment.negate().compareTo(subtotal) > 0) {
                throw new IllegalStateException("Discount must not exceed the eligible subtotal.");
            }
        }
        adjustment = adjustment.setScale(MONETARY_SCALE, RoundingMode.HALF_UP);
        BigDecimal zero = BigDecimal.ZERO.setScale(MONETARY_SCALE);
        BigDecimal surcharge = adjustment.max(zero);
        BigDecimal discount = adjustment.negate().max(zero);
        return new PriceBreakdown(subtotal, deliveryFee, surcharge, discount);
    }

    /** Validates signs before rounding so invalid tiny negative results cannot become zero. */
    private static BigDecimal finalizeNonnegative(BigDecimal amount, String name) {
        if (amount == null || amount.signum() < 0) {
            throw new IllegalStateException(name + " must not be null or negative.");
        }
        return amount.setScale(MONETARY_SCALE, RoundingMode.HALF_UP);
    }
}
