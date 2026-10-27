package com.smartfooddelivery.repository.memory;

import com.smartfooddelivery.domain.model.GeoLocation;
import com.smartfooddelivery.domain.model.Menu;
import com.smartfooddelivery.domain.model.Restaurant;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class InMemoryRestaurantRepositoryTest {
    private static final UUID ID = new UUID(0, 11);

    private Restaurant restaurant(UUID id, boolean open) {
        return new Restaurant(id, new UUID(0, 20), "Restaurant", new GeoLocation(0, 0),
                open, BigDecimal.ZERO, 5, new Menu(id, List.of()));
    }

    @Test
    void shouldStartEmptyAndReturnEmptyOptionalForUnknownId() {
        InMemoryRestaurantRepository repository = new InMemoryRestaurantRepository();
        assertTrue(repository.findAll().isEmpty());
        assertTrue(repository.findById(ID).isEmpty());
    }

    @Test
    void shouldSaveAndRetrieveByUuidValue() {
        InMemoryRestaurantRepository repository = new InMemoryRestaurantRepository();
        Restaurant restaurant = restaurant(ID, true);
        repository.save(restaurant);
        assertSame(restaurant, repository.findById(new UUID(0, 11)).orElseThrow());
        assertEquals(List.of(restaurant), repository.findAll());
        assertTrue(repository.findById(new UUID(0, 99)).isEmpty());
    }

    @Test
    void shouldRetainBothOpenAndClosedRestaurants() {
        InMemoryRestaurantRepository repository = new InMemoryRestaurantRepository();
        Restaurant open = restaurant(ID, true);
        Restaurant closed = restaurant(new UUID(0, 12), false);
        repository.save(open);
        repository.save(closed);
        assertEquals(2, repository.findAll().size());
        assertTrue(repository.findAll().containsAll(List.of(open, closed)));
        assertSame(closed, repository.findById(closed.getId()).orElseThrow());
    }

    @Test
    void shouldReplaceExistingIdRatherThanDuplicateIt() {
        InMemoryRestaurantRepository repository = new InMemoryRestaurantRepository();
        Restaurant original = restaurant(ID, true);
        Restaurant replacement = restaurant(ID, false);
        repository.save(original);
        repository.save(replacement);
        repository.save(replacement);
        assertEquals(1, repository.findAll().size());
        assertSame(replacement, repository.findById(ID).orElseThrow());
        assertFalse(repository.findById(ID).orElseThrow().isOpen());
    }

    @Test
    void shouldReturnImmutableStructuralSnapshot() {
        InMemoryRestaurantRepository repository = new InMemoryRestaurantRepository();
        Restaurant first = restaurant(ID, true);
        repository.save(first);
        List<Restaurant> snapshot = repository.findAll();
        assertThrows(UnsupportedOperationException.class, snapshot::clear);
        assertThrows(UnsupportedOperationException.class,
                () -> snapshot.add(restaurant(new UUID(0, 12), true)));
        repository.save(restaurant(new UUID(0, 12), true));
        assertEquals(List.of(first), snapshot);
        assertEquals(2, repository.findAll().size());
    }

    @Test
    void shouldKeepRepositoryInstancesIndependent() {
        InMemoryRestaurantRepository first = new InMemoryRestaurantRepository();
        InMemoryRestaurantRepository second = new InMemoryRestaurantRepository();
        first.save(restaurant(ID, true));
        assertTrue(second.findAll().isEmpty());
        assertTrue(second.findById(ID).isEmpty());
    }

    @Test
    void shouldExposeControlledEntityUpdates() {
        InMemoryRestaurantRepository repository = new InMemoryRestaurantRepository();
        Restaurant restaurant = restaurant(ID, true);
        repository.save(restaurant);
        restaurant.setOpen(false);
        assertFalse(repository.findById(ID).orElseThrow().isOpen());
    }

    @Test
    void shouldRejectNullId() {
        InMemoryRestaurantRepository repository = new InMemoryRestaurantRepository();
        assertThrows(IllegalArgumentException.class, () -> repository.findById(null));
    }

    @Test
    void shouldRejectNullSaveWithoutChangingStoredData() {
        InMemoryRestaurantRepository repository = new InMemoryRestaurantRepository();
        Restaurant restaurant = restaurant(ID, true);
        repository.save(restaurant);
        assertThrows(IllegalArgumentException.class, () -> repository.save(null));
        assertEquals(List.of(restaurant), repository.findAll());
    }
}
