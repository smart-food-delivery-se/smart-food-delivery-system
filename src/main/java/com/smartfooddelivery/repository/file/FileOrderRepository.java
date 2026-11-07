package com.smartfooddelivery.repository.file;

import com.smartfooddelivery.domain.model.Customer;
import com.smartfooddelivery.domain.model.Order;
import com.smartfooddelivery.repository.DriverRepository;
import com.smartfooddelivery.repository.OrderRepository;
import com.smartfooddelivery.repository.RestaurantRepository;
import com.smartfooddelivery.repository.UserRepository;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Persists order snapshots and resolves their UUID relationships through shared repositories. */
public final class FileOrderRepository implements OrderRepository {
    private final JsonStore<Order> store;

    public FileOrderRepository(Path directory, UserRepository users, RestaurantRepository restaurants,
                               DriverRepository drivers) {
        if (users == null || restaurants == null || drivers == null) {
            throw new IllegalArgumentException("User, restaurant, and driver repositories are required.");
        }
        store = new JsonStore<>(directory, "orders.json", Order::getId, DomainJson::order, order -> {
            if (users.findById(order.getCustomerId()).filter(Customer.class::isInstance).isEmpty()
                    || restaurants.findById(order.getRestaurantId()).isEmpty()
                    || order.getAssignedDriverId().filter(id -> drivers.findById(id).isEmpty()).isPresent()) {
                throw new IllegalArgumentException("Order references a missing customer, restaurant, or driver.");
            }
        });
    }

    @Override
    public Optional<Order> findById(UUID id) { return store.find(id); }

    @Override
    public List<Order> findAll() { return store.all(); }

    @Override
    public void save(Order order) { store.save(order); }
}
