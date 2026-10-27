package com.smartfooddelivery.domain.model;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MenuTest {
    private static final UUID RESTAURANT_ID = new UUID(0, 10);
    private static final UUID FIRST_ID = new UUID(0, 11);
    private static final UUID SECOND_ID = new UUID(0, 12);

    private MenuItem item(UUID id, boolean available) {
        return new MenuItem(id, "Wrap", new BigDecimal("3.50"), available);
    }

    @Test
    void shouldAcceptEmptyMenu() {
        Menu menu = new Menu(RESTAURANT_ID, List.of());
        assertTrue(menu.getItems().isEmpty());
        assertTrue(menu.getAvailableItems().isEmpty());
        assertTrue(menu.findItem(FIRST_ID).isEmpty());
    }

    @Test
    void shouldReturnOnlyAvailableItemsInOriginalOrder() {
        MenuItem first = item(FIRST_ID, true);
        MenuItem second = item(SECOND_ID, false);
        MenuItem third = item(new UUID(0, 13), true);
        Menu menu = new Menu(RESTAURANT_ID, List.of(first, second, third));
        assertEquals(List.of(first, third), menu.getAvailableItems());
        assertEquals(List.of(first, second, third), menu.getItems());
    }

    @Test
    void shouldReflectUpdatedAvailabilityAndPrice() {
        MenuItem first = item(FIRST_ID, true);
        Menu menu = new Menu(RESTAURANT_ID, List.of(first));
        List<MenuItem> before = menu.getAvailableItems();
        first.setAvailability(false);
        assertTrue(menu.getAvailableItems().isEmpty());
        assertEquals(1, before.size());
        first.setAvailability(true);
        first.changePrice(new BigDecimal("4.25"));
        assertEquals(List.of(first), menu.getAvailableItems());
        assertEquals(0, new BigDecimal("4.25").compareTo(menu.findItem(FIRST_ID).orElseThrow().getPrice()));
    }

    @Test
    void shouldFindAvailableAndUnavailableItemsById() {
        MenuItem first = item(FIRST_ID, true);
        MenuItem second = item(SECOND_ID, false);
        Menu menu = new Menu(RESTAURANT_ID, List.of(first, second));
        assertSame(first, menu.findItem(new UUID(0, 11)).orElseThrow());
        assertSame(second, menu.findItem(SECOND_ID).orElseThrow());
        assertFalse(menu.findItem(new UUID(0, 99)).isPresent());
    }

    @Test
    void shouldDefensivelyCopySourceList() {
        MenuItem first = item(FIRST_ID, true);
        List<MenuItem> source = new ArrayList<>(List.of(first));
        Menu menu = new Menu(RESTAURANT_ID, source);
        source.clear();
        source.add(item(SECOND_ID, true));
        assertEquals(List.of(first), menu.getItems());
    }

    @Test
    void shouldPreventStructuralChangesThroughReturnedLists() {
        MenuItem first = item(FIRST_ID, true);
        Menu menu = new Menu(RESTAURANT_ID, List.of(first));
        assertThrows(UnsupportedOperationException.class, () -> menu.getItems().clear());
        assertThrows(UnsupportedOperationException.class,
                () -> menu.getItems().add(item(SECOND_ID, true)));
        assertThrows(UnsupportedOperationException.class, () -> menu.getAvailableItems().clear());
        assertEquals(List.of(first), menu.getItems());
    }

    @Test
    void shouldRejectNullRestaurantId() {
        assertThrows(IllegalArgumentException.class, () -> new Menu(null, List.of()));
    }

    @Test
    void shouldRejectNullListAndNullElements() {
        assertThrows(IllegalArgumentException.class, () -> new Menu(RESTAURANT_ID, null));
        assertThrows(IllegalArgumentException.class,
                () -> new Menu(RESTAURANT_ID, Arrays.asList(item(FIRST_ID, true), null)));
    }

    @Test
    void shouldRejectDuplicateIdsEvenAcrossDifferentObjects() {
        assertThrows(IllegalArgumentException.class,
                () -> new Menu(RESTAURANT_ID, List.of(item(FIRST_ID, true), item(FIRST_ID, false))));
    }

    @Test
    void shouldRejectNullLookupId() {
        Menu menu = new Menu(RESTAURANT_ID, List.of());
        assertThrows(IllegalArgumentException.class, () -> menu.findItem(null));
    }
}
