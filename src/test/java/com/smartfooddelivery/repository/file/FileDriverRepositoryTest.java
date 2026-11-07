package com.smartfooddelivery.repository.file;

import com.smartfooddelivery.domain.model.BicycleDriver;
import com.smartfooddelivery.domain.model.CarDriver;
import com.smartfooddelivery.domain.model.Driver;
import com.smartfooddelivery.domain.model.ElectricVehicleDriver;
import com.smartfooddelivery.domain.model.GeoLocation;
import com.smartfooddelivery.domain.model.MotorcycleDriver;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.nio.file.Path;
import java.util.List;

import static com.smartfooddelivery.repository.file.PersistenceFixtures.LOCATION;
import static com.smartfooddelivery.repository.file.PersistenceFixtures.ORDER;
import static com.smartfooddelivery.repository.file.PersistenceFixtures.id;
import static com.smartfooddelivery.repository.file.PersistenceFixtures.order;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FileDriverRepositoryTest {
    @TempDir Path directory;

    @ParameterizedTest
    @ValueSource(strings = {"bicycle", "motorcycle", "car", "electric"})
    void shouldRestoreSubtypeConfigurationAndEligibilityBoundaries(String kind) {
        Driver original = switch (kind) {
            case "bicycle" -> new BicycleDriver(id(20), "Bicycle", LOCATION, 10, 5);
            case "motorcycle" -> new MotorcycleDriver(id(20), "Motorcycle", LOCATION, 30, 5);
            case "car" -> new CarDriver(id(20), "Car", LOCATION, 40, 2);
            default -> new ElectricVehicleDriver(id(20), "EV", LOCATION, 50, 6);
        };
        var repository = new FileDriverRepository(directory);
        repository.save(original);

        Driver restored = new FileDriverRepository(directory).findById(id(20)).orElseThrow();

        assertNotSame(original, restored);
        assertEquals(original.getClass(), restored.getClass());
        assertEquals(original.getAverageSpeedKmh(), restored.getAverageSpeedKmh());
        assertTrue(restored.isAvailable());
        assertTrue(restored.supportsDelivery(order(ORDER), 1, 5));
        if (kind.equals("car")) {
            CarDriver replacement = new CarDriver(id(20), "Small car", LOCATION, 40, 1);
            repository.save(replacement);
            assertFalse(new FileDriverRepository(directory).findById(id(20)).orElseThrow().supportsDelivery(order(ORDER), 1, 5));
        } else {
            assertFalse(restored.supportsDelivery(order(ORDER), 1, Math.nextUp(5.0)));
        }
        if (restored instanceof ElectricVehicleDriver electric) assertEquals(6, electric.getRemainingRangeKm());
    }

    @Test
    void shouldPersistBusyAvailabilityLocationAndReplacementWithoutDuplicates() {
        var repository = new FileDriverRepository(directory);
        var first = new CarDriver(id(20), "First", LOCATION, 40, 2);
        var second = new BicycleDriver(id(21), "Second", LOCATION, 10, 5);
        repository.save(first);
        repository.save(second);
        var snapshot = repository.findAll();
        first.markBusy();
        first.updateLocation(new GeoLocation(32, 36));
        repository.save(first);
        Driver restored = new FileDriverRepository(directory).findById(id(20)).orElseThrow();
        assertFalse(restored.isAvailable());
        assertEquals(32, restored.getCurrentLocation().getLatitude());
        assertEquals(36, restored.getCurrentLocation().getLongitude());
        restored.markAvailable();
        var updated = new FileDriverRepository(directory);
        updated.save(restored);
        assertTrue(new FileDriverRepository(directory).findById(id(20)).orElseThrow().isAvailable());
        updated.save(new ElectricVehicleDriver(id(20), "Replacement", LOCATION, 50, 20));
        var finalRepository = new FileDriverRepository(directory);
        assertInstanceOf(ElectricVehicleDriver.class, finalRepository.findById(id(20)).orElseThrow());
        assertEquals(List.of(id(20), id(21)), finalRepository.findAll().stream().map(Driver::getId).toList());
        assertThrows(UnsupportedOperationException.class, snapshot::clear);
    }
}
