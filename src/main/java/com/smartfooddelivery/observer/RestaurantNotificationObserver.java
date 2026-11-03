package com.smartfooddelivery.observer;

import com.smartfooddelivery.domain.enums.OrderStatus;
import com.smartfooddelivery.domain.model.Driver;
import com.smartfooddelivery.domain.model.Order;
import com.smartfooddelivery.domain.model.Restaurant;
import com.smartfooddelivery.integration.NotificationSender;
import com.smartfooddelivery.repository.RestaurantRepository;

/** Sends relevant order-status updates to the owning restaurant's manager. */
public final class RestaurantNotificationObserver implements OrderObserver {

    /** Injected notification output channel. */
    private final NotificationSender sender;

    /** Injected lookup boundary for resolving the restaurant's manager. */
    private final RestaurantRepository restaurants;

    /**
     * Creates an observer with the approved notification and repository dependencies.
     *
     * @param sender non-null notification sender
     * @param restaurants non-null restaurant repository
     * @throws IllegalArgumentException if either dependency is null
     */
    public RestaurantNotificationObserver(NotificationSender sender, RestaurantRepository restaurants) {
        if (sender == null || restaurants == null) {
            throw new IllegalArgumentException("Notification sender and restaurant repository must not be null.");
        }
        this.sender = sender;
        this.restaurants = restaurants;
    }

    /**
     * Notifies the manager for CONFIRMED, PREPARING, READY, and CANCELLED only.
     * Failures propagate to OrderEventPublisher for logging and continued dispatch.
     *
     * @throws IllegalArgumentException if the event context is missing or inconsistent
     * @throws IllegalStateException if the restaurant cannot be resolved correctly
     */
    @Override
    public void onStatusChanged(Order order, OrderStatus before, OrderStatus after) {
        OrderEventPublisher.validateStatusEvent(order, before, after);
        switch (after) {
            case CONFIRMED, PREPARING, READY, CANCELLED -> {
                Restaurant restaurant = restaurants.findById(order.getRestaurantId())
                        .orElseThrow(() -> new IllegalStateException(
                                "Restaurant " + order.getRestaurantId() + " was not found for order " + order.getId() + "."));
                if (!order.getRestaurantId().equals(restaurant.getId())) {
                    throw new IllegalStateException("Resolved restaurant does not match the order's restaurant.");
                }
                sender.send(restaurant.getManagerId(),
                        "Order " + order.getId() + " status changed from " + before + " to " + after + ".");
            }
            default -> {
                // Other valid statuses are outside the approved manager notification matrix.
            }
        }
    }

    /**
     * Validates the assignment event without sending a manager notification;
     * assignment is not part of the approved restaurant recipient matrix.
     *
     * @throws IllegalArgumentException if the assignment context is missing or inconsistent
     */
    @Override
    public void onDriverAssigned(Order order, Driver driver) {
        OrderEventPublisher.validateAssignmentEvent(order, driver);
    }
}
