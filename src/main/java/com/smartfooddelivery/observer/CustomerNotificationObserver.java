package com.smartfooddelivery.observer;

import com.smartfooddelivery.domain.enums.OrderStatus;
import com.smartfooddelivery.domain.model.Driver;
import com.smartfooddelivery.domain.model.Order;
import com.smartfooddelivery.integration.NotificationSender;

/** Notifies the owning customer about every completed status change and assignment. */
public final class CustomerNotificationObserver implements OrderObserver {

    /** Injected notification output channel. */
    private final NotificationSender sender;

    /**
     * Creates a customer observer using the supplied notification channel.
     *
     * @param sender non-null notification sender
     * @throws IllegalArgumentException if the sender is null
     */
    public CustomerNotificationObserver(NotificationSender sender) {
        if (sender == null) {
            throw new IllegalArgumentException("Notification sender must not be null.");
        }
        this.sender = sender;
    }

    /**
     * Notifies the customer of every completed status change, including cancellation.
     *
     * @throws IllegalArgumentException if the event context is missing or inconsistent
     */
    @Override
    public void onStatusChanged(Order order, OrderStatus before, OrderStatus after) {
        OrderEventPublisher.validateStatusEvent(order, before, after);
        sender.send(order.getCustomerId(),
                "Order " + order.getId() + " status changed from " + before + " to " + after + ".");
    }

    /**
     * Notifies the customer of the driver recorded on the order.
     *
     * @throws IllegalArgumentException if the event context is missing or inconsistent
     */
    @Override
    public void onDriverAssigned(Order order, Driver driver) {
        OrderEventPublisher.validateAssignmentEvent(order, driver);
        sender.send(order.getCustomerId(),
                "Driver " + driver.getId() + " assigned to order " + order.getId() + ".");
    }
}
