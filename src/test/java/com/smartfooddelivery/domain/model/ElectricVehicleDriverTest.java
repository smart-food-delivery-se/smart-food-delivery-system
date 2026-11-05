package com.smartfooddelivery.domain.model;

import com.smartfooddelivery.domain.enums.DriverStatus;
import com.smartfooddelivery.domain.enums.OrderStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ElectricVehicleDriverTest {
    private static final UUID ID = new UUID(0, 22);
    private static final GeoLocation LOCATION = new GeoLocation(31.95, 35.91);

    private ElectricVehicleDriver driver(double range) {
        return new ElectricVehicleDriver(ID, "EV Driver", LOCATION, 60, range);
    }

    private Order order() {
        return new StandardOrder(new UUID(0, 1), new UUID(0, 2), new UUID(0, 3),
                List.of(new OrderItem(new UUID(0, 4), "Wrap", BigDecimal.ONE, 2)),
                new DeliveryAddress("Street", "Amman", "", LOCATION),
                Instant.parse("2026-11-01T10:00:00Z"));
    }

    @Test
    void shouldPreserveInheritedInformationAndConfiguredRange() {
        ElectricVehicleDriver driver = driver(10);

        assertEquals(ID, driver.getId());
        assertSame(LOCATION, driver.getCurrentLocation());
        assertEquals(60, driver.getAverageSpeedKmh());
        assertEquals(DriverStatus.AVAILABLE, driver.getStatus());
        assertTrue(driver.isAvailable());
        assertEquals(10, driver.getRemainingRangeKm());
    }

    @ParameterizedTest
    @CsvSource({"11,4,6,true", "10,4,6,true", "9,4,6,false",
            "10,11,0,false", "10,0,11,false", "10,6,6,false",
            "0,0,0,true", "0,0,0.001,false", "0,0.001,0,false"})
    void shouldRequireRangeForBothJourneyLegs(double range, double pickup, double delivery,
                                             boolean eligible) {
        Driver driver = driver(range);
        Order order = order();

        assertEquals(eligible, driver.supportsDelivery(order, pickup, delivery));
    }

    @Test
    void shouldRespectFloatingPointValuesImmediatelyAroundRangeBoundary() {
        ElectricVehicleDriver driver = driver(10);
        Order order = order();

        assertTrue(driver.supportsDelivery(order, 0, Math.nextDown(10.0)));
        assertTrue(driver.supportsDelivery(order, 0, 10));
        assertFalse(driver.supportsDelivery(order, 0, Math.nextUp(10.0)));
    }

    @Test
    void shouldRejectJourneyExceedingLargestFiniteRangeWithoutOverflowAcceptance() {
        ElectricVehicleDriver driver = driver(Double.MAX_VALUE);
        Order order = order();

        assertTrue(driver.supportsDelivery(order, Double.MAX_VALUE, 0));
        assertFalse(driver.supportsDelivery(order, Double.MAX_VALUE, Double.MAX_VALUE));
        assertEquals(Double.MAX_VALUE, driver.getRemainingRangeKm());
    }

    @Test
    void shouldKeepRangeDriverAndOrderUnchangedAcrossRepeatedChecks() {
        ElectricVehicleDriver driver = driver(10);
        Order order = order();
        List<OrderItem> items = List.copyOf(order.getItems());
        BigDecimal subtotal = order.calculateSubtotal();
        driver.markBusy();

        assertTrue(driver.supportsDelivery(order, 4, 6));
        assertTrue(driver.supportsDelivery(order, 4, 6));
        assertFalse(driver.supportsDelivery(order, 6, 6));
        assertEquals(10, driver.getRemainingRangeKm());
        assertEquals(DriverStatus.BUSY, driver.getStatus());
        assertFalse(driver.isAvailable());
        assertSame(LOCATION, driver.getCurrentLocation());
        assertEquals(OrderStatus.PENDING, order.getStatus());
        assertTrue(order.getAssignedDriverId().isEmpty());
        assertEquals(items, order.getItems());
        assertEquals(subtotal, order.calculateSubtotal());
    }

    @ParameterizedTest
    @ValueSource(doubles = {-1, Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY})
    void shouldRejectInvalidRange(double range) {
        assertThrows(IllegalArgumentException.class, () -> driver(range));
    }

    @Test
    void shouldRejectNullOrderWithoutChangingRangeOrAvailability() {
        ElectricVehicleDriver driver = driver(10);

        assertThrows(IllegalArgumentException.class, () -> driver.supportsDelivery(null, 1, 1));
        assertEquals(10, driver.getRemainingRangeKm());
        assertTrue(driver.isAvailable());
    }

    @ParameterizedTest
    @ValueSource(doubles = {-1, Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY})
    void shouldRejectInvalidPickupDistance(double distance) {
        ElectricVehicleDriver driver = driver(10);
        Order order = order();

        assertThrows(IllegalArgumentException.class, () -> driver.supportsDelivery(order, distance, 1));
        assertEquals(10, driver.getRemainingRangeKm());
        assertTrue(driver.isAvailable());
        assertEquals(OrderStatus.PENDING, order.getStatus());
    }

    @ParameterizedTest
    @ValueSource(doubles = {-1, Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY})
    void shouldRejectInvalidDeliveryDistanceEvenWhenPickupExceedsRange(double distance) {
        ElectricVehicleDriver driver = driver(10);
        Order order = order();

        assertThrows(IllegalArgumentException.class, () -> driver.supportsDelivery(order, 11, distance));
        assertEquals(10, driver.getRemainingRangeKm());
        assertTrue(order.getAssignedDriverId().isEmpty());
    }
}
