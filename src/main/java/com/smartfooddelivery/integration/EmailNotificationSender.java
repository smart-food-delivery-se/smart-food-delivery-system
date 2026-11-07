package com.smartfooddelivery.integration;

import com.smartfooddelivery.domain.model.Customer;
import com.smartfooddelivery.repository.UserRepository;

import java.util.UUID;

/** Resolves customer notification UUIDs to registered emails without changing observer contracts. */
public final class EmailNotificationSender implements NotificationSender {
    /** Shared account repository used by authentication and orders. */
    private final UserRepository users;

    /** Injected SMTP delivery service. */
    private final EmailService emailService;

    /**
     * Creates a customer-only email channel. Main connects it exclusively to a customer observer.
     *
     * @param users non-null shared user repository
     * @param emailService non-null email delivery service
     */
    public EmailNotificationSender(UserRepository users, EmailService emailService) {
        if (users == null || emailService == null) {
            throw new IllegalArgumentException("User repository and email service are required.");
        }
        this.users = users;
        this.emailService = emailService;
    }

    /**
     * Delivers the existing observer's order event text to its owning customer.
     *
     * @param recipientId customer UUID from the validated order event
     * @param message existing status-change or driver-assignment message
     * @throws IllegalArgumentException if input is missing or blank
     * @throws IllegalStateException if the customer is missing or SMTP delivery fails
     */
    @Override
    public void send(UUID recipientId, String message) {
        if (recipientId == null || message == null || message.isBlank()) {
            throw new IllegalArgumentException("Customer recipient and notification message are required.");
        }
        Customer customer = users.findById(recipientId)
                .filter(user -> recipientId.equals(user.getId()))
                .filter(Customer.class::isInstance)
                .map(Customer.class::cast)
                .orElseThrow(() -> new IllegalStateException("Customer email notification recipient could not be resolved."));
        String body = "Hello,\n\n" + message + "\n\nThank you for using Smart Food Delivery!";
        emailService.sendEmail(customer.getEmail(), "Smart Food Delivery — Order Update", body);
    }
}
