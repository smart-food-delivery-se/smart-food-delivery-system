package com.smartfooddelivery.strategy.driver;

import com.smartfooddelivery.domain.model.Driver;
import com.smartfooddelivery.domain.model.Order;
import com.smartfooddelivery.domain.model.Restaurant;

import java.util.List;
import java.util.Optional;

/** Selects the supplied eligible driver with the shortest estimated full-route travel time. */
public final class FastestDriverStrategy implements DriverSelectionStrategy {

    /** Unit conversion from hours to minutes. */
    private static final double MINUTES_PER_HOUR = 60.0;

    /**
     * Calculates ((pickupKm + deliveryKm) / averageSpeedKmh) * 60 for each
     * candidate, retaining the first on equal ETAs. Uses the same configured
     * speed for both legs and excludes waiting, preparation, and traffic delays.
     *
     * @param order non-null order with a delivery location
     * @param restaurant non-null restaurant matching the order
     * @param eligibleDrivers non-null list of eligible drivers without null elements
     * @return fastest candidate, or empty for an empty list
     * @throws IllegalArgumentException if inputs, speeds, distances, or ETAs are invalid
     */
    @Override
    public Optional<Driver> selectDriver(Order order, Restaurant restaurant, List<Driver> eligibleDrivers) {
        if (order == null || restaurant == null || eligibleDrivers == null) {
            throw new IllegalArgumentException("Order, restaurant, and eligible drivers must not be null.");
        }
        if (!order.getRestaurantId().equals(restaurant.getId())) {
            throw new IllegalArgumentException("Restaurant must match the order's restaurant.");
        }
        if (eligibleDrivers.isEmpty()) {
            return Optional.empty();
        }
        if (order.getDeliveryAddress().getLocation() == null) {
            throw new IllegalArgumentException("Delivery address must contain a location.");
        }
        double deliveryKm = restaurant.getLocation().distanceKmTo(order.getDeliveryAddress().getLocation());
        requireValidDistance(deliveryKm);
        Driver selected = null;
        double shortestEtaMinutes = Double.POSITIVE_INFINITY;
        for (Driver candidate : eligibleDrivers) {
            if (candidate == null || candidate.getCurrentLocation() == null) {
                throw new IllegalArgumentException("Candidates and their locations must not be null.");
            }
            double speedKmh = candidate.getAverageSpeedKmh();
            if (!Double.isFinite(speedKmh) || speedKmh <= 0) {
                throw new IllegalArgumentException("Average speed must be finite and positive.");
            }
            double pickupKm = candidate.getCurrentLocation().distanceKmTo(restaurant.getLocation());
            requireValidDistance(pickupKm);
            double etaMinutes = ((pickupKm + deliveryKm) / speedKmh) * MINUTES_PER_HOUR;
            if (!Double.isFinite(etaMinutes)) {
                throw new IllegalArgumentException("Estimated travel time must be finite.");
            }
            if (selected == null || etaMinutes < shortestEtaMinutes) {
                selected = candidate;
                shortestEtaMinutes = etaMinutes;
            }
        }
        return Optional.ofNullable(selected);
    }

    /** Rejects invalid route calculations before ranking candidates. */
    private static void requireValidDistance(double distanceKm) {
        if (!Double.isFinite(distanceKm) || distanceKm < 0) {
            throw new IllegalArgumentException("Route distances must be finite and nonnegative.");
        }
    }
}
