package com.smartfooddelivery.domain.model;

import com.smartfooddelivery.domain.enums.DriverStatus;
import com.smartfooddelivery.domain.enums.OrderStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CarDriverTest {
    private static final UUID ID = new UUID(0, 21);
    private static final GeoLocation LOCATION = new GeoLocation(31.95, 35.91);

    private CarDriver driver(int capacity) {
        return new CarDriver(ID, "Car Driver", LOCATION, 60, capacity);
    }

    private Order order(int... quantities) {
        List<OrderItem> items = new ArrayList<>();
        for (int i = 0; i < quantities.length; i++) {
            items.add(new OrderItem(new UUID(1, i), "Item " + i, BigDecimal.ONE, quantities[i]));
        }
        return new StandardOrder(new UUID(0, 1), new UUID(0, 2), new UUID(0, 3), items,
                new DeliveryAddress("Street", "Amman", "", LOCATION),
                Instant.parse("2026-11-01T10:00:00Z"));
    }

    @Test
    void shouldPreserveInheritedInformationAndStartAvailable() {
        Driver driver = driver(10);

        assertEquals(ID, driver.getId());
        assertSame(LOCATION, driver.getCurrentLocation());
        assertEquals(60, driver.getAverageSpeedKmh());
        assertEquals(DriverStatus.AVAILABLE, driver.getStatus());
        assertTrue(driver.isAvailable());
    }

    @ParameterizedTest
    @CsvSource({"4,true", "5,true", "6,false"})
    void shouldCompareQuantityWithConfiguredCapacity(int quantity, boolean eligible) {
        Driver driver = driver(5);
        Order order = order(quantity);

        assertEquals(eligible, driver.supportsDelivery(order, 2, 3));
    }

    @Test
    void shouldSumQuantitiesAcrossDifferentItemsRatherThanCountLines() {
        Order order = order(2, 3, 4);

        assertFalse(driver(8).supportsDelivery(order, 1, 1));
        assertTrue(driver(9).supportsDelivery(order, 1, 1));
        assertTrue(driver(10).supportsDelivery(order, 1, 1));
    }

    @Test
    void shouldRejectQuantitySumBeyondIntegerMaximumWithoutOverflow() {
        CarDriver driver = driver(Integer.MAX_VALUE);

        assertTrue(driver.supportsDelivery(order(Integer.MAX_VALUE), 0, 0));
        assertFalse(driver.supportsDelivery(order(Integer.MAX_VALUE, 1), 0, 0));
    }

    @Test
    void shouldAcceptSmallestCapacityWithoutAddingDistanceRestrictions() {
        CarDriver driver = driver(1);
        Order order = order(1);

        assertTrue(driver.supportsDelivery(order, 0, 0));
        assertTrue(driver.supportsDelivery(order, Double.MAX_VALUE, Double.MAX_VALUE));
    }

    @Test
    void shouldPreserveOrderAndBusyDriverStateDuringEligibilityChecks() {
        Driver driver = driver(5);
        Order order = order(2, 3);
        List<OrderItem> items = List.copyOf(order.getItems());
        BigDecimal subtotal = order.calculateSubtotal();
        driver.markBusy();

        assertTrue(driver.supportsDelivery(order, 1, 2));
        assertFalse(driver.supportsDelivery(order(6), 1, 2));
        assertEquals(DriverStatus.BUSY, driver.getStatus());
        assertFalse(driver.isAvailable());
        assertSame(LOCATION, driver.getCurrentLocation());
        assertEquals(OrderStatus.PENDING, order.getStatus());
        assertTrue(order.getAssignedDriverId().isEmpty());
        assertEquals(items, order.getItems());
        assertEquals(subtotal, order.calculateSubtotal());

        driver.markAvailable();
        GeoLocation moved = new GeoLocation(32, 36);
        driver.updateLocation(moved);
        assertTrue(driver.isAvailable());
        assertSame(moved, driver.getCurrentLocation());
        assertTrue(driver.supportsDelivery(order, 1, 2));
    }

    @ParameterizedTest
    @ValueSource(ints = {0, -1, Integer.MIN_VALUE})
    void shouldRejectNonpositiveCapacity(int capacity) {
        assertThrows(IllegalArgumentException.class, () -> driver(capacity));
    }

    @Test
    void shouldRejectMissingIdOrLocationThroughInheritedValidation() {
        assertThrows(IllegalArgumentException.class,
                () -> new CarDriver(null, "Driver", LOCATION, 60, 5));
        assertThrows(IllegalArgumentException.class,
                () -> new CarDriver(ID, "Driver", null, 60, 5));
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "\t"})
    void shouldRejectInvalidNameThroughInheritedValidation(String name) {
        assertThrows(IllegalArgumentException.class,
                () -> new CarDriver(ID, name, LOCATION, 60, 5));
    }

    @ParameterizedTest
    @ValueSource(doubles = {0, -1, Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY})
    void shouldRejectInvalidSpeedThroughInheritedValidation(double speed) {
        assertThrows(IllegalArgumentException.class,
                () -> new CarDriver(ID, "Driver", LOCATION, speed, 5));
    }

    @Test
    void shouldRejectNullOrderWithoutChangingDriver() {
        CarDriver driver = driver(5);

        assertThrows(IllegalArgumentException.class, () -> driver.supportsDelivery(null, 1, 1));
        assertTrue(driver.isAvailable());
    }

    @ParameterizedTest
    @ValueSource(doubles = {-1, Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY})
    void shouldRejectInvalidPickupDistance(double distance) {
        CarDriver driver = driver(5);
        Order order = order(1);

        assertThrows(IllegalArgumentException.class, () -> driver.supportsDelivery(order, distance, 1));
        assertTrue(driver.isAvailable());
        assertEquals(OrderStatus.PENDING, order.getStatus());
    }

    @ParameterizedTest
    @ValueSource(doubles = {-1, Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY})
    void shouldRejectInvalidDeliveryDistanceEvenForOverCapacityOrder(double distance) {
        CarDriver driver = driver(5);
        Order order = order(6);

        assertThrows(IllegalArgumentException.class, () -> driver.supportsDelivery(order, 1, distance));
        assertTrue(driver.isAvailable());
        assertTrue(order.getAssignedDriverId().isEmpty());
    }
}
