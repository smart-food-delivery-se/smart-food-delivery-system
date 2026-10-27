package com.smartfooddelivery.repository.memory;

import com.smartfooddelivery.domain.model.Restaurant;
import com.smartfooddelivery.repository.RestaurantRepository;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

public class InMemoryRestaurantRepository implements RestaurantRepository {
    private final Map<UUID, Restaurant> restaurants = new LinkedHashMap<>();

    @Override
    public Optional<Restaurant> findById(UUID id) {
        if (id == null) {
            throw new IllegalArgumentException("Restaurant id must not be null.");
        }
        return Optional.ofNullable(restaurants.get(id));
    }

    @Override
    public List<Restaurant> findAll() {
        return List.copyOf(restaurants.values());
    }

    @Override
    public void save(Restaurant restaurant) {
        if (restaurant == null) {
            throw new IllegalArgumentException("Restaurant must not be null.");
        }
        restaurants.put(restaurant.getId(), restaurant);
    }
}
