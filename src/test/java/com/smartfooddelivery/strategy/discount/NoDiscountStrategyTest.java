package com.smartfooddelivery.strategy.discount;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class NoDiscountStrategyTest {
    @ParameterizedTest
    @ValueSource(strings = {"0", "0.0000", "-0.00", "0.005", "0.01", "10.0000", "1E+100"})
    void shouldReturnTwoDecimalZeroForAnyNonnegativeSubtotal(String value) {
        DiscountStrategy strategy = new NoDiscountStrategy();
        BigDecimal subtotal = new BigDecimal(value);

        BigDecimal discount = strategy.calculateDiscount(subtotal);

        assertAll(
                () -> assertEquals(0, BigDecimal.ZERO.compareTo(discount)),
                () -> assertEquals(2, discount.scale()),
                () -> assertEquals(new BigDecimal(value), subtotal));
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"-0.00001", "-1", "-1E+100"})
    void shouldRejectNullAndNegativeSubtotal(String value) {
        DiscountStrategy strategy = new NoDiscountStrategy();
        BigDecimal subtotal = value == null ? null : new BigDecimal(value);

        assertThrows(IllegalArgumentException.class, () -> strategy.calculateDiscount(subtotal));
    }
}
