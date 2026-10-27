package com.smartfooddelivery.domain.model;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * An order delivered as soon as possible at normal pricing, with no extra
 * type-specific rules.
 */
public class StandardOrder extends Order {

    /**
     * Creates a standard order in the {@code PENDING} state.
     *
     * @param id order identifier
     * @param customerId customer identifier
     * @param restaurantId restaurant identifier
     * @param items ordered lines
     * @param address delivery address
     * @param createdAt creation timestamp
     * @throws IllegalArgumentException if any argument is invalid, see {@link Order}
     */
    public StandardOrder(UUID id, UUID customerId, UUID restaurantId, List<OrderItem> items,
                         DeliveryAddress address, Instant createdAt) {
        super(id, customerId, restaurantId, items, address, createdAt);
    }

    /**
     * A standard order has no type-specific rules, so this never fails.
     *
     * @param clock unused time source
     */
    @Override
    public void validateTypeRules(Clock clock) {
        // Intentionally empty: standard orders add no rules beyond Order's invariants.
    }

    /**
     * Standard orders use normal pricing.
     *
     * @return false
     */
    @Override
    public boolean requiresExpressPricing() {
        return false;
    }
}
