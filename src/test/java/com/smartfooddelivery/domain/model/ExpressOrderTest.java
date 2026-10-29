package com.smartfooddelivery.domain.model;

import com.smartfooddelivery.domain.enums.OrderStatus;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ExpressOrderTest {

    private static final UUID ORDER_ID = UUID.randomUUID();
    private static final UUID CUSTOMER_ID = UUID.randomUUID();
    private static final UUID RESTAURANT_ID = UUID.randomUUID();
    private static final Instant CREATED_AT = Instant.parse("2026-01-01T10:00:00Z");
    private static final DeliveryAddress ADDRESS =
            new DeliveryAddress("12 Main St", "Amman", null, new GeoLocation(31.95, 35.93));

    private static OrderItem item(String price, int quantity) {
        return new OrderItem(UUID.randomUUID(), "Falafel Wrap", new BigDecimal(price), quantity);
    }

    private static ExpressOrder newOrder() {
        return new ExpressOrder(ORDER_ID, CUSTOMER_ID, RESTAURANT_ID, List.of(item("10.00", 1)), ADDRESS, CREATED_AT);
    }

    @Test
    void shouldStartPendingWithSuppliedFields() {
        ExpressOrder order = newOrder();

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
    void shouldRejectMissingConstructorArguments() {
        List<OrderItem> items = List.of(item("10.00", 1));

        assertAll(
                () -> assertThrows(IllegalArgumentException.class,
                        () -> new ExpressOrder(null, CUSTOMER_ID, RESTAURANT_ID, items, ADDRESS, CREATED_AT)),
                () -> assertThrows(IllegalArgumentException.class,
                        () -> new ExpressOrder(ORDER_ID, null, RESTAURANT_ID, items, ADDRESS, CREATED_AT)),
                () -> assertThrows(IllegalArgumentException.class,
                        () -> new ExpressOrder(ORDER_ID, CUSTOMER_ID, null, items, ADDRESS, CREATED_AT)),
                () -> assertThrows(IllegalArgumentException.class,
                        () -> new ExpressOrder(ORDER_ID, CUSTOMER_ID, RESTAURANT_ID, items, null, CREATED_AT)),
                () -> assertThrows(IllegalArgumentException.class,
                        () -> new ExpressOrder(ORDER_ID, CUSTOMER_ID, RESTAURANT_ID, items, ADDRESS, null)));
    }

    // ---- type rules ----

    @Test
    void shouldRequireExpressPricing() {
        assertTrue(newOrder().requiresExpressPricing());
    }

    @Test
    void shouldAcceptAnyClockWhenValidatingTypeRules() {
        assertDoesNotThrow(() -> newOrder().validateTypeRules(Clock.systemUTC()));
    }
}
