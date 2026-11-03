package com.smartfooddelivery.strategy.discount;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PercentageDiscountStrategyTest {
    @ParameterizedTest
    @CsvSource({"0.15, 100.00, 15.00", "0, 10.00, 0.00", "1, 10.0000, 10.00",
            "1.0000, 0.01, 0.01", "0.50, 0.01, 0.01", "0.49, 0.01, 0.00",
            "0.50, 0.03, 0.02", "0.10, 0.10, 0.01", "0.12345, 100, 12.35",
            "0.50, 2.01, 1.01", "0.50, 2.03, 1.02", "0.001, 0.01, 0.00",
            "1, 0.0000, 0.00", "0.10, 1E+30, 1E+29", "0.99999999, 0.01, 0.01"})
    void shouldCalculateRoundedDiscountWithoutExceedingEligibleSubtotal(
            String rate, String value, String expected) {
        DiscountStrategy strategy = new PercentageDiscountStrategy(new BigDecimal(rate));
        BigDecimal subtotal = new BigDecimal(value);

        BigDecimal discount = strategy.calculateDiscount(subtotal);

        assertAll(
                () -> assertEquals(0, new BigDecimal(expected).compareTo(discount)),
                () -> assertEquals(2, discount.scale()),
                () -> assertTrue(discount.signum() >= 0),
                () -> assertTrue(discount.compareTo(subtotal) <= 0),
                () -> assertEquals(new BigDecimal(value), subtotal));
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"-0.00001", "-1", "1.00000001", "2", "1E+100"})
    void shouldRejectRatesOutsideInclusiveZeroToOne(String value) {
        BigDecimal rate = value == null ? null : new BigDecimal(value);

        assertThrows(IllegalArgumentException.class, () -> new PercentageDiscountStrategy(rate));
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"-0.01", "-0.00001", "0.005", "10.0001", "1E-100"})
    void shouldRejectInvalidSubtotalEvenWhenRateIsZero(String value) {
        DiscountStrategy strategy = new PercentageDiscountStrategy(BigDecimal.ZERO);
        BigDecimal subtotal = value == null ? null : new BigDecimal(value);

        assertThrows(IllegalArgumentException.class, () -> strategy.calculateDiscount(subtotal));
    }
}
