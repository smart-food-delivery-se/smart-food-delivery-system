package com.smartfooddelivery.repository.memory;

import com.smartfooddelivery.domain.enums.DriverStatus;
import com.smartfooddelivery.domain.model.BicycleDriver;
import com.smartfooddelivery.domain.model.CarDriver;
import com.smartfooddelivery.domain.model.Driver;
import com.smartfooddelivery.domain.model.ElectricVehicleDriver;
import com.smartfooddelivery.domain.model.GeoLocation;
import com.smartfooddelivery.domain.model.MotorcycleDriver;
import com.smartfooddelivery.repository.DriverRepository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class InMemoryDriverRepositoryTest {
    private static final UUID ID = new UUID(0, 23);
    private static final GeoLocation LOCATION = new GeoLocation(31.95, 35.91);

    private Driver driver(UUID id) {
        return new CarDriver(id, "Car Driver", LOCATION, 60, 10);
    }

    @Test
    void shouldSaveAndFindExactDriverThroughRepositoryInterface() {
        DriverRepository repository = new InMemoryDriverRepository();
        Driver driver = driver(ID);
        repository.save(driver);

        Optional<Driver> found = repository.findById(ID);

        assertTrue(found.isPresent());
        assertSame(driver, found.orElseThrow());
        assertEquals(ID, found.orElseThrow().getId());
    }

    @Test
    void shouldReturnEmptyOptionalForUnknownIdInEmptyAndPopulatedRepository() {
        DriverRepository repository = new InMemoryDriverRepository();
        UUID unknown = new UUID(0, 99);
        assertEquals(Optional.empty(), repository.findById(unknown));
        repository.save(driver(ID));

        assertEquals(Optional.empty(), repository.findById(unknown));
        assertEquals(1, repository.findAll().size());
    }

    @Test
    void shouldReturnEmptyListBeforeAnySave() {
        DriverRepository repository = new InMemoryDriverRepository();

        assertTrue(repository.findAll().isEmpty());
    }

    @Test
    void shouldStoreEveryDriverSubtypeInFirstSavedOrderAndPreserveIdentity() {
        DriverRepository repository = new InMemoryDriverRepository();
        List<Driver> drivers = List.of(
                new BicycleDriver(new UUID(0, 1), "Bicycle", LOCATION, 15, 5),
                new MotorcycleDriver(new UUID(0, 2), "Motorcycle", LOCATION, 40, 20),
                driver(ID),
                new ElectricVehicleDriver(new UUID(0, 4), "EV", LOCATION, 60, 50));
        drivers.forEach(repository::save);

        List<Driver> stored = repository.findAll();

        assertEquals(drivers, stored);
        assertEquals(4, stored.size());
        for (int i = 0; i < drivers.size(); i++) {
            assertSame(drivers.get(i), stored.get(i));
            assertSame(drivers.get(i), repository.findById(drivers.get(i).getId()).orElseThrow());
        }
    }

    @Test
    void shouldReplaceSameUuidWithoutDuplicatingOrChangingInsertionOrder() {
        DriverRepository repository = new InMemoryDriverRepository();
        Driver original = driver(ID);
        Driver other = driver(new UUID(0, 24));
        Driver replacement = new ElectricVehicleDriver(ID, "Replacement", LOCATION, 50, 30);
        replacement.markBusy();
        repository.save(original);
        repository.save(other);

        repository.save(replacement);

        assertEquals(List.of(replacement, other), repository.findAll());
        assertSame(replacement, repository.findById(ID).orElseThrow());
        assertEquals(DriverStatus.BUSY, repository.findById(ID).orElseThrow().getStatus());
        assertEquals(2, repository.findAll().size());
    }

    @Test
    void shouldKeepSingleEntryWhenSameObjectIsSavedAgain() {
        DriverRepository repository = new InMemoryDriverRepository();
        Driver driver = driver(ID);
        repository.save(driver);

        repository.save(driver);

        assertEquals(List.of(driver), repository.findAll());
        assertSame(driver, repository.findById(ID).orElseThrow());
    }

    @Test
    void shouldRejectCollectionMutationsWithoutChangingStoredDrivers() {
        DriverRepository repository = new InMemoryDriverRepository();
        Driver driver = driver(ID);
        repository.save(driver);
        List<Driver> snapshot = repository.findAll();

        assertThrows(UnsupportedOperationException.class, () -> snapshot.add(driver(new UUID(0, 24))));
        assertThrows(UnsupportedOperationException.class, () -> snapshot.remove(driver));
        assertThrows(UnsupportedOperationException.class, snapshot::clear);
        assertThrows(UnsupportedOperationException.class, () -> snapshot.set(0, driver(new UUID(0, 25))));
        assertEquals(List.of(driver), repository.findAll());
    }

    @Test
    void shouldKeepEarlierSnapshotStructurallyIndependentOfLaterSaves() {
        DriverRepository repository = new InMemoryDriverRepository();
        Driver original = driver(ID);
        repository.save(original);
        List<Driver> snapshot = repository.findAll();
        Driver replacement = driver(ID);

        repository.save(replacement);
        repository.save(driver(new UUID(0, 24)));

        assertEquals(List.of(original), snapshot);
        assertSame(original, snapshot.getFirst());
        assertSame(replacement, repository.findAll().getFirst());
        assertEquals(2, repository.findAll().size());
    }

    @Test
    void shouldPreserveBusyStatusAndExposeSubsequentValidDriverChanges() {
        DriverRepository repository = new InMemoryDriverRepository();
        Driver driver = driver(ID);
        driver.markBusy();
        repository.save(driver);
        List<Driver> snapshot = repository.findAll();
        assertEquals(DriverStatus.BUSY, repository.findById(ID).orElseThrow().getStatus());

        driver.markAvailable();
        GeoLocation moved = new GeoLocation(32, 36);
        driver.updateLocation(moved);

        assertTrue(repository.findById(ID).orElseThrow().isAvailable());
        assertSame(moved, snapshot.getFirst().getCurrentLocation());
        snapshot.getFirst().markBusy();
        assertFalse(repository.findById(ID).orElseThrow().isAvailable());
    }

    @Test
    void shouldRejectNullInputsWithoutChangingExistingRecords() {
        DriverRepository repository = new InMemoryDriverRepository();
        Driver driver = driver(ID);
        repository.save(driver);

        assertThrows(IllegalArgumentException.class, () -> repository.save(null));
        assertThrows(IllegalArgumentException.class, () -> repository.findById(null));
        assertEquals(List.of(driver), repository.findAll());
        assertSame(driver, repository.findById(ID).orElseThrow());
    }

    @Test
    void shouldKeepRepositoryInstancesIndependent() {
        DriverRepository first = new InMemoryDriverRepository();
        DriverRepository second = new InMemoryDriverRepository();
        Driver original = driver(ID);
        first.save(original);
        assertTrue(second.findAll().isEmpty());
        assertTrue(second.findById(ID).isEmpty());
        Driver other = driver(ID);

        second.save(other);

        assertSame(original, first.findById(ID).orElseThrow());
        assertSame(other, second.findById(ID).orElseThrow());
        assertEquals(1, first.findAll().size());
        assertEquals(1, second.findAll().size());
    }
}
