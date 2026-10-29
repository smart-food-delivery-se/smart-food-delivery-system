package com.smartfooddelivery.repository;

import com.smartfooddelivery.domain.model.Order;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Defines order storage and lookup operations for application services.
 */
public interface OrderRepository {

    /**
     * Finds an order by its identifier.
     *
     * @param id order identifier
     * @return the matching order, or an empty optional if absent
     */
    Optional<Order> findById(UUID id);

    /**
     * Returns every stored order.
     *
     * @return unmodifiable list of all orders, empty if none are stored
     */
    List<Order> findAll();

    /**
     * Saves an order, replacing any stored order with the same identifier.
     *
     * @param order order to save
     */
    void save(Order order);
}
