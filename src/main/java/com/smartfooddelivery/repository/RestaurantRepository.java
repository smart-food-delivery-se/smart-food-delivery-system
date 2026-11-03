package com.smartfooddelivery.repository;

import com.smartfooddelivery.domain.model.Restaurant;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Defines restaurant lookup and storage independently of persistence technology. */
public interface RestaurantRepository {

    /**
     * Finds a restaurant by its identifier.
     *
     * @param id non-null restaurant identifier
     * @return matching restaurant, or empty if absent
     * @throws IllegalArgumentException if the identifier is null
     */
    Optional<Restaurant> findById(UUID id);

    /**
     * Returns all stored restaurants.
     *
     * @return unmodifiable list, empty if no restaurants are stored
     */
    List<Restaurant> findAll();

    /**
     * Saves a restaurant, replacing any entry with the same identifier.
     *
     * @param restaurant non-null restaurant to save
     * @throws IllegalArgumentException if the restaurant is null
     */
    void save(Restaurant restaurant);
}
