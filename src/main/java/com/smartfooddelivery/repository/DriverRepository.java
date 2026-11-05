package com.smartfooddelivery.repository;

import com.smartfooddelivery.domain.model.Driver;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface DriverRepository {
    Optional<Driver> findById(UUID id);

    List<Driver> findAll();

    void save(Driver driver);
}
