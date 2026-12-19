package com.smartfooddelivery.strategy.driver;

import com.smartfooddelivery.domain.model.Driver;
import com.smartfooddelivery.domain.model.Order;
import com.smartfooddelivery.domain.model.Restaurant;

import java.util.List;
import java.util.Optional;

/**
 * Ranks candidates already filtered for availability and delivery eligibility
 * by DriverAssignmentService. Selection does not assign a driver, change domain
 * state, persist data, or send notifications.
 */
public interface DriverSelectionStrategy {

    /**
     * Selects a driver from the supplied eligible candidates.
     *
     * @param order non-null order requiring delivery
     * @param restaurant non-null pickup restaurant
     * @param eligibleDrivers non-null list of eligible drivers without null elements
     * @return non-null Optional containing the selected candidate, or empty when the candidate list is empty
     * @throws IllegalArgumentException if a required argument is missing or invalid
     */
    Optional<Driver> selectDriver(Order order, Restaurant restaurant, List<Driver> eligibleDrivers);
}
