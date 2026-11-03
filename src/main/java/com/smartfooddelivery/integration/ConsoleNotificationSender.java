package com.smartfooddelivery.integration;

import java.util.UUID;

/** Writes notifications to the console without accessing customer or credential data. */
public final class ConsoleNotificationSender implements NotificationSender {

    /**
     * Writes the recipient identifier and supplied notification text.
     *
     * @param recipientId non-null recipient identifier
     * @param message nonblank notification text
     * @throws IllegalArgumentException if an argument is missing or blank
     * @throws IllegalStateException if the console reports an output failure
     */
    @Override
    public void send(UUID recipientId, String message) {
        if (recipientId == null) {
            throw new IllegalArgumentException("Notification recipient must not be null.");
        }
        if (message == null || message.isBlank()) {
            throw new IllegalArgumentException("Notification message must not be null or blank.");
        }

        System.out.println("Notification to " + recipientId + ": " + message);
        // PrintStream records I/O failures rather than throwing them.
        if (System.out.checkError()) {
            throw new IllegalStateException("Console notification output failed.");
        }
    }
}
