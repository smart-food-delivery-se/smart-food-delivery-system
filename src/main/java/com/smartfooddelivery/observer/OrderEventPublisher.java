package com.smartfooddelivery.observer;

import com.smartfooddelivery.domain.enums.OrderStatus;
import com.smartfooddelivery.domain.model.Driver;
import com.smartfooddelivery.domain.model.Order;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Synchronously distributes completed order changes to registered observers.
 * Services must publish only after a successful business update and persistence.
 * Observer failures are logged without rolling back that update or interrupting
 * delivery to the remaining observers. Intended for sequential application use.
 */
public final class OrderEventPublisher {

    /** Reports notification failures through the approved Java logging facility. */
    private static final Logger LOGGER = Logger.getLogger(OrderEventPublisher.class.getName());

    /** Registration-ordered observers; never exposed to callers. */
    private final List<OrderObserver> observers = new ArrayList<>();

    /**
     * Registers an observer once; an equal observer already registered is ignored.
     *
     * @param observer non-null observer
     * @throws IllegalArgumentException if the observer is null
     */
    public void register(OrderObserver observer) {
        requireNonNull(observer, "Observer");
        if (!observers.contains(observer)) {
            observers.add(observer);
        }
    }

    /**
     * Removes an observer from subsequent publications; absence is a no-op.
     * An in-progress publication retains its original observer snapshot.
     *
     * @param observer non-null observer to remove
     * @throws IllegalArgumentException if the observer is null
     */
    public void unregister(OrderObserver observer) {
        requireNonNull(observer, "Observer");
        observers.remove(observer);
    }

    /**
     * Publishes an already-completed status change to the current observers.
     * Does not reproduce the lifecycle transition table or change the order.
     *
     * @param order non-null updated order
     * @param before non-null prior status
     * @param after non-null new status matching the order's current status
     * @throws IllegalArgumentException if arguments are missing, statuses are
     *         equal, or the new status does not match the order
     */
    public void publishStatusChanged(Order order, OrderStatus before, OrderStatus after) {
        validateStatusEvent(order, before, after);
        notifyObservers(order, observer -> observer.onStatusChanged(order, before, after));
    }

    /**
     * Publishes a completed assignment to the current observers.
     *
     * @param order non-null order containing the assigned driver's ID
     * @param driver non-null assigned driver
     * @throws IllegalArgumentException if an argument is missing or the driver
     *         does not match the order's stored assignment
     */
    public void publishDriverAssigned(Order order, Driver driver) {
        validateAssignmentEvent(order, driver);
        notifyObservers(order, observer -> observer.onDriverAssigned(order, driver));
    }

    /** Shared event validation also used by the concrete observer callbacks. */
    static void validateStatusEvent(Order order, OrderStatus before, OrderStatus after) {
        requireNonNull(order, "Order");
        requireNonNull(before, "Previous status");
        requireNonNull(after, "New status");
        if (before == after || order.getStatus() != after) {
            throw new IllegalArgumentException("Status event must describe a completed change to the current status.");
        }
    }

    /** Validates assignment context without changing either domain object. */
    static void validateAssignmentEvent(Order order, Driver driver) {
        requireNonNull(order, "Order");
        requireNonNull(driver, "Driver");
        if (order.getAssignedDriverId().filter(driver.getId()::equals).isEmpty()) {
            throw new IllegalArgumentException("Assignment event driver must match the order's assigned driver.");
        }
    }

    /** Notifies a stable snapshot so callback registration changes affect later events. */
    private void notifyObservers(Order order, Consumer<OrderObserver> notification) {
        for (OrderObserver observer : List.copyOf(observers)) {
            try {
                notification.accept(observer);
            } catch (RuntimeException exception) {
                LOGGER.log(Level.WARNING,
                        "Notification failed for order " + order.getId()
                                + " in observer " + observer.getClass().getName(), exception);
            }
        }
    }

    /** Rejects missing required event or registration arguments. */
    private static void requireNonNull(Object value, String name) {
        if (value == null) {
            throw new IllegalArgumentException(name + " must not be null.");
        }
    }
}
