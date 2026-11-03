package com.smartfooddelivery.observer;

import com.smartfooddelivery.domain.enums.OrderStatus;
import com.smartfooddelivery.domain.model.Driver;
import com.smartfooddelivery.domain.model.Order;

/**
 * Receives notifications about completed order changes, independently of
 * notification channels. Observers must not modify order or driver state.
 */
public interface OrderObserver {

    /**
     * Handles a status change after the business update succeeds.
     *
     * @param order non-null order after the change
     * @param before non-null status before the change
     * @param after non-null status after the change
     */
    void onStatusChanged(Order order, OrderStatus before, OrderStatus after);

    /**
     * Handles driver assignment after the business update succeeds.
     *
     * @param order non-null order after assignment
     * @param driver non-null driver assigned to the order
     */
    void onDriverAssigned(Order order, Driver driver);
}
