package com.smartfooddelivery.domain.model;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MenuTest {
    private static final UUID RESTAURANT_ID = UUID.fromString("00000000-0000-4000-8000-000000000921");
    private static final UUID ITEM_ID = UUID.fromString("00000000-0000-4000-8000-000000000922");

    @Test
    void shouldProtectItemCollectionFromInputAndReturnedListMutation() {
        MenuItem item = new MenuItem(ITEM_ID, "Sample meal", BigDecimal.TEN, true);
        List<MenuItem> input = new ArrayList<>(List.of(item));
        Menu menu = new Menu(RESTAURANT_ID, input);

        input.clear();

        assertEquals(List.of(item), menu.getItems());
        assertThrows(UnsupportedOperationException.class, () -> menu.getItems().clear());
        assertThrows(UnsupportedOperationException.class, () -> menu.getAvailableItems().clear());
    }

    @Test
    void shouldFindItemsRegardlessOfAvailabilityAndReflectCurrentAvailability() {
        MenuItem item = new MenuItem(ITEM_ID, "Sample meal", BigDecimal.TEN, false);
        Menu menu = new Menu(RESTAURANT_ID, List.of(item));

        assertSame(item, menu.findItem(ITEM_ID).orElseThrow());
        assertTrue(menu.findItem(RESTAURANT_ID).isEmpty());
        assertTrue(menu.getAvailableItems().isEmpty());
        item.setAvailability(true);
        assertEquals(List.of(item), menu.getAvailableItems());
    }

    @Test
    void shouldPermitEmptyMenuAndReturnEmptyLookup() {
        Menu menu = new Menu(RESTAURANT_ID, List.of());

        assertTrue(menu.getItems().isEmpty());
        assertTrue(menu.getAvailableItems().isEmpty());
        assertTrue(menu.findItem(ITEM_ID).isEmpty());
    }

    @Test
    void shouldRejectMissingIdentifiersAndInvalidItemCollections() {
        assertThrows(IllegalArgumentException.class, () -> new Menu(null, List.of()));
        assertThrows(IllegalArgumentException.class, () -> new Menu(RESTAURANT_ID, null));
        assertThrows(IllegalArgumentException.class,
                () -> new Menu(RESTAURANT_ID, Arrays.asList((MenuItem) null)));
        Menu menu = new Menu(RESTAURANT_ID, List.of());
        assertThrows(IllegalArgumentException.class, () -> menu.findItem(null));
    }
}
