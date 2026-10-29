package com.smartfooddelivery.domain.model;

import com.smartfooddelivery.domain.enums.DriverStatus;
import com.smartfooddelivery.domain.enums.OrderStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MotorcycleDriverTest {
    private static final UUID ID = new UUID(0, 12);
    private static final GeoLocation LOCATION = new GeoLocation(31.95, 35.91);

    private MotorcycleDriver driver(double limit) {
        return new MotorcycleDriver(ID, "Test Driver", LOCATION, 40, limit);
    }

    private Order order() {
        return new StandardOrder(new UUID(0, 1), new UUID(0, 2), new UUID(0, 3),
                List.of(new OrderItem(new UUID(0, 4), "Wrap", BigDecimal.ONE, 1)),
                new DeliveryAddress("Street", "City", "", LOCATION),
                Instant.parse("2026-10-28T09:00:00Z"));
    }

    @Test
    void shouldAcceptWithinAndAtLimitAndRejectBeyondIt() {
        MotorcycleDriver driver = driver(20);
        Order order = order();
        assertTrue(driver.supportsDelivery(order, 0, 0));
        assertTrue(driver.supportsDelivery(order, 1, Math.nextDown((double) 20)));
        assertTrue(driver.supportsDelivery(order, 1, 20));
        assertFalse(driver.supportsDelivery(order, 1, Math.nextUp((double) 20)));
    }

    @Test
    void shouldUseDeliveryLegRatherThanPickupOrSum() {
        MotorcycleDriver driver = driver(20);
        Order order = order();
        assertTrue(driver.supportsDelivery(order, 20 * 10, 20));
        assertFalse(driver.supportsDelivery(order, 0, 20 + 1));
    }

    @Test
    void shouldUseEachDriversConfiguredLimit() {
        Order order = order();
        assertFalse(driver(2).supportsDelivery(order, 1, 3));
        assertTrue(driver(4).supportsDelivery(order, 1, 3));
    }

    @Test
    void shouldSupportZeroLimitForZeroDeliveryDistanceOnly() {
        MotorcycleDriver driver = driver(0);
        Order order = order();
        assertTrue(driver.supportsDelivery(order, 1, 0));
        assertFalse(driver.supportsDelivery(order, 1, 0.0001));
    }

    @Test
    void shouldKeepTypeSuitabilitySeparateFromAvailabilityAndNotMutateOrder() {
        MotorcycleDriver driver = driver(20);
        Order order = order();
        driver.markBusy();
        assertTrue(driver.supportsDelivery(order, 1, 1));
        assertFalse(driver.isAvailable());
        assertEquals(DriverStatus.BUSY, driver.getStatus());
        assertEquals(OrderStatus.PENDING, order.getStatus());
        assertTrue(order.getAssignedDriverId().isEmpty());
        assertEquals(LOCATION, driver.getCurrentLocation());
    }

    @Test
    void shouldRejectNullOrderWithoutChangingAvailability() {
        MotorcycleDriver driver = driver(20);
        assertThrows(IllegalArgumentException.class, () -> driver.supportsDelivery(null, 1, 1));
        assertTrue(driver.isAvailable());
    }

    @ParameterizedTest
    @ValueSource(doubles = {-0.001, Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY})
    void shouldRejectInvalidMaximumDistance(double limit) {
        assertThrows(IllegalArgumentException.class, () -> driver(limit));
    }

    @ParameterizedTest
    @ValueSource(doubles = {-0.001, Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY})
    void shouldRejectInvalidPickupDistance(double distance) {
        MotorcycleDriver driver = driver(20);
        Order order = order();
        assertThrows(IllegalArgumentException.class, () -> driver.supportsDelivery(order, distance, 1));
        assertTrue(driver.isAvailable());
        assertEquals(OrderStatus.PENDING, order.getStatus());
    }

    @ParameterizedTest
    @ValueSource(doubles = {-0.001, Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY})
    void shouldRejectInvalidDeliveryDistance(double distance) {
        MotorcycleDriver driver = driver(20);
        Order order = order();
        assertThrows(IllegalArgumentException.class, () -> driver.supportsDelivery(order, 1, distance));
        assertTrue(driver.isAvailable());
        assertTrue(order.getAssignedDriverId().isEmpty());
    }
}
