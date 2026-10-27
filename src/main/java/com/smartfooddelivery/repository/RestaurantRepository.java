package com.smartfooddelivery.repository;

import com.smartfooddelivery.domain.model.Restaurant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface RestaurantRepository {
    Optional<Restaurant> findById(UUID id);
    List<Restaurant> findAll();
    void save(Restaurant restaurant);
}
