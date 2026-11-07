package com.smartfooddelivery.repository.file;

import com.smartfooddelivery.domain.model.Restaurant;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static com.smartfooddelivery.repository.file.PersistenceFixtures.MANAGER;
import static com.smartfooddelivery.repository.file.PersistenceFixtures.RESTAURANT;
import static com.smartfooddelivery.repository.file.PersistenceFixtures.id;
import static com.smartfooddelivery.repository.file.PersistenceFixtures.json;
import static com.smartfooddelivery.repository.file.PersistenceFixtures.restaurant;
import static com.smartfooddelivery.repository.file.PersistenceFixtures.seed;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FileRestaurantRepositoryTest {
    @TempDir Path directory;

    @Test
    void shouldRoundTripRestaurantMenuStatePoliciesAndAllDecimalDigits() throws Exception {
        var repositories = seed(directory);
        Restaurant original = repositories.restaurants().findById(RESTAURANT).orElseThrow();
        var reloaded = new FileRestaurantRepository(directory, repositories.users());
        Restaurant restored = reloaded.findById(RESTAURANT).orElseThrow();

        assertNotSame(original, restored);
        assertSame(restored, reloaded.findAll().getFirst());
        assertEquals(MANAGER, restored.getManagerId());
        assertEquals(new BigDecimal("1.00"), restored.getMinimumOrderValue());
        assertEquals(new BigDecimal("12.3450"), restored.getMenu().getItems().getFirst().getPrice());
        assertEquals(original.getLocation().getLatitude(), restored.getLocation().getLatitude());
        assertTrue(restored.isOpen());
        assertEquals(RESTAURANT.toString(), json(directory.resolve("restaurants.json")).get("records").get(0).get("menu").get("restaurantId").textValue());
    }

    @Test
    void shouldRequireSaveForMutableRestaurantAndMenuChangesAndNeverWriteOnReads() throws Exception {
        var repositories = seed(directory);
        Path file = directory.resolve("restaurants.json");
        byte[] before = Files.readAllBytes(file);
        Restaurant stored = repositories.restaurants().findById(RESTAURANT).orElseThrow();
        repositories.restaurants().findAll();
        assertArrayEquals(before, Files.readAllBytes(file));
        stored.setOpen(false);
        stored.getMenu().getItems().getFirst().setAvailability(false);
        stored.getMenu().getItems().getFirst().changePrice(new BigDecimal("15.00"));
        assertTrue(new FileRestaurantRepository(directory, repositories.users()).findById(RESTAURANT).orElseThrow().isOpen());

        repositories.restaurants().save(stored);

        Restaurant restored = new FileRestaurantRepository(directory, repositories.users()).findById(RESTAURANT).orElseThrow();
        assertFalse(restored.isOpen());
        assertFalse(restored.getMenu().getItems().getFirst().isAvailable());
        assertEquals(new BigDecimal("15.00"), restored.getMenu().getItems().getFirst().getPrice());
    }

    @Test
    void shouldReplaceSameUuidAndRetainImmutableEarlierListSnapshot() {
        var repositories = seed(directory);
        var repository = repositories.restaurants();
        Restaurant original = repository.findById(RESTAURANT).orElseThrow();
        List<Restaurant> snapshot = repository.findAll();
        Restaurant replacement = restaurant(RESTAURANT, "Replacement", false);
        repository.save(restaurant(id(20), "Second", true));
        repository.save(replacement);

        var reloaded = new FileRestaurantRepository(directory, repositories.users());
        assertEquals(List.of(RESTAURANT, id(20)), reloaded.findAll().stream().map(Restaurant::getId).toList());
        assertFalse(reloaded.findById(RESTAURANT).orElseThrow().isOpen());
        assertEquals(List.of(original), snapshot);
        assertThrows(UnsupportedOperationException.class, snapshot::clear);
    }
}
