package com.smartfooddelivery.service;

import com.smartfooddelivery.domain.model.GeoLocation;
import com.smartfooddelivery.domain.model.Menu;
import com.smartfooddelivery.domain.model.MenuItem;
import com.smartfooddelivery.domain.model.Restaurant;
import com.smartfooddelivery.repository.RestaurantRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.UUID;

import static com.smartfooddelivery.support.PricingPaymentDriverFixtures.mockPort;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

class CatalogServiceTest {
    private static final UUID ID = new UUID(0, 1101);
    private RestaurantRepository restaurants;
    private CatalogService catalog;

    @BeforeEach
    void setUp() {
        restaurants = mockPort(RestaurantRepository.class);
        catalog = new CatalogService(restaurants);
    }

    @Test
    void shouldListOnlyOpenRestaurantsInRepositoryOrderWithoutChangingTheirState() {
        Restaurant first = restaurant(ID, true, List.of());
        Restaurant closed = restaurant(new UUID(0, 1102), false, List.of());
        Restaurant last = restaurant(new UUID(0, 1103), true, List.of());
        when(restaurants.findAll()).thenReturn(List.of(first, closed, last));

        List<Restaurant> result = catalog.getOpenRestaurants();

        assertEquals(List.of(first, last), result);
        assertThrows(UnsupportedOperationException.class, () -> result.add(closed));
        assertTrue(first.isOpen());
        assertFalse(closed.isOpen());
        assertTrue(last.isOpen());
        verify(restaurants).findAll();
        verifyNoMoreInteractions(restaurants);
    }

    @Test
    void shouldReturnEmptyCatalogForEmptyRepository() {
        when(restaurants.findAll()).thenReturn(List.of());
        assertTrue(catalog.getOpenRestaurants().isEmpty());
        verify(restaurants).findAll();
        verifyNoMoreInteractions(restaurants);
    }

    @Test
    void shouldReturnOnlyAvailableItemsWithExactPricesAndNoMutations() {
        BigDecimal exactPrice = new BigDecimal("12.3450");
        MenuItem available = new MenuItem(new UUID(0, 1), "Meal", exactPrice, true);
        MenuItem unavailable = new MenuItem(new UUID(0, 2), "Sold out", BigDecimal.ONE, false);
        Restaurant restaurant = restaurant(ID, true, List.of(available, unavailable));
        when(restaurants.findById(ID)).thenReturn(Optional.of(restaurant));

        List<MenuItem> result = catalog.getAvailableMenuItems(ID);

        assertEquals(List.of(available), result);
        assertSame(available, result.getFirst());
        assertEquals(exactPrice, available.getPrice());
        assertTrue(available.isAvailable());
        assertFalse(unavailable.isAvailable());
        assertEquals(List.of(available, unavailable), restaurant.getMenu().getItems());
        assertThrows(UnsupportedOperationException.class, result::clear);
        verify(restaurants).findById(ID);
        verifyNoMoreInteractions(restaurants);
    }

    @Test
    void shouldHideMenuOfClosedRestaurant() {
        MenuItem item = new MenuItem(new UUID(0, 1), "Meal", BigDecimal.ONE, true);
        when(restaurants.findById(ID)).thenReturn(Optional.of(restaurant(ID, false, List.of(item))));
        assertTrue(catalog.getAvailableMenuItems(ID).isEmpty());
        assertTrue(item.isAvailable());
        verify(restaurants).findById(ID);
        verifyNoMoreInteractions(restaurants);
    }

    @Test
    void shouldHandleAnOpenRestaurantWithEmptyMenu() {
        when(restaurants.findById(ID)).thenReturn(Optional.of(restaurant(ID, true, List.of())));
        assertTrue(catalog.getAvailableMenuItems(ID).isEmpty());
    }

    @Test
    void shouldRejectMissingRestaurant() {
        when(restaurants.findById(ID)).thenReturn(Optional.empty());
        assertThrows(NoSuchElementException.class, () -> catalog.getAvailableMenuItems(ID));
        verify(restaurants).findById(ID);
        verifyNoMoreInteractions(restaurants);
    }

    @Test
    void shouldRejectNullDependenciesAndIdsBeforeLookup() {
        assertThrows(IllegalArgumentException.class, () -> new CatalogService(null));
        assertThrows(IllegalArgumentException.class, () -> catalog.getAvailableMenuItems(null));
        verifyNoInteractions(restaurants);
    }

    private static Restaurant restaurant(UUID id, boolean open, List<MenuItem> items) {
        return new Restaurant(id, new UUID(0, 10), "Sample", new GeoLocation(0, 0), open,
                BigDecimal.ZERO, 5, new Menu(id, items));
    }
}
