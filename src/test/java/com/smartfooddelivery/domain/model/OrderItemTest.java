package com.smartfooddelivery.domain.model;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import java.math.BigDecimal;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class OrderItemTest {

    private static final UUID MENU_ITEM_ID = UUID.randomUUID();

    @Test
    void shouldInitializeAndExposeSuppliedFields() {
        OrderItem item = new OrderItem(MENU_ITEM_ID, "Falafel Wrap", new BigDecimal("12.50"), 3);

        assertAll(
                () -> assertEquals(MENU_ITEM_ID, item.getMenuItemId()),
                () -> assertEquals(new BigDecimal("12.50"), item.getUnitPriceSnapshot()),
                () -> assertEquals(3, item.getQuantity()));
    }

    @Test
    void shouldComputeLineTotalAsUnitPriceTimesQuantity() {
        OrderItem item = new OrderItem(MENU_ITEM_ID, "Falafel Wrap", new BigDecimal("12.50"), 3);

        assertEquals(new BigDecimal("37.50"), item.getLineTotal());
    }

    @Test
    void shouldComputeLineTotalForSingleUnit() {
        OrderItem item = new OrderItem(MENU_ITEM_ID, "Falafel Wrap", new BigDecimal("9.99"), 1);

        assertEquals(new BigDecimal("9.99"), item.getLineTotal());
    }

    @Test
    void shouldRejectNullMenuItemId() {
        assertThrows(IllegalArgumentException.class,
                () -> new OrderItem(null, "Falafel Wrap", new BigDecimal("12.50"), 1));
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "\t\r\n"})
    void shouldRejectNullOrBlankItemNameSnapshot(String itemName) {
        assertThrows(IllegalArgumentException.class,
                () -> new OrderItem(MENU_ITEM_ID, itemName, new BigDecimal("12.50"), 1));
    }

    @Test
    void shouldRejectNullUnitPriceSnapshot() {
        assertThrows(IllegalArgumentException.class,
                () -> new OrderItem(MENU_ITEM_ID, "Falafel Wrap", null, 1));
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "-0.01", "-12.50"})
    void shouldRejectZeroOrNegativeUnitPriceSnapshot(String price) {
        assertThrows(IllegalArgumentException.class,
                () -> new OrderItem(MENU_ITEM_ID, "Falafel Wrap", new BigDecimal(price), 1));
    }

    @ParameterizedTest
    @ValueSource(ints = {0, -1, -5})
    void shouldRejectZeroOrNegativeQuantity(int quantity) {
        assertThrows(IllegalArgumentException.class,
                () -> new OrderItem(MENU_ITEM_ID, "Falafel Wrap", new BigDecimal("12.50"), quantity));
    }
}
