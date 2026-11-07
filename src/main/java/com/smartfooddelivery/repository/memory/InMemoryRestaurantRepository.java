package com.smartfooddelivery.repository.memory;

import com.smartfooddelivery.domain.model.Restaurant;
import com.smartfooddelivery.repository.RestaurantRepository;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** Stores restaurant references and their existing menus in first-saved order. */
public final class InMemoryRestaurantRepository implements RestaurantRepository {
    /** Restaurants keyed by their stable identifiers; no data survives shutdown. */
    private final Map<UUID, Restaurant> restaurants = new LinkedHashMap<>();

    /** {@inheritDoc} */
    @Override
    public Optional<Restaurant> findById(UUID id) {
        if (id == null) {
            throw new IllegalArgumentException("Restaurant id must not be null.");
        }
        return Optional.ofNullable(restaurants.get(id));
    }

    /** Returns an unmodifiable snapshot without copying or changing domain entities. */
    @Override
    public List<Restaurant> findAll() {
        return List.copyOf(restaurants.values());
    }

    /** {@inheritDoc} */
    @Override
    public void save(Restaurant restaurant) {
        if (restaurant == null) {
            throw new IllegalArgumentException("Restaurant must not be null.");
        }
        restaurants.put(restaurant.getId(), restaurant);
    }
}
