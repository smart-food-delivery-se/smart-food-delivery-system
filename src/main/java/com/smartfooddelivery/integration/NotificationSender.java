package com.smartfooddelivery.integration;

import java.util.UUID;

/** Notification output boundary, independent of any particular delivery channel. */
public interface NotificationSender {

    /**
     * Sends a message to the recipient identified by its application ID.
     * Callers should include only information needed for the notification.
     *
     * @param recipientId non-null recipient identifier
     * @param message nonblank notification text
     * @throws IllegalArgumentException if the recipient is null or the message
     *         is null or blank
     * @throws IllegalStateException if delivery through the channel fails
     */
    void send(UUID recipientId, String message);
}
