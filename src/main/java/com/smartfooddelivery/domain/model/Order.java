package com.smartfooddelivery.domain.model;

import com.smartfooddelivery.domain.enums.OrderStatus;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * Common state and lifecycle rules for every order type. The order owns its
 * transition table; services must call {@link #transitionTo(OrderStatus)} and
 * {@link #cancel()} rather than duplicating those rules.
 */
public abstract class Order {

    /** Stable order identifier. */
    private final UUID id;

    /** Customer who placed the order. */
    private final UUID customerId;

    /** The single restaurant this order belongs to. */
    private final UUID restaurantId;

    /** Immutable, non-empty list of ordered lines. */
    private final List<OrderItem> items;

    /** Delivery destination. */
    private final DeliveryAddress deliveryAddress;

    /** Moment the order was created. */
    private final Instant createdAt;

    /** Current lifecycle state; starts as {@code PENDING}. */
    private OrderStatus status;

    /** Assigned driver, or null until one is assigned. */
    private UUID assignedDriverId;

    /** Calculated pricing, absent until supplied by the pricing workflow. */
    private PriceBreakdown priceBreakdown;

    /** The single payment attached to this order, if any. */
    private Payment payment;

    /**
     * Initializes the shared state of an order in the {@code PENDING} state.
     *
     * @param id non-null order identifier
     * @param customerId non-null customer identifier
     * @param restaurantId non-null restaurant identifier
     * @param items non-empty list without null elements; copied defensively
     * @param address non-null delivery address
     * @param createdAt non-null creation timestamp
     * @throws IllegalArgumentException if any argument is missing or the list is empty
     */
    protected Order(UUID id, UUID customerId, UUID restaurantId, List<OrderItem> items,
                    DeliveryAddress address, Instant createdAt) {
        requireNonNull(id, "Order id");
        requireNonNull(customerId, "Customer id");
        requireNonNull(restaurantId, "Restaurant id");
        requireNonNull(address, "Delivery address");
        requireNonNull(createdAt, "Creation time");
        if (items == null || items.isEmpty()) {
            throw new IllegalArgumentException("Order must contain at least one item.");
        }
        // contains(null) would itself throw on immutable lists such as List.of(...)
        if (items.stream().anyMatch(Objects::isNull)) {
            throw new IllegalArgumentException("Order items must not contain null.");
        }
        this.id = id;
        this.customerId = customerId;
        this.restaurantId = restaurantId;
        this.items = List.copyOf(items);
        this.deliveryAddress = address;
        this.createdAt = createdAt;
        this.status = OrderStatus.PENDING;
    }

    /**
     * Returns the order identifier.
     *
     * @return order id
     */
    public UUID getId() {
        return id;
    }

    /**
     * Returns the customer identifier.
     *
     * @return customer id
     */
    public UUID getCustomerId() {
        return customerId;
    }

    /**
     * Returns the restaurant identifier.
     *
     * @return restaurant id
     */
    public UUID getRestaurantId() {
        return restaurantId;
    }

    /**
     * Returns the ordered lines.
     *
     * @return unmodifiable list of items
     */
    public List<OrderItem> getItems() {
        return items;
    }

    /**
     * Returns the delivery address.
     *
     * @return delivery address
     */
    public DeliveryAddress getDeliveryAddress() {
        return deliveryAddress;
    }

    /**
     * Returns the current lifecycle state.
     *
     * @return status
     */
    public OrderStatus getStatus() {
        return status;
    }

    /**
     * Returns the assigned driver, if any.
     *
     * @return driver id, or empty if none is assigned yet
     */
    public Optional<UUID> getAssignedDriverId() {
        return Optional.ofNullable(assignedDriverId);
    }

    /** @return calculated pricing, or empty before pricing is attached */
    public Optional<PriceBreakdown> getPriceBreakdown() {
        return Optional.ofNullable(priceBreakdown);
    }

    /** @return attached payment, or empty before a payment request is recorded */
    public Optional<Payment> getPayment() {
        return Optional.ofNullable(payment);
    }

    /**
     * Attaches or replaces pricing while the order has no payment.
     *
     * @param priceBreakdown non-null calculated price
     * @throws IllegalArgumentException if pricing is null
     * @throws IllegalStateException if the order is delivered or a payment exists
     */
    public void setPriceBreakdown(PriceBreakdown priceBreakdown) {
        requireNonNull(priceBreakdown, "Price breakdown");
        requireNotDelivered();
        if (payment != null) {
            throw new IllegalStateException("Pricing cannot change after a payment is attached.");
        }
        this.priceBreakdown = priceBreakdown;
    }

    /**
     * Records a single payment belonging to this order.
     *
     * @param payment non-null payment for this order
     * @throws IllegalArgumentException if payment is null or belongs to another order
     * @throws IllegalStateException if the order is delivered or already has a payment
     */
    public void attachPayment(Payment payment) {
        requireNonNull(payment, "Payment");
        requireNotDelivered();
        if (this.payment != null) {
            throw new IllegalStateException("A payment is already attached to this order.");
        }
        if (!payment.belongsToOrder(id)) {
            throw new IllegalArgumentException("Payment must belong to this order.");
        }
        this.payment = payment;
    }

    /**
     * Returns the creation timestamp.
     *
     * @return creation time
     */
    public Instant getCreatedAt() {
        return createdAt;
    }

    /**
     * Sums the line totals of all items.
     *
     * @return food subtotal, excluding fees and adjustments
     */
    public BigDecimal calculateSubtotal() {
        return items.stream()
                .map(OrderItem::getLineTotal)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    /**
     * Moves the order to the next adjacent lifecycle state:
     * PENDING, CONFIRMED, PREPARING, READY, OUT_FOR_DELIVERY, DELIVERED.
     * Cancellation is not a transition target here; use {@link #cancel()}.
     *
     * @param next the state to move to
     * @throws IllegalArgumentException if next is null
     * @throws IllegalStateException if next is not the adjacent state, the order is
     *         terminal, or no driver is assigned before OUT_FOR_DELIVERY
     */
    public void transitionTo(OrderStatus next) {
        requireNonNull(next, "Next status");
        if (next != nextStatus()) {
            throw new IllegalStateException("Cannot change order from " + status + " to " + next + ".");
        }
        if (next == OrderStatus.OUT_FOR_DELIVERY && assignedDriverId == null) {
            throw new IllegalStateException("A driver must be assigned before the order is out for delivery.");
        }
        status = next;
    }

    /**
     * Cancels the order. Only a {@code PENDING} order can be cancelled, and
     * cancellation is terminal.
     *
     * @throws IllegalStateException if the order is not PENDING
     */
    public void cancel() {
        if (status != OrderStatus.PENDING) {
            throw new IllegalStateException("Only a PENDING order can be cancelled, but it is " + status + ".");
        }
        status = OrderStatus.CANCELLED;
    }

    /**
     * Assigns a driver. Allowed only while the order is {@code READY} and has no driver.
     *
     * @param driverId non-null driver identifier
     * @throws IllegalArgumentException if driverId is null
     * @throws IllegalStateException if the order is not READY or already has a driver
     */
    public void assignDriver(UUID driverId) {
        requireNonNull(driverId, "Driver id");
        if (status != OrderStatus.READY) {
            throw new IllegalStateException("A driver can only be assigned to a READY order, but it is " + status + ".");
        }
        if (assignedDriverId != null) {
            throw new IllegalStateException("A driver is already assigned to this order.");
        }
        assignedDriverId = driverId;
    }

    /**
     * Checks rules specific to the order type.
     *
     * @param clock time source for time-dependent rules
     * @throws IllegalStateException if the order violates its type's rules
     */
    public abstract void validateTypeRules(Clock clock);

    /**
     * Tells whether this order type must be priced with the express strategy.
     *
     * @return true for express orders
     */
    public abstract boolean requiresExpressPricing();

    /**
     * Returns the only state reachable from the current one, or null when terminal.
     */
    private OrderStatus nextStatus() {
        return switch (status) {
            case PENDING -> OrderStatus.CONFIRMED;
            case CONFIRMED -> OrderStatus.PREPARING;
            case PREPARING -> OrderStatus.READY;
            case READY -> OrderStatus.OUT_FOR_DELIVERY;
            case OUT_FOR_DELIVERY -> OrderStatus.DELIVERED;
            case DELIVERED, CANCELLED -> null;
        };
    }

    /** Guards the pricing and payment mutations without changing lifecycle rules. */
    private void requireNotDelivered() {
        if (status == OrderStatus.DELIVERED) {
            throw new IllegalStateException("Delivered orders cannot be modified.");
        }
    }

    private static void requireNonNull(Object value, String fieldName) {
        if (value == null) {
            throw new IllegalArgumentException(fieldName + " must not be null.");
        }
    }
}
