package com.smartfooddelivery.domain.model;

import java.math.BigDecimal;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MenuItemTest {
    private static final UUID ITEM_ID = UUID.fromString("00000000-0000-0000-0000-000000000009");

    private MenuItem item() {
        return new MenuItem(ITEM_ID, "Falafel Wrap", new BigDecimal("12.50"), true);
    }

    @Test
    void shouldExposeSuppliedInformation() {
        MenuItem item = item();
        assertEquals(ITEM_ID, item.getId());
        assertEquals("Falafel Wrap", item.getName());
        assertEquals(0, new BigDecimal("12.50").compareTo(item.getPrice()));
        assertTrue(item.isAvailable());
    }

    @Test
    void shouldPreserveNonblankNameAsSupplied() {
        MenuItem item = new MenuItem(ITEM_ID, " Wrap ", BigDecimal.ONE, false);
        assertEquals(" Wrap ", item.getName());
        assertFalse(item.isAvailable());
    }

    @Test
    void shouldRejectNullId() {
        assertThrows(IllegalArgumentException.class,
                () -> new MenuItem(null, "Wrap", BigDecimal.ONE, true));
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "\t\r\n", "\u2003"})
    void shouldRejectNullOrBlankName(String name) {
        assertThrows(IllegalArgumentException.class,
                () -> new MenuItem(ITEM_ID, name, BigDecimal.ONE, true));
    }

    @Test
    void shouldRejectNullPriceAtConstructionAndUpdate() {
        assertThrows(IllegalArgumentException.class,
                () -> new MenuItem(ITEM_ID, "Wrap", null, true));
        MenuItem item = item();
        assertThrows(IllegalArgumentException.class, () -> item.changePrice(null));
        assertEquals(0, new BigDecimal("12.50").compareTo(item.getPrice()));
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "0.00", "-0.001", "-12.50"})
    void shouldRejectNonpositivePriceAndKeepPreviousState(String price) {
        BigDecimal invalid = new BigDecimal(price);
        assertThrows(IllegalArgumentException.class,
                () -> new MenuItem(ITEM_ID, "Wrap", invalid, true));
        MenuItem item = item();
        assertThrows(IllegalArgumentException.class, () -> item.changePrice(invalid));
        assertEquals(0, new BigDecimal("12.50").compareTo(item.getPrice()));
        assertTrue(item.isAvailable());
    }

    @Test
    void shouldChangePriceWithoutChangingIdentityOrAvailability() {
        MenuItem item = item();
        item.changePrice(new BigDecimal("1.125"));
        assertEquals(0, new BigDecimal("1.125").compareTo(item.getPrice()));
        assertEquals(3, item.getPrice().scale());
        assertEquals(ITEM_ID, item.getId());
        assertEquals("Falafel Wrap", item.getName());
        assertTrue(item.isAvailable());
    }

    @Test
    void shouldAllowSmallPositivePricesWithoutRounding() {
        MenuItem item = new MenuItem(ITEM_ID, "Wrap", new BigDecimal("0.0001"), true);
        assertEquals(0, new BigDecimal("0.0001").compareTo(item.getPrice()));
    }

    @Test
    void shouldToggleAvailabilityWithoutChangingPrice() {
        MenuItem item = item();
        item.setAvailability(false);
        assertFalse(item.isAvailable());
        item.setAvailability(true);
        assertTrue(item.isAvailable());
        assertEquals(0, new BigDecimal("12.50").compareTo(item.getPrice()));
    }

    @Test
    void shouldKeepExistingOrderPriceSnapshotAfterMenuPriceChange() {
        MenuItem item = item();
        OrderItem ordered = new OrderItem(item.getId(), item.getName(), item.getPrice(), 2);
        item.changePrice(new BigDecimal("20.00"));
        item.setAvailability(false);
        assertEquals(0, new BigDecimal("25.00").compareTo(ordered.getLineTotal()));
        assertEquals(0, new BigDecimal("12.50").compareTo(ordered.getUnitPriceSnapshot()));
    }
}
