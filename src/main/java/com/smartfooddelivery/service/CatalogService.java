package com.smartfooddelivery.service;

import com.smartfooddelivery.domain.model.MenuItem;
import com.smartfooddelivery.domain.model.Restaurant;
import com.smartfooddelivery.repository.RestaurantRepository;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.UUID;

public class CatalogService {
    private final RestaurantRepository restaurants;

    public CatalogService(RestaurantRepository restaurants) {
        if (restaurants == null) {
            throw new IllegalArgumentException("Restaurant repository must not be null.");
        }
        this.restaurants = restaurants;
    }

    public List<Restaurant> getOpenRestaurants() {
        return restaurants.findAll().stream().filter(Restaurant::isOpen).toList();
    }

    public List<MenuItem> getAvailableMenuItems(UUID restaurantId) {
        if (restaurantId == null) {
            throw new IllegalArgumentException("Restaurant id must not be null.");
        }
        Restaurant restaurant = restaurants.findById(restaurantId)
                .orElseThrow(() -> new NoSuchElementException("Restaurant not found: " + restaurantId));
        if (!restaurant.isOpen()) {
            return List.of();
        }
        return restaurant.getMenu().getAvailableItems();
    }
}
