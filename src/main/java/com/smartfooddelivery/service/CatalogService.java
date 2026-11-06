package com.smartfooddelivery.service;

import com.smartfooddelivery.domain.model.MenuItem;
import com.smartfooddelivery.domain.model.Restaurant;
import com.smartfooddelivery.repository.RestaurantRepository;

import java.util.List;
import java.util.NoSuchElementException;
import java.util.UUID;

/** Provides the open-restaurant catalog without changing menu items or their prices. */
public final class CatalogService {

    /** Shared restaurant lookup boundary supplied by the composition root. */
    private final RestaurantRepository restaurants;

    /**
     * Creates a catalog backed by the supplied repository.
     *
     * @param restaurants non-null restaurant repository
     * @throws IllegalArgumentException if the repository is null
     */
    public CatalogService(RestaurantRepository restaurants) {
        if (restaurants == null) {
            throw new IllegalArgumentException("Restaurant repository must not be null.");
        }
        this.restaurants = restaurants;
    }

    /**
     * Returns only restaurants currently open, preserving repository order.
     *
     * @return unmodifiable list of open restaurants, possibly empty
     */
    public List<Restaurant> getOpenRestaurants() {
        return restaurants.findAll().stream().filter(Restaurant::isOpen).toList();
    }

    /**
     * Returns available menu items at their existing prices for an open restaurant.
     * A closed restaurant exposes no available items through the catalog.
     *
     * @param restaurantId non-null restaurant identifier
     * @return unmodifiable list of available items, possibly empty
     * @throws IllegalArgumentException if the identifier is null
     * @throws NoSuchElementException if the restaurant does not exist
     */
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
