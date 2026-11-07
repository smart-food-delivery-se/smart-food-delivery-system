package com.smartfooddelivery.repository.file;

import com.smartfooddelivery.domain.model.Manager;
import com.smartfooddelivery.domain.model.Restaurant;
import com.smartfooddelivery.repository.RestaurantRepository;
import com.smartfooddelivery.repository.UserRepository;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** File-backed restaurant catalog, validating manager references on load and save. */
public final class FileRestaurantRepository implements RestaurantRepository {
    private final JsonStore<Restaurant> store;

    public FileRestaurantRepository(Path directory, UserRepository users) {
        if (users == null) throw new IllegalArgumentException("User repository is required.");
        store = new JsonStore<>(directory, "restaurants.json", Restaurant::getId, DomainJson::restaurant, restaurant -> {
            if (users.findById(restaurant.getManagerId()).filter(Manager.class::isInstance).isEmpty()) {
                throw new IllegalArgumentException("Restaurant references a missing manager.");
            }
        });
    }

    @Override
    public Optional<Restaurant> findById(UUID id) { return store.find(id); }

    @Override
    public List<Restaurant> findAll() { return store.all(); }

    @Override
    public void save(Restaurant restaurant) { store.save(restaurant); }
}
