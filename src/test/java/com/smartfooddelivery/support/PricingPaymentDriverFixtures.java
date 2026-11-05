package com.smartfooddelivery.support;

import com.smartfooddelivery.domain.model.BicycleDriver;
import com.smartfooddelivery.domain.model.DeliveryAddress;
import com.smartfooddelivery.domain.model.Driver;
import com.smartfooddelivery.domain.model.ExpressOrder;
import com.smartfooddelivery.domain.model.GeoLocation;
import com.smartfooddelivery.domain.model.Menu;
import com.smartfooddelivery.domain.model.Order;
import com.smartfooddelivery.domain.model.OrderItem;
import com.smartfooddelivery.domain.model.Restaurant;
import com.smartfooddelivery.domain.model.StandardOrder;
import org.mockito.MockMakers;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.withSettings;

/** Shared deterministic domain fixtures for the service and selection tests. */
public final class PricingPaymentDriverFixtures {
    public static final UUID ORDER_ID = UUID.fromString("00000000-0000-4000-8000-000000001501");
    public static final UUID RESTAURANT_ID = UUID.fromString("00000000-0000-4000-8000-000000001502");
    public static final UUID OTHER_ID = UUID.fromString("00000000-0000-4000-8000-000000001503");
    public static final Instant AT = Instant.parse("2026-01-15T18:30:00Z");
    public static final Clock CLOCK = Clock.fixed(AT, ZoneOffset.UTC);
    private PricingPaymentDriverFixtures() { }

    public static <T> T mockPort(Class<T> type) {
        return mock(type, withSettings().mockMaker(MockMakers.PROXY));
    }

    public static Order order() {
        return order(false, new GeoLocation(0, 0), "100.00", 1);
    }

    public static Order order(boolean express, GeoLocation destination, String unitPrice, int quantity) {
        List<OrderItem> items = List.of(new OrderItem(OTHER_ID, "Sample meal", new BigDecimal(unitPrice), quantity));
        DeliveryAddress address = new DeliveryAddress("12 Main St", "Sample City", null, destination);
        return express
                ? new ExpressOrder(ORDER_ID, OTHER_ID, RESTAURANT_ID, items, address, AT)
                : new StandardOrder(ORDER_ID, OTHER_ID, RESTAURANT_ID, items, address, AT);
    }

    public static Restaurant restaurant() {
        return restaurant(RESTAURANT_ID, new GeoLocation(0, 0));
    }

    public static Restaurant restaurant(UUID id, GeoLocation location) {
        return new Restaurant(id, OTHER_ID, "Sample Restaurant", location, true,
                BigDecimal.ZERO, 1000, new Menu(id, List.of()));
    }

    public static Driver driver(UUID id, double longitude, double speedKmh) {
        return new BicycleDriver(id, "Sample Driver", new GeoLocation(0, longitude), speedKmh, 0);
    }

    public static void assertMoney(String expected, BigDecimal actual) {
        assertAll(
                () -> assertEquals(0, new BigDecimal(expected).compareTo(actual)),
                () -> assertEquals(2, actual.scale(), "Finalized amounts must use two decimal places"));
    }
}
