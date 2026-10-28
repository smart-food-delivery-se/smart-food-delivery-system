package com.smartfooddelivery.domain.model;

import com.smartfooddelivery.domain.enums.OrderStatus;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ScheduledOrderTest {

    private static final UUID ORDER_ID = UUID.randomUUID();
    private static final UUID CUSTOMER_ID = UUID.randomUUID();
    private static final UUID RESTAURANT_ID = UUID.randomUUID();
    private static final Instant CREATED_AT = Instant.parse("2026-01-01T10:00:00Z");
    private static final Instant NOW = Instant.parse("2026-01-01T12:00:00Z");
    private static final DeliveryAddress ADDRESS =
            new DeliveryAddress("12 Main St", "Amman", null, new GeoLocation(31.95, 35.93));
    private static final Clock FIXED_CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);

    private static OrderItem item(String price, int quantity) {
        return new OrderItem(UUID.randomUUID(), "Falafel Wrap", new BigDecimal(price), quantity);
    }

    private static ScheduledOrder newOrder(Instant scheduledFor) {
        return new ScheduledOrder(ORDER_ID, CUSTOMER_ID, RESTAURANT_ID, List.of(item("10.00", 1)),
                ADDRESS, CREATED_AT, scheduledFor);
    }

    // ---- creation ----

    @Test
    void shouldStartPendingWithSuppliedFieldsIncludingScheduledFor() {
        Instant scheduledFor = NOW.plusSeconds(3600);
        ScheduledOrder order = newOrder(scheduledFor);

        assertAll(
                () -> assertEquals(OrderStatus.PENDING, order.getStatus()),
                () -> assertEquals(ORDER_ID, order.getId()),
                () -> assertEquals(CUSTOMER_ID, order.getCustomerId()),
                () -> assertEquals(RESTAURANT_ID, order.getRestaurantId()),
                () -> assertEquals(ADDRESS, order.getDeliveryAddress()),
                () -> assertEquals(CREATED_AT, order.getCreatedAt()),
                () -> assertEquals(scheduledFor, order.getScheduledFor()),
                () -> assertTrue(order.getAssignedDriverId().isEmpty()));
    }

    @Test
    void shouldRejectMissingConstructorArguments() {
        List<OrderItem> items = List.of(item("10.00", 1));
        Instant scheduledFor = NOW.plusSeconds(3600);

        assertAll(
                () -> assertThrows(IllegalArgumentException.class,
                        () -> new ScheduledOrder(null, CUSTOMER_ID, RESTAURANT_ID, items, ADDRESS, CREATED_AT, scheduledFor)),
                () -> assertThrows(IllegalArgumentException.class,
                        () -> new ScheduledOrder(ORDER_ID, null, RESTAURANT_ID, items, ADDRESS, CREATED_AT, scheduledFor)),
                () -> assertThrows(IllegalArgumentException.class,
                        () -> new ScheduledOrder(ORDER_ID, CUSTOMER_ID, null, items, ADDRESS, CREATED_AT, scheduledFor)),
                () -> assertThrows(IllegalArgumentException.class,
                        () -> new ScheduledOrder(ORDER_ID, CUSTOMER_ID, RESTAURANT_ID, items, null, CREATED_AT, scheduledFor)),
                () -> assertThrows(IllegalArgumentException.class,
                        () -> new ScheduledOrder(ORDER_ID, CUSTOMER_ID, RESTAURANT_ID, items, ADDRESS, null, scheduledFor)),
                () -> assertThrows(IllegalArgumentException.class,
                        () -> new ScheduledOrder(ORDER_ID, CUSTOMER_ID, RESTAURANT_ID, items, ADDRESS, CREATED_AT, null)));
    }

    // ---- type rules ----

    @Test
    void shouldNotRequireExpressPricing() {
        assertFalse(newOrder(NOW.plusSeconds(3600)).requiresExpressPricing());
    }

    @Test
    void shouldAcceptScheduledTimeInTheFuture() {
        ScheduledOrder order = newOrder(NOW.plusSeconds(3600));

        assertDoesNotThrow(() -> order.validateTypeRules(FIXED_CLOCK));
    }

    @Test
    void shouldRejectScheduledTimeInThePast() {
        ScheduledOrder order = newOrder(NOW.minusSeconds(3600));

        assertThrows(IllegalStateException.class, () -> order.validateTypeRules(FIXED_CLOCK));
    }

    @Test
    void shouldRejectScheduledTimeEqualToNow() {
        ScheduledOrder order = newOrder(NOW);

        assertThrows(IllegalStateException.class, () -> order.validateTypeRules(FIXED_CLOCK));
    }

    @Test
    void shouldAcceptScheduledTimeOneSecondInTheFuture() {
        ScheduledOrder order = newOrder(NOW.plusSeconds(1));

        assertDoesNotThrow(() -> order.validateTypeRules(FIXED_CLOCK));
    }
}
