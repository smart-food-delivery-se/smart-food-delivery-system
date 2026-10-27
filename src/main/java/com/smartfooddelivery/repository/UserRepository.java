package com.smartfooddelivery.repository;

import com.smartfooddelivery.domain.model.User;

import java.util.Optional;
import java.util.UUID;

/**
 * Defines user storage and lookup operations for application services.
 * Password verification remains in {@link User#matchesPassword(String)},
 * without exposing stored password hashes.
 */
public interface UserRepository {

    /**
     * Finds a user by their identifier.
     *
     * @param id user identifier
     * @return the matching user, or an empty optional if absent
     */
    Optional<User> findById(UUID id);

    /**
     * Finds a user by their email identifier.
     *
     * @param email user email identifier
     * @return the matching user, or an empty optional if absent
     */
    Optional<User> findByEmail(String email);

    /**
     * Saves a user.
     *
     * @param user user to save
     */
    void save(User user);
}
