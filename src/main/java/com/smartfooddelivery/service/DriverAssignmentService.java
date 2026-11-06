package com.smartfooddelivery.service;

import com.smartfooddelivery.domain.enums.OrderStatus;
import com.smartfooddelivery.domain.model.Driver;
import com.smartfooddelivery.domain.model.GeoLocation;
import com.smartfooddelivery.domain.model.Order;
import com.smartfooddelivery.domain.model.Restaurant;
import com.smartfooddelivery.observer.OrderEventPublisher;
import com.smartfooddelivery.repository.DriverRepository;
import com.smartfooddelivery.repository.OrderRepository;
import com.smartfooddelivery.repository.RestaurantRepository;
import com.smartfooddelivery.strategy.driver.DriverSelectionStrategy;

import java.util.ArrayList;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.UUID;

/**
 * Coordinates vehicle eligibility, strategy selection, persistence, and assignment
 * events for READY orders. Intended for sequential in-memory application use;
 * Assignment Persistence Policy v1.0 provides no atomicity, rollback, or retries.
 */
public final class DriverAssignmentService {

    /** Order lookup and persistence boundary. */
    private final OrderRepository orders;

    /** Candidate lookup and driver persistence boundary. */
    private final DriverRepository drivers;

    /** Pickup restaurant lookup boundary. */
    private final RestaurantRepository restaurants;

    /** Injected ranking algorithm for eligible candidates. */
    private final DriverSelectionStrategy selection;

    /** Publisher isolating observer delivery failures after successful persistence. */
    private final OrderEventPublisher events;

    /**
     * Creates assignment coordination using the approved collaborators.
     *
     * @param orders non-null order repository
     * @param drivers non-null driver repository
     * @param restaurants non-null restaurant repository
     * @param selection non-null driver selection strategy
     * @param events non-null assignment event publisher
     * @throws IllegalArgumentException if a dependency is null
     */
    public DriverAssignmentService(OrderRepository orders, DriverRepository drivers,
                                   RestaurantRepository restaurants, DriverSelectionStrategy selection,
                                   OrderEventPublisher events) {
        if (orders == null || drivers == null || restaurants == null || selection == null || events == null) {
            throw new IllegalArgumentException("Assignment repositories, selection strategy, and publisher must not be null.");
        }
        this.orders = orders;
        this.drivers = drivers;
        this.restaurants = restaurants;
        this.selection = selection;
        this.events = events;
    }

    /**
     * Assigns one available, vehicle-eligible driver to a READY, unassigned order.
     * Saves the order first, then the BUSY driver, and publishes only after both
     * saves succeed. Save exceptions propagate without retries or rollback;
     * shared in-memory objects may retain changes even when a save fails.
     *
     * @param orderId non-null identifier of the order requiring assignment
     * @return the selected and assigned driver
     * @throws IllegalArgumentException if the identifier or geographic data is invalid
     * @throws NoSuchElementException if the order or its restaurant is missing
     * @throws IllegalStateException if assignment is forbidden, no driver is selected,
     *         repository/strategy results violate their contracts, or availability changes
     */
    public Driver assignDriver(UUID orderId) {
        if (orderId == null) {
            throw new IllegalArgumentException("Order id must not be null.");
        }
        Order order = orders.findById(orderId)
                .orElseThrow(() -> new NoSuchElementException("Order " + orderId + " was not found."));
        if (!orderId.equals(order.getId())) {
            throw new IllegalStateException("Retrieved order must match the requested order id.");
        }
        requireAssignable(order);
        Restaurant restaurant = restaurants.findById(order.getRestaurantId())
                .orElseThrow(() -> new NoSuchElementException("Restaurant " + order.getRestaurantId() + " was not found."));
        if (!order.getRestaurantId().equals(restaurant.getId())) {
            throw new IllegalStateException("Retrieved restaurant must match the order's restaurant.");
        }
        if (order.getDeliveryAddress() == null) {
            throw new IllegalArgumentException("Delivery address must not be null.");
        }
        double deliveryKm = distanceKm(restaurant.getLocation(), order.getDeliveryAddress().getLocation());
        List<Driver> eligible = findEligibleDrivers(order, restaurant, deliveryKm);
        if (eligible.isEmpty()) {
            throw new IllegalStateException("No available driver supports this delivery.");
        }

        Optional<Driver> result = selection.selectDriver(order, restaurant, eligible);
        if (result == null) {
            throw new IllegalStateException("Selection strategy must return an Optional result.");
        }
        Driver selected = result.orElseThrow(() -> new IllegalStateException("No eligible driver was selected."));
        // Require the actual candidate object, not a replacement with a matching ID.
        if (eligible.stream().noneMatch(candidate -> candidate == selected)) {
            throw new IllegalStateException("Selection strategy returned a driver outside the eligible candidates.");
        }
        requireAssignable(order);
        if (!selected.isAvailable()) {
            throw new IllegalStateException("Selected driver is no longer available.");
        }

        order.assignDriver(selected.getId());
        selected.markBusy();
        orders.save(order);
        drivers.save(selected);
        events.publishDriverAssigned(order, selected);
        return selected;
    }

    /** Filters availability and polymorphic vehicle eligibility in repository order. */
    private List<Driver> findEligibleDrivers(Order order, Restaurant restaurant, double deliveryKm) {
        List<Driver> candidates = drivers.findAll();
        if (candidates == null) {
            throw new IllegalStateException("Driver repository must return a candidate list.");
        }
        List<Driver> eligible = new ArrayList<>();
        for (Driver candidate : candidates) {
            if (candidate == null) {
                throw new IllegalStateException("Driver repository must not return null candidates.");
            }
            if (candidate.isAvailable()) {
                double pickupKm = distanceKm(candidate.getCurrentLocation(), restaurant.getLocation());
                if (candidate.supportsDelivery(order, pickupKm, deliveryKm)) {
                    eligible.add(candidate);
                }
            }
        }
        // Prevent a selection strategy from changing membership or candidate order.
        return List.copyOf(eligible);
    }

    /** Checks assignment preconditions without changing the lifecycle or assignment. */
    private static void requireAssignable(Order order) {
        if (order.getStatus() != OrderStatus.READY) {
            throw new IllegalStateException("A driver can only be assigned to a READY order.");
        }
        if (order.getAssignedDriverId().isPresent()) {
            throw new IllegalStateException("A driver is already assigned to this order.");
        }
    }

    /** Uses the existing geographic calculation and rejects missing or invalid data. */
    private static double distanceKm(GeoLocation from, GeoLocation to) {
        if (from == null || to == null) {
            throw new IllegalArgumentException("Pickup and delivery locations must not be null.");
        }
        double distance = from.distanceKmTo(to);
        if (!Double.isFinite(distance) || distance < 0) {
            throw new IllegalArgumentException("Route distances must be finite and nonnegative.");
        }
        return distance;
    }
}
