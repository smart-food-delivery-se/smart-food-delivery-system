package com.smartfooddelivery.domain.model;

import java.util.UUID;

/**
 * A manager user, distinguished by its type without additional state.
 */
public class Manager extends User {

    /**
     * Creates a manager using the shared user validation and password contract.
     *
     * @param id non-null user identifier
     * @param fullName nonblank display name
     * @param email nonblank email identifier
     * @param passwordHash hash in the team-approved format
     * @throws IllegalArgumentException if shared user data is invalid
     */
    public Manager(UUID id, String fullName, String email, String passwordHash) {
        super(id, fullName, email, passwordHash);
    }
}
