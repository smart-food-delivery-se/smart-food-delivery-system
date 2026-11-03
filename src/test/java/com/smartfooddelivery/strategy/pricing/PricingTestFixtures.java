package com.smartfooddelivery.strategy.pricing;

import com.smartfooddelivery.domain.model.DeliveryAddress;
import com.smartfooddelivery.domain.model.ExpressOrder;
import com.smartfooddelivery.domain.model.GeoLocation;
import com.smartfooddelivery.domain.model.Order;
import com.smartfooddelivery.domain.model.OrderItem;
import com.smartfooddelivery.domain.model.ScheduledOrder;
import com.smartfooddelivery.domain.model.StandardOrder;
import org.junit.jupiter.params.provider.Arguments;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;

final class PricingTestFixtures {
    static final Instant AT = Instant.parse("2026-01-15T18:30:00Z");

    private PricingTestFixtures() { }

    static Order order(String type) {
        UUID id = UUID.fromString("00000000-0000-4000-8000-000000000701");
        UUID customer = UUID.fromString("00000000-0000-4000-8000-000000000702");
        UUID restaurant = UUID.fromString("00000000-0000-4000-8000-000000000703");
        List<OrderItem> items = List.of(new OrderItem(
                UUID.fromString("00000000-0000-4000-8000-000000000704"),
                "Sample meal", new BigDecimal("100.00"), 1));
        DeliveryAddress address = new DeliveryAddress("12 Main St", "Sample City", null, new GeoLocation(31, 35));
        return switch (type) {
            case "standard" -> new StandardOrder(id, customer, restaurant, items, address, AT);
            case "scheduled" -> new ScheduledOrder(id, customer, restaurant, items, address, AT, AT.plusSeconds(3600));
            case "express" -> new ExpressOrder(id, customer, restaurant, items, address, AT);
            default -> throw new IllegalArgumentException("Unknown fixture order type");
        };
    }

    static Stream<Order> nonExpressOrders() {
        return Stream.of(order("standard"), order("scheduled"));
    }

    static Stream<Arguments> invalidNonExpressInputs() {
        return invalidInputs(order("standard"), order("express"));
    }

    static Stream<Arguments> invalidExpressInputs() {
        return invalidInputs(order("express"), order("standard"));
    }

    private static Stream<Arguments> invalidInputs(Order supported, Order incompatible) {
        return Stream.of(
                Arguments.of(null, BigDecimal.TEN, AT),
                Arguments.of(incompatible, BigDecimal.TEN, AT),
                Arguments.of(supported, null, AT),
                Arguments.of(supported, new BigDecimal("-0.00001"), AT),
                Arguments.of(supported, BigDecimal.TEN, null));
    }

    static void assertAmount(String expected, BigDecimal actual) {
        assertAll(
                () -> assertEquals(0, new BigDecimal(expected).compareTo(actual)),
                () -> assertEquals(2, actual.scale()));
    }
}
