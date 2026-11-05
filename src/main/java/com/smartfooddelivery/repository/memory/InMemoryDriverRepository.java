package com.smartfooddelivery.repository.memory;

import com.smartfooddelivery.domain.model.Driver;
import com.smartfooddelivery.repository.DriverRepository;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

public class InMemoryDriverRepository implements DriverRepository {
    private final Map<UUID, Driver> drivers = new LinkedHashMap<>();

    @Override
    public Optional<Driver> findById(UUID id) {
        if (id == null) {
            throw new IllegalArgumentException("Driver id must not be null.");
        }
        return Optional.ofNullable(drivers.get(id));
    }

    @Override
    public List<Driver> findAll() {
        return List.copyOf(drivers.values());
    }

    @Override
    public void save(Driver driver) {
        if (driver == null) {
            throw new IllegalArgumentException("Driver must not be null.");
        }
        drivers.put(driver.getId(), driver);
    }
}
