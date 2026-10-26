package com.smartfooddelivery.domain.model;

import java.util.UUID;

/**
 * A customer user with a required contact phone number.
 */
public class Customer extends User {

    /** Customer contact number, preserved as supplied. */
    private final String phoneNumber;

    /**
     * Creates a customer using the shared user validation and password contract.
     *
     * @param id non-null user identifier
     * @param fullName nonblank display name
     * @param email nonblank email identifier
     * @param passwordHash hash in the team-approved format
     * @param phoneNumber nonblank contact phone number
     * @throws IllegalArgumentException if shared user data is invalid or the phone number is null or blank
     */
    public Customer(UUID id, String fullName, String email, String passwordHash, String phoneNumber) {
        super(id, fullName, email, passwordHash);
        if (phoneNumber == null || phoneNumber.isBlank()) {
            throw new IllegalArgumentException("Phone number must not be null or blank.");
        }
        this.phoneNumber = phoneNumber;
    }

    /**
     * Returns the customer's contact phone number.
     *
     * @return phone number
     */
    public String getPhoneNumber() {
        return phoneNumber;
    }
}
