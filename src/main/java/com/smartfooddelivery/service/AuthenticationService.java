package com.smartfooddelivery.service;

import com.smartfooddelivery.domain.model.User;
import com.smartfooddelivery.repository.UserRepository;

/**
 * Authenticates customer and manager users through the user repository.
 * Password verification is delegated to the user without accessing stored hashes.
 */
public class AuthenticationService {

    /** Repository used to look up accounts. */
    private final UserRepository users;

    /**
     * Creates an authentication service using the supplied repository.
     *
     * @param users repository used for account lookup
     * @throws IllegalArgumentException if the repository is null
     */
    public AuthenticationService(UserRepository users) {
        if (users == null) {
            throw new IllegalArgumentException("User repository must not be null.");
        }
        this.users = users;
    }

    /**
     * Authenticates an account using its email and password exactly as supplied.
     * All invalid credentials receive the same error without revealing account details.
     *
     * @param email account email identifier
     * @param password candidate password, used only for verification
     * @return the authenticated user
     * @throws IllegalArgumentException if either input is null or blank,
     *         the account is absent, or the password does not match
     * @throws IllegalStateException if password verification is unavailable
     */
    public User login(String email, String password) {
        if (email == null || email.isBlank() || password == null || password.isBlank()) {
            throw new IllegalArgumentException("Invalid email or password.");
        }
        return users.findByEmail(email)
                .filter(user -> user.matchesPassword(password))
                .orElseThrow(() -> new IllegalArgumentException("Invalid email or password."));
    }
}
