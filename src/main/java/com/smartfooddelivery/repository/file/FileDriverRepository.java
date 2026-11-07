package com.smartfooddelivery.repository.file;

import com.smartfooddelivery.domain.model.Driver;
import com.smartfooddelivery.repository.DriverRepository;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** File-backed driver identities, status, location, and vehicle configuration. */
public final class FileDriverRepository implements DriverRepository {
    private final JsonStore<Driver> store;

    public FileDriverRepository(Path directory) {
        store = new JsonStore<>(directory, "drivers.json", Driver::getId, DomainJson::driver, driver -> { });
    }

    @Override
    public Optional<Driver> findById(UUID id) { return store.find(id); }

    @Override
    public List<Driver> findAll() { return store.all(); }

    @Override
    public void save(Driver driver) { store.save(driver); }
}
