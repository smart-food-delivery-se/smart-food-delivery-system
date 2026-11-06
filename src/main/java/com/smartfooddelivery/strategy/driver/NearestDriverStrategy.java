package com.smartfooddelivery.strategy.driver;

import com.smartfooddelivery.domain.model.Driver;
import com.smartfooddelivery.domain.model.Order;
import com.smartfooddelivery.domain.model.Restaurant;

import java.util.List;
import java.util.Optional;

/** Selects the supplied eligible driver with the shortest pickup distance. */
public final class NearestDriverStrategy implements DriverSelectionStrategy {

    /**
     * Finds the nearest candidate in one pass, retaining the first candidate on
     * equal distances. Eligibility and availability are the caller's responsibility.
     *
     * @param order non-null order
     * @param restaurant non-null restaurant matching the order
     * @param eligibleDrivers non-null list of eligible drivers without null elements
     * @return nearest candidate, or empty for an empty list
     * @throws IllegalArgumentException if required inputs or calculated distances are invalid
     */
    @Override
    public Optional<Driver> selectDriver(Order order, Restaurant restaurant, List<Driver> eligibleDrivers) {
        if (order == null || restaurant == null || eligibleDrivers == null) {
            throw new IllegalArgumentException("Order, restaurant, and eligible drivers must not be null.");
        }
        if (!order.getRestaurantId().equals(restaurant.getId())) {
            throw new IllegalArgumentException("Restaurant must match the order's restaurant.");
        }
        Driver selected = null;
        double shortestPickupKm = Double.POSITIVE_INFINITY;
        for (Driver candidate : eligibleDrivers) {
            if (candidate == null || candidate.getCurrentLocation() == null) {
                throw new IllegalArgumentException("Candidates and their locations must not be null.");
            }
            double pickupKm = candidate.getCurrentLocation().distanceKmTo(restaurant.getLocation());
            if (!Double.isFinite(pickupKm) || pickupKm < 0) {
                throw new IllegalArgumentException("Pickup distance must be finite and nonnegative.");
            }
            if (selected == null || pickupKm < shortestPickupKm) {
                selected = candidate;
                shortestPickupKm = pickupKm;
            }
        }
        return Optional.ofNullable(selected);
    }
}
