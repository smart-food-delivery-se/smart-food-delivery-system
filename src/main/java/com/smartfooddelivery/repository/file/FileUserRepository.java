package com.smartfooddelivery.repository.file;

import com.smartfooddelivery.domain.model.User;
import com.smartfooddelivery.repository.UserRepository;
import java.nio.file.Path;
import java.util.Optional;
import java.util.UUID;

/** Loads users once and persists the full user snapshot on each explicit save. */
public final class FileUserRepository implements UserRepository {
    private final JsonStore<User> store;

    public FileUserRepository(Path directory) {
        store = new JsonStore<>(directory, "users.json", User::getId, DomainJson::user, user -> { });
    }

    @Override
    public Optional<User> findById(UUID id) { return store.find(id); }

    @Override
    public Optional<User> findByEmail(String email) {
        if (email == null || email.isBlank()) throw new IllegalArgumentException("Email must not be null or blank.");
        return store.all().stream().filter(user -> email.equals(user.getEmail())).findFirst();
    }

    @Override
    public void save(User user) { store.save(user); }
}
