package com.smartfooddelivery.observer;

import com.smartfooddelivery.domain.enums.OrderStatus;
import com.smartfooddelivery.domain.model.Driver;
import com.smartfooddelivery.domain.model.Order;
import com.smartfooddelivery.integration.NotificationSender;

/** Notifies only the assigned driver about assignment, dispatch, and delivery. */
public final class DriverNotificationObserver implements OrderObserver {

    /** Injected notification output channel. */
    private final NotificationSender sender;

    /**
     * Creates a driver observer using the supplied notification channel.
     *
     * @param sender non-null notification sender
     * @throws IllegalArgumentException if the sender is null
     */
    public DriverNotificationObserver(NotificationSender sender) {
        if (sender == null) {
            throw new IllegalArgumentException("Notification sender must not be null.");
        }
        this.sender = sender;
    }

    /**
     * Sends dispatch and delivery updates only to the stored assigned driver.
     * Other valid status events, or events without an assigned driver, send nothing.
     *
     * @throws IllegalArgumentException if the event context is missing or inconsistent
     */
    @Override
    public void onStatusChanged(Order order, OrderStatus before, OrderStatus after) {
        OrderEventPublisher.validateStatusEvent(order, before, after);
        if (after == OrderStatus.OUT_FOR_DELIVERY || after == OrderStatus.DELIVERED) {
            order.getAssignedDriverId().ifPresent(driverId -> sender.send(driverId,
                    "Order " + order.getId() + " status changed to " + after + "."));
        }
    }

    /**
     * Notifies the driver after verifying its ID matches the stored assignment.
     *
     * @throws IllegalArgumentException if the event context is missing or inconsistent
     */
    @Override
    public void onDriverAssigned(Order order, Driver driver) {
        OrderEventPublisher.validateAssignmentEvent(order, driver);
        sender.send(driver.getId(), "You are assigned to order " + order.getId() + ".");
    }
}
