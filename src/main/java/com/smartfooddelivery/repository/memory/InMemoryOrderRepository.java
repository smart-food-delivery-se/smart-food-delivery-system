package com.smartfooddelivery.repository.memory;

import com.smartfooddelivery.domain.model.Order;
import com.smartfooddelivery.repository.OrderRepository;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Keeps orders in memory, keyed by order identifier. Nothing survives
 * application shutdown. Orders are returned in the order first saved.
 */
public class InMemoryOrderRepository implements OrderRepository {

    /** Stored orders by identifier, in first-saved order. */
    private final Map<UUID, Order> orders = new LinkedHashMap<>();

    /**
     * Finds an order by its identifier.
     *
     * @param id non-null order identifier
     * @return the matching order, or an empty optional if absent
     * @throws IllegalArgumentException if id is null
     */
    @Override
    public Optional<Order> findById(UUID id) {
        if (id == null) {
            throw new IllegalArgumentException("Order id must not be null.");
        }
        return Optional.ofNullable(orders.get(id));
    }

    /**
     * Returns every stored order.
     *
     * @return unmodifiable snapshot of all orders
     */
    @Override
    public List<Order> findAll() {
        return List.copyOf(orders.values());
    }

    /**
     * Saves an order, replacing any stored order with the same identifier.
     *
     * @param order non-null order to save
     * @throws IllegalArgumentException if order is null
     */
    @Override
    public void save(Order order) {
        if (order == null) {
            throw new IllegalArgumentException("Order must not be null.");
        }
        orders.put(order.getId(), order);
    }
}
