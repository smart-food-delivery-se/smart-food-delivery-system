package com.smartfooddelivery.domain.model;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * An order scheduled for delivery at a future point in time, priced normally.
 */
public class ScheduledOrder extends Order {

    /** Moment the order is scheduled to be delivered. */
    private final Instant scheduledFor;

    /**
     * Creates a scheduled order in the {@code PENDING} state.
     *
     * @param id order identifier
     * @param customerId customer identifier
     * @param restaurantId restaurant identifier
     * @param items ordered lines
     * @param address delivery address
     * @param createdAt creation timestamp
     * @param scheduledFor non-null moment the order is scheduled for
     * @throws IllegalArgumentException if any argument is invalid, see {@link Order},
     *         or if scheduledFor is null
     */
    public ScheduledOrder(UUID id, UUID customerId, UUID restaurantId, List<OrderItem> items,
                          DeliveryAddress address, Instant createdAt, Instant scheduledFor) {
        super(id, customerId, restaurantId, items, address, createdAt);
        if (scheduledFor == null) {
            throw new IllegalArgumentException("Scheduled time must not be null.");
        }
        this.scheduledFor = scheduledFor;
    }

    /**
     * Returns the moment this order is scheduled to be delivered.
     *
     * @return scheduled delivery time
     */
    public Instant getScheduledFor() {
        return scheduledFor;
    }

    /**
     * A scheduled order must be scheduled for a point in the future relative to
     * the given clock.
     *
     * @param clock time source used to evaluate "now"
     * @throws IllegalStateException if the scheduled time is not after the current time
     */
    @Override
    public void validateTypeRules(Clock clock) {
        if (!scheduledFor.isAfter(clock.instant())) {
            throw new IllegalStateException("Scheduled time must be in the future, but it is " + scheduledFor + ".");
        }
    }

    /**
     * Scheduled orders use normal pricing.
     *
     * @return false
     */
    @Override
    public boolean requiresExpressPricing() {
        return false;
    }
}
