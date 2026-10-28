package com.smartfooddelivery.domain.model;

import com.smartfooddelivery.domain.enums.DriverStatus;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DriverTest {
    private static final UUID ID = new UUID(0, 12);
    private static final GeoLocation LOCATION = new GeoLocation(31.95, 35.91);

    private Driver driver(String type, UUID id, String name, GeoLocation location, double speed) {
        return type.equals("bicycle")
                ? new BicycleDriver(id, name, location, speed, 5)
                : new MotorcycleDriver(id, name, location, speed, 5);
    }

    @ParameterizedTest
    @ValueSource(strings = {"bicycle", "motorcycle"})
    void shouldInitializeAvailableDriverWithSuppliedInformation(String type) {
        Driver driver = driver(type, ID, "Test Driver", LOCATION, 18.5);
        assertEquals(ID, driver.getId());
        assertSame(LOCATION, driver.getCurrentLocation());
        assertEquals(18.5, driver.getAverageSpeedKmh());
        assertEquals(DriverStatus.AVAILABLE, driver.getStatus());
        assertTrue(driver.isAvailable());
    }

    @ParameterizedTest
    @ValueSource(strings = {"bicycle", "motorcycle"})
    void shouldSupportRepeatedBusyAvailableTransitionsWithoutChangingIdentity(String type) {
        Driver driver = driver(type, ID, "Test Driver", LOCATION, 18.5);
        driver.markBusy();
        driver.markBusy();
        assertEquals(DriverStatus.BUSY, driver.getStatus());
        assertFalse(driver.isAvailable());
        driver.markAvailable();
        driver.markAvailable();
        assertEquals(DriverStatus.AVAILABLE, driver.getStatus());
        assertTrue(driver.isAvailable());
        assertEquals(ID, driver.getId());
        assertSame(LOCATION, driver.getCurrentLocation());
        assertEquals(18.5, driver.getAverageSpeedKmh());
    }

    @ParameterizedTest
    @ValueSource(strings = {"bicycle", "motorcycle"})
    void shouldUpdateLocationWhilePreservingBusyStatus(String type) {
        Driver driver = driver(type, ID, "Test Driver", LOCATION, 18.5);
        GeoLocation next = new GeoLocation(-90, 180);
        driver.markBusy();
        driver.updateLocation(next);
        assertSame(next, driver.getCurrentLocation());
        assertEquals(DriverStatus.BUSY, driver.getStatus());
        assertEquals(ID, driver.getId());
    }

    @ParameterizedTest
    @ValueSource(strings = {"bicycle", "motorcycle"})
    void shouldRejectNullLocationUpdateWithoutChangingDriver(String type) {
        Driver driver = driver(type, ID, "Test Driver", LOCATION, 18.5);
        driver.markBusy();
        assertThrows(IllegalArgumentException.class, () -> driver.updateLocation(null));
        assertSame(LOCATION, driver.getCurrentLocation());
        assertEquals(DriverStatus.BUSY, driver.getStatus());
    }

    @ParameterizedTest
    @ValueSource(strings = {"bicycle", "motorcycle"})
    void shouldRejectMissingIdentityAndLocation(String type) {
        assertThrows(IllegalArgumentException.class, () -> driver(type, null, "Driver", LOCATION, 10));
        assertThrows(IllegalArgumentException.class, () -> driver(type, ID, "Driver", null, 10));
    }

    static Stream<Arguments> invalidNames() {
        return Stream.of("bicycle", "motorcycle").flatMap(type ->
                Stream.of(null, "", " ", "\t\r\n", "\u2003").map(name -> Arguments.of(type, name)));
    }

    @ParameterizedTest
    @MethodSource("invalidNames")
    void shouldRejectMissingOrBlankName(String type, String name) {
        assertThrows(IllegalArgumentException.class, () -> driver(type, ID, name, LOCATION, 10));
    }

    static Stream<Arguments> invalidSpeeds() {
        return Stream.of("bicycle", "motorcycle").flatMap(type ->
                Stream.of(0.0, -0.01, Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY)
                        .map(speed -> Arguments.of(type, speed)));
    }

    @ParameterizedTest
    @MethodSource("invalidSpeeds")
    void shouldRejectNonpositiveOrNonfiniteSpeed(String type, double speed) {
        assertThrows(IllegalArgumentException.class, () -> driver(type, ID, "Driver", LOCATION, speed));
    }
}
