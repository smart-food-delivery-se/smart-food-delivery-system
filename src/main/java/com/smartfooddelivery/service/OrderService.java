package com.smartfooddelivery.service;

import com.smartfooddelivery.domain.enums.OrderStatus;
import com.smartfooddelivery.domain.model.Customer;
import com.smartfooddelivery.domain.model.MenuItem;
import com.smartfooddelivery.domain.model.Order;
import com.smartfooddelivery.domain.model.OrderItem;
import com.smartfooddelivery.domain.model.PriceBreakdown;
import com.smartfooddelivery.domain.model.Restaurant;
import com.smartfooddelivery.domain.model.User;
import com.smartfooddelivery.observer.OrderEventPublisher;
import com.smartfooddelivery.repository.OrderRepository;
import com.smartfooddelivery.repository.RestaurantRepository;
import com.smartfooddelivery.repository.UserRepository;
import com.smartfooddelivery.strategy.pricing.DynamicPricingStrategy;

import java.time.Clock;
import java.util.NoSuchElementException;
import java.util.UUID;

/**
 * Coordinates order validation, pricing, persistence, and completed status events.
 * Caller authorization belongs at an authenticated boundary: the approved methods
 * do not receive an actor or session. Sequential in-memory saves provide no rollback;
 * a failed save may leave mutations visible through shared object references.
 */
public final class OrderService {

    private final UserRepository users;
    private final RestaurantRepository restaurants;
    private final OrderRepository orders;
    private final DeliveryPolicyService deliveryPolicy;
    private final PricingService pricing;
    private final OrderEventPublisher events;
    private final Clock clock;

    /** Creates coordination using the seven collaborators specified in the design. */
    public OrderService(UserRepository users, RestaurantRepository restaurants,
                        OrderRepository orders, DeliveryPolicyService deliveryPolicy,
                        PricingService pricing, OrderEventPublisher events, Clock clock) {
        if (users == null || restaurants == null || orders == null || deliveryPolicy == null
                || pricing == null || events == null || clock == null) {
            throw new IllegalArgumentException("Order service dependencies must not be null.");
        }
        this.users = users;
        this.restaurants = restaurants;
        this.orders = orders;
        this.deliveryPolicy = deliveryPolicy;
        this.pricing = pricing;
        this.events = events;
        this.clock = clock;
    }

    /**
     * Validates and prices an unsaved PENDING draft, retaining its order subtype.
     * Menu prices are checked by value against the authoritative current menu.
     * Placement is not a status transition and publishes no status-change event.
     *
     * @param draft customer-created standard, express, or scheduled order
     * @param pricingStrategy the single configured dynamic strategy to apply
     * @return the priced and saved draft
     * @throws IllegalArgumentException if input, customer type, menu, or policy is invalid
     * @throws NoSuchElementException if the customer or restaurant is absent
     * @throws IllegalStateException if the draft is already used or a lookup is inconsistent
     */
    public Order placeOrder(Order draft, DynamicPricingStrategy pricingStrategy) {
        if (draft == null || pricingStrategy == null) {
            throw new IllegalArgumentException("Order draft and pricing strategy must not be null.");
        }
        if (draft.getStatus() != OrderStatus.PENDING || draft.getAssignedDriverId().isPresent()
                || draft.getPayment().isPresent() || draft.getPriceBreakdown().isPresent()) {
            throw new IllegalStateException("Placement requires a new, unpriced PENDING order.");
        }
        if (orders.findById(draft.getId()).isPresent()) {
            throw new IllegalStateException("An order with this id already exists.");
        }
        User customer = users.findById(draft.getCustomerId())
                .orElseThrow(() -> new NoSuchElementException("Customer was not found."));
        if (!draft.getCustomerId().equals(customer.getId())) {
            throw new IllegalStateException("Retrieved customer must match the order's customer id.");
        }
        if (!(customer instanceof Customer)) {
            throw new IllegalArgumentException("Only customers can place orders.");
        }
        Restaurant restaurant = restaurants.findById(draft.getRestaurantId())
                .orElseThrow(() -> new NoSuchElementException("Restaurant was not found."));
        if (!draft.getRestaurantId().equals(restaurant.getId())) {
            throw new IllegalStateException("Retrieved restaurant must match the order's restaurant id.");
        }
        if (!restaurant.isOpen()) {
            throw new IllegalArgumentException("Restaurant is closed.");
        }
        validateMenu(draft, restaurant);
        draft.validateTypeRules(clock);
        deliveryPolicy.validate(draft, restaurant);
        PriceBreakdown breakdown = pricing.calculatePrice(draft, restaurant, pricingStrategy);
        draft.setPriceBreakdown(breakdown);
        orders.save(draft);
        return draft;
    }

    /**
     * Retrieves an order. The caller must authorize access before exposing its data.
     * @throws IllegalArgumentException if the id is null
     * @throws NoSuchElementException if the order is absent
     * @throws IllegalStateException if the repository returns a different order
     */
    public Order getOrder(UUID orderId) {
        if (orderId == null) {
            throw new IllegalArgumentException("Order id must not be null.");
        }
        Order order = orders.findById(orderId)
                .orElseThrow(() -> new NoSuchElementException("Order " + orderId + " was not found."));
        if (!orderId.equals(order.getId())) {
            throw new IllegalStateException("Retrieved order must match the requested order id.");
        }
        return order;
    }

    /** Cancels through the domain guard, saves, then publishes the completed change. */
    public void cancelOrder(UUID orderId) {
        Order order = getOrder(orderId);
        OrderStatus before = order.getStatus();
        order.cancel();
        orders.save(order);
        events.publishStatusChanged(order, before, order.getStatus());
    }

    /**
     * Advances through the domain lifecycle guard, saves, then publishes once.
     * Cancellation uses the separate approved cancelOrder operation.
     */
    public void changeStatus(UUID orderId, OrderStatus next) {
        Order order = getOrder(orderId);
        OrderStatus before = order.getStatus();
        order.transitionTo(next);
        orders.save(order);
        events.publishStatusChanged(order, before, order.getStatus());
    }

    /** Checks catalog membership and snapshots without duplicating monetary calculations. */
    private static void validateMenu(Order draft, Restaurant restaurant) {
        for (OrderItem item : draft.getItems()) {
            MenuItem current = restaurant.getMenu().findItem(item.getMenuItemId())
                    .orElseThrow(() -> new IllegalArgumentException(
                            "Selected item does not belong to the restaurant menu."));
            if (!current.isAvailable()) {
                throw new IllegalArgumentException("Selected menu item is unavailable.");
            }
            if (item.getUnitPriceSnapshot().compareTo(current.getPrice()) != 0) {
                throw new IllegalArgumentException("Item price no longer matches the restaurant menu.");
            }
        }
    }
}
