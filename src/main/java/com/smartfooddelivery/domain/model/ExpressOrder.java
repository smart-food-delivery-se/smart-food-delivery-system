package com.smartfooddelivery.domain.model;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * An order delivered under express pricing, with no extra type-specific rules
 * beyond requiring the express pricing strategy.
 */
public class ExpressOrder extends Order {

    /**
     * Creates an express order in the {@code PENDING} state.
     *
     * @param id order identifier
     * @param customerId customer identifier
     * @param restaurantId restaurant identifier
     * @param items ordered lines
     * @param address delivery address
     * @param createdAt creation timestamp
     * @throws IllegalArgumentException if any argument is invalid, see {@link Order}
     */
    public ExpressOrder(UUID id, UUID customerId, UUID restaurantId, List<OrderItem> items,
                        DeliveryAddress address, Instant createdAt) {
        super(id, customerId, restaurantId, items, address, createdAt);
    }

    /**
     * An express order has no type-specific rules beyond pricing, so this never fails.
     *
     * @param clock unused time source
     */
    @Override
    public void validateTypeRules(Clock clock) {
        // Intentionally empty: express orders add no rules beyond Order's invariants.
    }

    /**
     * Express orders must be priced with the express pricing strategy.
     *
     * @return true
     */
    @Override
    public boolean requiresExpressPricing() {
        return true;
    }
}
