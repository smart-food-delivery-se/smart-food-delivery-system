package com.smartfooddelivery.domain.model;

import com.smartfooddelivery.domain.enums.OrderStatus;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StandardOrderTest {

    private static final UUID ORDER_ID = UUID.randomUUID();
    private static final UUID CUSTOMER_ID = UUID.randomUUID();
    private static final UUID RESTAURANT_ID = UUID.randomUUID();
    private static final UUID DRIVER_ID = UUID.randomUUID();
    private static final Instant CREATED_AT = Instant.parse("2026-01-01T10:00:00Z");
    private static final DeliveryAddress ADDRESS =
            new DeliveryAddress("12 Main St", "Amman", null, new GeoLocation(31.95, 35.93));

    private static OrderItem item(String price, int quantity) {
        return new OrderItem(UUID.randomUUID(), "Falafel Wrap", new BigDecimal(price), quantity);
    }

    private static StandardOrder newOrder() {
        return new StandardOrder(ORDER_ID, CUSTOMER_ID, RESTAURANT_ID, List.of(item("10.00", 1)), ADDRESS, CREATED_AT);
    }

    /** Advances a new order to the given state through valid transitions, assigning a driver at READY. */
    private static StandardOrder orderAt(OrderStatus target) {
        StandardOrder order = newOrder();
        OrderStatus[] path = {OrderStatus.CONFIRMED, OrderStatus.PREPARING, OrderStatus.READY,
                OrderStatus.OUT_FOR_DELIVERY, OrderStatus.DELIVERED};
        if (target == OrderStatus.PENDING) {
            return order;
        }
        for (OrderStatus step : path) {
            if (step == OrderStatus.OUT_FOR_DELIVERY) {
                order.assignDriver(DRIVER_ID);
            }
            order.transitionTo(step);
            if (step == target) {
                return order;
            }
        }
        throw new IllegalArgumentException("Unreachable by transitions: " + target);
    }

    // ---- creation ----

    @Test
    void shouldStartPendingWithSuppliedFieldsAndNoDriver() {
        StandardOrder order = newOrder();

        assertAll(
                () -> assertEquals(OrderStatus.PENDING, order.getStatus()),
                () -> assertEquals(ORDER_ID, order.getId()),
                () -> assertEquals(CUSTOMER_ID, order.getCustomerId()),
                () -> assertEquals(RESTAURANT_ID, order.getRestaurantId()),
                () -> assertEquals(ADDRESS, order.getDeliveryAddress()),
                () -> assertEquals(CREATED_AT, order.getCreatedAt()),
                () -> assertTrue(order.getAssignedDriverId().isEmpty()));
    }

    @Test
    void shouldCalculateSubtotalAsSumOfLineTotals() {
        StandardOrder order = new StandardOrder(ORDER_ID, CUSTOMER_ID, RESTAURANT_ID,
                List.of(item("10.00", 2), item("5.50", 3)), ADDRESS, CREATED_AT);

        assertEquals(new BigDecimal("36.50"), order.calculateSubtotal());
    }

    @Test
    void shouldNotBeAffectedByLaterChangesToSuppliedList() {
        List<OrderItem> items = new ArrayList<>(List.of(item("10.00", 1)));
        StandardOrder order = new StandardOrder(ORDER_ID, CUSTOMER_ID, RESTAURANT_ID, items, ADDRESS, CREATED_AT);

        items.add(item("1.00", 1));

        assertEquals(1, order.getItems().size());
    }

    @Test
    void shouldExposeReadOnlyItems() {
        StandardOrder order = newOrder();

        assertThrows(UnsupportedOperationException.class, () -> order.getItems().add(item("1.00", 1)));
    }

    @Test
    void shouldRejectMissingConstructorArguments() {
        List<OrderItem> items = List.of(item("10.00", 1));

        assertAll(
                () -> assertThrows(IllegalArgumentException.class,
                        () -> new StandardOrder(null, CUSTOMER_ID, RESTAURANT_ID, items, ADDRESS, CREATED_AT)),
                () -> assertThrows(IllegalArgumentException.class,
                        () -> new StandardOrder(ORDER_ID, null, RESTAURANT_ID, items, ADDRESS, CREATED_AT)),
                () -> assertThrows(IllegalArgumentException.class,
                        () -> new StandardOrder(ORDER_ID, CUSTOMER_ID, null, items, ADDRESS, CREATED_AT)),
                () -> assertThrows(IllegalArgumentException.class,
                        () -> new StandardOrder(ORDER_ID, CUSTOMER_ID, RESTAURANT_ID, items, null, CREATED_AT)),
                () -> assertThrows(IllegalArgumentException.class,
                        () -> new StandardOrder(ORDER_ID, CUSTOMER_ID, RESTAURANT_ID, items, ADDRESS, null)));
    }

    @Test
    void shouldRejectNullEmptyOrNullElementItemLists() {
        assertAll(
                () -> assertThrows(IllegalArgumentException.class,
                        () -> new StandardOrder(ORDER_ID, CUSTOMER_ID, RESTAURANT_ID, null, ADDRESS, CREATED_AT)),
                () -> assertThrows(IllegalArgumentException.class,
                        () -> new StandardOrder(ORDER_ID, CUSTOMER_ID, RESTAURANT_ID, List.of(), ADDRESS, CREATED_AT)),
                () -> assertThrows(IllegalArgumentException.class,
                        () -> new StandardOrder(ORDER_ID, CUSTOMER_ID, RESTAURANT_ID,
                                Arrays.asList(item("10.00", 1), null), ADDRESS, CREATED_AT)));
    }

    // ---- valid transitions ----

    @Test
    void shouldFollowFullLifecycleToDelivered() {
        StandardOrder order = newOrder();

        order.transitionTo(OrderStatus.CONFIRMED);
        assertEquals(OrderStatus.CONFIRMED, order.getStatus());
        order.transitionTo(OrderStatus.PREPARING);
        assertEquals(OrderStatus.PREPARING, order.getStatus());
        order.transitionTo(OrderStatus.READY);
        assertEquals(OrderStatus.READY, order.getStatus());
        order.assignDriver(DRIVER_ID);
        order.transitionTo(OrderStatus.OUT_FOR_DELIVERY);
        assertEquals(OrderStatus.OUT_FOR_DELIVERY, order.getStatus());
        order.transitionTo(OrderStatus.DELIVERED);
        assertEquals(OrderStatus.DELIVERED, order.getStatus());
    }

    // ---- invalid transitions ----

    @Test
    void shouldRejectSkippingAStateFromPending() {
        StandardOrder order = newOrder();

        assertThrows(IllegalStateException.class, () -> order.transitionTo(OrderStatus.PREPARING));
        assertEquals(OrderStatus.PENDING, order.getStatus());
    }

    @Test
    void shouldRejectBackwardTransition() {
        StandardOrder order = orderAt(OrderStatus.PREPARING);

        assertThrows(IllegalStateException.class, () -> order.transitionTo(OrderStatus.CONFIRMED));
        assertEquals(OrderStatus.PREPARING, order.getStatus());
    }

    @Test
    void shouldRejectTransitionToSameState() {
        StandardOrder order = newOrder();

        assertThrows(IllegalStateException.class, () -> order.transitionTo(OrderStatus.PENDING));
    }

    @Test
    void shouldRejectNullTarget() {
        StandardOrder order = newOrder();

        assertThrows(IllegalArgumentException.class, () -> order.transitionTo(null));
    }

    @Test
    void shouldRejectCancelledAsTransitionTarget() {
        StandardOrder order = newOrder();

        assertThrows(IllegalStateException.class, () -> order.transitionTo(OrderStatus.CANCELLED));
        assertEquals(OrderStatus.PENDING, order.getStatus());
    }

    @Test
    void shouldRejectOutForDeliveryWithoutAssignedDriver() {
        StandardOrder order = orderAt(OrderStatus.READY);

        assertThrows(IllegalStateException.class, () -> order.transitionTo(OrderStatus.OUT_FOR_DELIVERY));
        assertEquals(OrderStatus.READY, order.getStatus());
    }

    @ParameterizedTest
    @EnumSource(OrderStatus.class)
    void shouldNotAllowAnyTransitionOutOfDelivered(OrderStatus target) {
        StandardOrder order = orderAt(OrderStatus.DELIVERED);

        assertThrows(IllegalStateException.class, () -> order.transitionTo(target));
        assertEquals(OrderStatus.DELIVERED, order.getStatus());
    }

    @ParameterizedTest
    @EnumSource(OrderStatus.class)
    void shouldNotAllowAnyTransitionOutOfCancelled(OrderStatus target) {
        StandardOrder order = newOrder();
        order.cancel();

        assertThrows(IllegalStateException.class, () -> order.transitionTo(target));
        assertEquals(OrderStatus.CANCELLED, order.getStatus());
    }

    // ---- cancellation ----

    @Test
    void shouldCancelPendingOrder() {
        StandardOrder order = newOrder();

        order.cancel();

        assertEquals(OrderStatus.CANCELLED, order.getStatus());
    }

    @ParameterizedTest
    @EnumSource(value = OrderStatus.class, names = {"CONFIRMED", "PREPARING", "READY", "OUT_FOR_DELIVERY", "DELIVERED"})
    void shouldRejectCancellationAfterPending(OrderStatus status) {
        StandardOrder order = orderAt(status);

        assertThrows(IllegalStateException.class, order::cancel);
        assertEquals(status, order.getStatus());
    }

    @Test
    void shouldRejectCancellingTwice() {
        StandardOrder order = newOrder();
        order.cancel();

        assertThrows(IllegalStateException.class, order::cancel);
    }

    // ---- driver assignment ----

    @Test
    void shouldAssignDriverWhenReady() {
        StandardOrder order = orderAt(OrderStatus.READY);

        order.assignDriver(DRIVER_ID);

        assertEquals(DRIVER_ID, order.getAssignedDriverId().orElseThrow());
    }

    @ParameterizedTest
    @EnumSource(value = OrderStatus.class, names = {"PENDING", "CONFIRMED", "PREPARING", "OUT_FOR_DELIVERY", "DELIVERED", "CANCELLED"})
    void shouldRejectDriverAssignmentUnlessReady(OrderStatus status) {
        StandardOrder order = status == OrderStatus.CANCELLED ? cancelledOrder() : orderAt(status);

        assertThrows(IllegalStateException.class, () -> order.assignDriver(UUID.randomUUID()));
    }

    @Test
    void shouldRejectNullDriverId() {
        StandardOrder order = orderAt(OrderStatus.READY);

        assertThrows(IllegalArgumentException.class, () -> order.assignDriver(null));
    }

    @Test
    void shouldRejectSecondDriverAssignment() {
        StandardOrder order = orderAt(OrderStatus.READY);
        order.assignDriver(DRIVER_ID);

        assertThrows(IllegalStateException.class, () -> order.assignDriver(UUID.randomUUID()));
        assertEquals(DRIVER_ID, order.getAssignedDriverId().orElseThrow());
    }

    private static StandardOrder cancelledOrder() {
        StandardOrder order = newOrder();
        order.cancel();
        return order;
    }

    // ---- type rules ----

    @Test
    void shouldNotRequireExpressPricing() {
        assertFalse(newOrder().requiresExpressPricing());
    }

    @Test
    void shouldAcceptAnyClockWhenValidatingTypeRules() {
        assertDoesNotThrow(() -> newOrder().validateTypeRules(Clock.systemUTC()));
    }
}
