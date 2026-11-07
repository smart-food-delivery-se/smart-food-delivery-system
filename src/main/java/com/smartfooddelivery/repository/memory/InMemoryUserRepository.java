package com.smartfooddelivery.repository.memory;

import com.smartfooddelivery.domain.model.User;
import com.smartfooddelivery.repository.UserRepository;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** Stores user references by identifier for the lifetime of the application. */
public final class InMemoryUserRepository implements UserRepository {
    /** Accounts in first-saved order, replaced when the same identifier is saved. */
    private final Map<UUID, User> users = new LinkedHashMap<>();

    /** {@inheritDoc} */
    @Override
    public Optional<User> findById(UUID id) {
        if (id == null) {
            throw new IllegalArgumentException("User id must not be null.");
        }
        return Optional.ofNullable(users.get(id));
    }

    /** Looks up the exact email supplied, matching AuthenticationService's contract. */
    @Override
    public Optional<User> findByEmail(String email) {
        if (email == null || email.isBlank()) {
            throw new IllegalArgumentException("Email must not be null or blank.");
        }
        return users.values().stream().filter(user -> email.equals(user.getEmail())).findFirst();
    }

    /** Stores an account without reading or changing its password hash. */
    @Override
    public void save(User user) {
        if (user == null) {
            throw new IllegalArgumentException("User must not be null.");
        }
        users.put(user.getId(), user);
    }
}
