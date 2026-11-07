package com.smartfooddelivery.repository.memory;

import com.smartfooddelivery.domain.model.GeoLocation;
import com.smartfooddelivery.domain.model.Menu;
import com.smartfooddelivery.domain.model.MenuItem;
import com.smartfooddelivery.domain.model.Restaurant;
import com.smartfooddelivery.repository.RestaurantRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class InMemoryRestaurantRepositoryTest {
    private static final UUID ID = new UUID(0, 201);
    private static final UUID OTHER = new UUID(0, 202);
    private static final UUID MANAGER = new UUID(0, 203);
    private RestaurantRepository repository;

    @BeforeEach
    void setUp() { repository = new InMemoryRestaurantRepository(); }

    @Test
    void shouldReturnEmptyListAndOptionalBeforeAnySave() {
        assertTrue(repository.findAll().isEmpty());
        assertTrue(repository.findById(ID).isEmpty());
    }

    @Test
    void shouldSaveAndReturnExactRestaurantWithUnchangedMenuAndPolicyValues() {
        Restaurant restaurant = restaurant(ID, true);
        repository.save(restaurant);

        Restaurant stored = repository.findById(ID).orElseThrow();

        assertSame(restaurant, stored);
        assertEquals(ID, stored.getId());
        assertEquals(MANAGER, stored.getManagerId());
        assertSame(restaurant.getLocation(), stored.getLocation());
        assertSame(restaurant.getMenu(), stored.getMenu());
        assertEquals(new BigDecimal("10.000"), stored.getMinimumOrderValue());
        assertEquals(new BigDecimal("12.3450"), stored.getMenu().getItems().getFirst().getPrice());
        assertEquals(List.of(restaurant), repository.findAll());
    }

    @Test
    void shouldListAllRestaurantsInFirstSavedOrderWithoutFilteringClosedRestaurants() {
        Restaurant first = restaurant(ID, true);
        Restaurant second = restaurant(OTHER, false);
        repository.save(first);
        repository.save(second);

        assertEquals(List.of(first, second), repository.findAll());
        assertSame(first, repository.findAll().getFirst());
        assertSame(second, repository.findById(OTHER).orElseThrow());
        assertFalse(second.isOpen());
        assertTrue(repository.findById(new UUID(0, 999)).isEmpty());
    }

    @Test
    void shouldReplaceSameUuidWithoutDuplicatesOrChangingInsertionOrder() {
        Restaurant original = restaurant(ID, true);
        Restaurant other = restaurant(OTHER, true);
        Restaurant replacement = restaurant(ID, false);
        repository.save(original);
        repository.save(other);

        repository.save(replacement);

        assertEquals(List.of(replacement, other), repository.findAll());
        assertSame(replacement, repository.findById(ID).orElseThrow());
        assertSame(replacement.getMenu(), repository.findById(ID).orElseThrow().getMenu());
        assertSame(other, repository.findById(OTHER).orElseThrow());
    }

    @Test
    void shouldKeepOnlyOneEntryWhenSameObjectIsSavedAgain() {
        Restaurant restaurant = restaurant(ID, true);
        repository.save(restaurant);
        repository.save(restaurant);
        assertEquals(List.of(restaurant), repository.findAll());
    }

    @Test
    void shouldPreventCollectionChangesFromCorruptingStorage() {
        Restaurant restaurant = restaurant(ID, true);
        repository.save(restaurant);
        List<Restaurant> snapshot = repository.findAll();

        assertThrows(UnsupportedOperationException.class, () -> snapshot.add(restaurant(OTHER, true)));
        assertThrows(UnsupportedOperationException.class, () -> snapshot.remove(restaurant));
        assertThrows(UnsupportedOperationException.class, snapshot::clear);
        assertThrows(UnsupportedOperationException.class, () -> snapshot.set(0, restaurant(OTHER, false)));
        assertEquals(List.of(restaurant), repository.findAll());
        assertSame(restaurant, repository.findById(ID).orElseThrow());
    }

    @Test
    void shouldKeepEarlierSnapshotIndependentOfLaterReplacementAndInsertion() {
        Restaurant original = restaurant(ID, true);
        repository.save(original);
        List<Restaurant> snapshot = repository.findAll();
        Restaurant replacement = restaurant(ID, false);
        Restaurant other = restaurant(OTHER, true);

        repository.save(replacement);
        repository.save(other);

        assertEquals(List.of(original), snapshot);
        assertEquals(List.of(replacement, other), repository.findAll());
        assertSame(original, snapshot.getFirst());
    }

    @Test
    void shouldRetainSharedDomainReferencesWhenOpeningStateAndMenuChange() {
        Restaurant restaurant = restaurant(ID, true);
        repository.save(restaurant);
        List<Restaurant> snapshot = repository.findAll();
        MenuItem item = restaurant.getMenu().getItems().getFirst();

        restaurant.setOpen(false);
        item.setAvailability(false);
        item.changePrice(new BigDecimal("15.00"));

        assertFalse(repository.findById(ID).orElseThrow().isOpen());
        assertFalse(snapshot.getFirst().getMenu().getItems().getFirst().isAvailable());
        assertEquals(new BigDecimal("15.00"), repository.findById(ID).orElseThrow().getMenu().getItems().getFirst().getPrice());
        assertSame(item, snapshot.getFirst().getMenu().getItems().getFirst());
    }

    @Test
    void shouldRejectNullInputsWithoutChangingExistingRecords() {
        Restaurant restaurant = restaurant(ID, true);
        repository.save(restaurant);
        assertThrows(IllegalArgumentException.class, () -> repository.save(null));
        assertThrows(IllegalArgumentException.class, () -> repository.findById(null));
        assertEquals(List.of(restaurant), repository.findAll());
    }

    @Test
    void shouldKeepRepositoryInstancesIndependentEvenWithSameUuid() {
        RestaurantRepository second = new InMemoryRestaurantRepository();
        Restaurant firstRestaurant = restaurant(ID, true);
        Restaurant secondRestaurant = restaurant(ID, false);
        repository.save(firstRestaurant);
        assertTrue(second.findAll().isEmpty());
        assertTrue(second.findById(ID).isEmpty());

        second.save(secondRestaurant);

        assertSame(firstRestaurant, repository.findById(ID).orElseThrow());
        assertSame(secondRestaurant, second.findById(ID).orElseThrow());
        assertEquals(List.of(firstRestaurant), repository.findAll());
        assertEquals(List.of(secondRestaurant), second.findAll());
    }

    private static Restaurant restaurant(UUID id, boolean open) {
        MenuItem item = new MenuItem(new UUID(0, 204), "Meal", new BigDecimal("12.3450"), true);
        return new Restaurant(id, MANAGER, "Sample", new GeoLocation(31, 35), open,
                new BigDecimal("10.000"), 5, new Menu(id, List.of(item)));
    }
}
