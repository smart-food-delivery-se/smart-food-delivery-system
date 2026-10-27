package com.smartfooddelivery.service;

import com.smartfooddelivery.domain.model.GeoLocation;
import com.smartfooddelivery.domain.model.Menu;
import com.smartfooddelivery.domain.model.MenuItem;
import com.smartfooddelivery.domain.model.Restaurant;
import com.smartfooddelivery.repository.RestaurantRepository;
import com.smartfooddelivery.repository.memory.InMemoryRestaurantRepository;
import java.math.BigDecimal;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CatalogServiceTest {
    private static final UUID ID = new UUID(0, 11);

    private MenuItem item(long id, String price, boolean available) {
        return new MenuItem(new UUID(0, id), "Wrap", new BigDecimal(price), available);
    }

    private Restaurant restaurant(UUID id, boolean open, MenuItem... items) {
        return new Restaurant(id, new UUID(0, 20), "Restaurant", new GeoLocation(0, 0),
                open, BigDecimal.ZERO, 5, new Menu(id, List.of(items)));
    }

    @Test
    void shouldRejectMissingRepository() {
        assertThrows(IllegalArgumentException.class, () -> new CatalogService(null));
    }

    @Test
    void shouldReturnEmptyCatalogWhenNothingIsStored() {
        CatalogService catalog = new CatalogService(new InMemoryRestaurantRepository());
        assertTrue(catalog.getOpenRestaurants().isEmpty());
    }

    @Test
    void shouldFilterClosedRestaurantsWithoutDeletingThem() {
        InMemoryRestaurantRepository repository = new InMemoryRestaurantRepository();
        Restaurant open = restaurant(ID, true);
        Restaurant closed = restaurant(new UUID(0, 12), false);
        repository.save(closed);
        repository.save(open);
        CatalogService catalog = new CatalogService(repository);
        assertEquals(List.of(open), catalog.getOpenRestaurants());
        assertEquals(2, repository.findAll().size());
        assertSame(closed, repository.findById(closed.getId()).orElseThrow());
    }

    @Test
    void shouldReflectOpeningStatusChangesOnEachRead() {
        InMemoryRestaurantRepository repository = new InMemoryRestaurantRepository();
        Restaurant restaurant = restaurant(ID, false);
        repository.save(restaurant);
        CatalogService catalog = new CatalogService(repository);
        assertTrue(catalog.getOpenRestaurants().isEmpty());
        restaurant.setOpen(true);
        assertEquals(List.of(restaurant), catalog.getOpenRestaurants());
        restaurant.setOpen(false);
        assertTrue(catalog.getOpenRestaurants().isEmpty());
    }

    @Test
    void shouldReturnOnlyAvailableMenuItemsWithExactCurrentPrices() {
        InMemoryRestaurantRepository repository = new InMemoryRestaurantRepository();
        MenuItem first = item(1, "3.125", true);
        MenuItem hidden = item(2, "9.99", false);
        MenuItem last = item(3, "0.01", true);
        repository.save(restaurant(ID, true, first, hidden, last));
        List<MenuItem> result = new CatalogService(repository).getAvailableMenuItems(ID);
        assertEquals(List.of(first, last), result);
        assertFalse(result.contains(hidden));
        assertEquals(0, new BigDecimal("3.125").compareTo(result.get(0).getPrice()));
        assertEquals(0, new BigDecimal("0.01").compareTo(result.get(1).getPrice()));
    }

    @Test
    void shouldReflectPriceAndAvailabilityUpdates() {
        InMemoryRestaurantRepository repository = new InMemoryRestaurantRepository();
        MenuItem item = item(1, "3.50", true);
        repository.save(restaurant(ID, true, item));
        CatalogService catalog = new CatalogService(repository);
        item.changePrice(new BigDecimal("4.125"));
        assertEquals(0, new BigDecimal("4.125").compareTo(catalog.getAvailableMenuItems(ID).get(0).getPrice()));
        item.setAvailability(false);
        assertTrue(catalog.getAvailableMenuItems(ID).isEmpty());
        item.setAvailability(true);
        assertEquals(List.of(item), catalog.getAvailableMenuItems(ID));
    }

    @Test
    void shouldReturnEmptyMenuForClosedRestaurant() {
        InMemoryRestaurantRepository repository = new InMemoryRestaurantRepository();
        MenuItem item = item(1, "3.50", true);
        Restaurant restaurant = restaurant(ID, false, item);
        repository.save(restaurant);
        CatalogService catalog = new CatalogService(repository);
        assertTrue(catalog.getAvailableMenuItems(ID).isEmpty());
        restaurant.setOpen(true);
        assertEquals(List.of(item), catalog.getAvailableMenuItems(ID));
    }

    @Test
    void shouldReturnEmptyForEmptyOrFullyUnavailableMenu() {
        InMemoryRestaurantRepository repository = new InMemoryRestaurantRepository();
        repository.save(restaurant(ID, true));
        CatalogService catalog = new CatalogService(repository);
        assertTrue(catalog.getAvailableMenuItems(ID).isEmpty());
        repository.save(restaurant(ID, true, item(1, "3.50", false)));
        assertTrue(catalog.getAvailableMenuItems(ID).isEmpty());
    }

    @Test
    void shouldKeepMenusOfDifferentRestaurantsSeparate() {
        InMemoryRestaurantRepository repository = new InMemoryRestaurantRepository();
        MenuItem first = item(1, "3.50", true);
        MenuItem second = item(2, "8.50", true);
        UUID secondId = new UUID(0, 12);
        repository.save(restaurant(ID, true, first));
        repository.save(restaurant(secondId, true, second));
        CatalogService catalog = new CatalogService(repository);
        assertEquals(List.of(first), catalog.getAvailableMenuItems(ID));
        assertEquals(List.of(second), catalog.getAvailableMenuItems(secondId));
    }

    @Test
    void shouldRejectUnknownRestaurantWithoutAffectingRepository() {
        InMemoryRestaurantRepository repository = new InMemoryRestaurantRepository();
        Restaurant restaurant = restaurant(ID, true);
        repository.save(restaurant);
        assertThrows(NoSuchElementException.class,
                () -> new CatalogService(repository).getAvailableMenuItems(new UUID(0, 99)));
        assertEquals(List.of(restaurant), repository.findAll());
    }

    @Test
    void shouldRejectNullRestaurantId() {
        CatalogService catalog = new CatalogService(new InMemoryRestaurantRepository());
        assertThrows(IllegalArgumentException.class, () -> catalog.getAvailableMenuItems(null));
    }

    @Test
    void shouldReturnReadOnlyListsWithoutAllowingRepositoryChanges() {
        InMemoryRestaurantRepository repository = new InMemoryRestaurantRepository();
        MenuItem item = item(1, "3.50", true);
        Restaurant restaurant = restaurant(ID, true, item);
        repository.save(restaurant);
        CatalogService catalog = new CatalogService(repository);
        assertThrows(UnsupportedOperationException.class, () -> catalog.getOpenRestaurants().clear());
        assertThrows(UnsupportedOperationException.class, () -> catalog.getAvailableMenuItems(ID).clear());
        assertEquals(List.of(restaurant), catalog.getOpenRestaurants());
        assertEquals(List.of(item), catalog.getAvailableMenuItems(ID));
    }

    @Test
    void shouldWorkThroughRepositoryInterfaceWithoutDependingOnMemoryAdapter() {
        MenuItem item = item(1, "2.75", true);
        Restaurant restaurant = restaurant(ID, true, item);
        RestaurantRepository repository = new RestaurantRepository() {
            @Override
            public Optional<Restaurant> findById(UUID id) {
                return ID.equals(id) ? Optional.of(restaurant) : Optional.empty();
            }

            @Override
            public List<Restaurant> findAll() {
                return List.of(restaurant);
            }

            @Override
            public void save(Restaurant value) {
                throw new AssertionError("Browsing must not save or modify repository contents.");
            }
        };
        CatalogService catalog = new CatalogService(repository);
        assertEquals(List.of(restaurant), catalog.getOpenRestaurants());
        assertEquals(List.of(item), catalog.getAvailableMenuItems(ID));
    }
}
