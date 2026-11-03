package com.smartfooddelivery.domain.model;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.math.BigDecimal;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class PriceBreakdownTest {

    @ParameterizedTest
    @CsvSource({
            "100.00, 5.50, 2.25, 10.00, 97.75",
            "100, 0, 0, 0, 100",
            "100, 5, 0, 0, 105",
            "100, 0, 3, 0, 103",
            "100, 0, 0, 15, 85",
            "0, 0, 0, 0, 0",
            "0, 2, 0, 0, 2",
            "10, 2, 3, 15, 0",
            "0.1, 0.2, 0.03, 0.01, 0.32",
            "1.2345, 0.004, 0.006, 0.0001, 1.2444",
            "1E+30, 0.02, 0.01, 1E+30, 0.03"
    })
    void shouldRetainComponentsAndCalculateExactTotal(
            String subtotal, String deliveryFee, String surcharge, String discount, String expectedTotal) {
        BigDecimal food = new BigDecimal(subtotal);
        BigDecimal delivery = new BigDecimal(deliveryFee);
        BigDecimal extra = new BigDecimal(surcharge);
        BigDecimal reduction = new BigDecimal(discount);

        PriceBreakdown breakdown = new PriceBreakdown(food, delivery, extra, reduction);

        assertAll(
                () -> assertMoney(subtotal, breakdown.getSubtotal()),
                () -> assertMoney(deliveryFee, breakdown.getDeliveryFee()),
                () -> assertMoney(surcharge, breakdown.getSurcharge()),
                () -> assertMoney(discount, breakdown.getDiscount()),
                () -> assertMoney(expectedTotal, breakdown.getTotal()));
    }

    @ParameterizedTest
    @MethodSource("invalidComponents")
    void shouldRejectEachNullOrNegativeComponent(
            BigDecimal subtotal, BigDecimal deliveryFee, BigDecimal surcharge, BigDecimal discount) {
        assertThrows(IllegalArgumentException.class,
                () -> new PriceBreakdown(subtotal, deliveryFee, surcharge, discount));
    }

    @ParameterizedTest
    @ValueSource(strings = {"15.000000000000000001", "15.01", "1E+100"})
    void shouldRejectDiscountThatWouldMakeTotalNegative(String discount) {
        BigDecimal excessiveDiscount = new BigDecimal(discount);

        assertThrows(IllegalArgumentException.class,
                () -> new PriceBreakdown(BigDecimal.TEN, new BigDecimal("2"),
                        new BigDecimal("3"), excessiveDiscount));
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "0.00", "0E+20", "-0.000", "0.000000000000000001", "1E+100"})
    void shouldAcceptNonnegativeBoundaryAmountsWithoutRounding(String value) {
        BigDecimal amount = new BigDecimal(value);

        PriceBreakdown breakdown = new PriceBreakdown(amount, amount, amount, amount);

        assertAll(
                () -> assertEquals(0, amount.compareTo(breakdown.getSubtotal())),
                () -> assertEquals(0, amount.compareTo(breakdown.getDeliveryFee())),
                () -> assertEquals(0, amount.compareTo(breakdown.getSurcharge())),
                () -> assertEquals(0, amount.compareTo(breakdown.getDiscount())),
                () -> assertEquals(0, amount.add(amount).compareTo(breakdown.getTotal())),
                () -> assertEquals(amount.scale(), breakdown.getSubtotal().scale()),
                () -> assertEquals(amount.scale(), breakdown.getDeliveryFee().scale()),
                () -> assertEquals(amount.scale(), breakdown.getSurcharge().scale()),
                () -> assertEquals(amount.scale(), breakdown.getDiscount().scale()));
    }

    @Test
    void shouldRemainUnchangedAfterOperationsOnSuppliedAndReturnedAmounts() {
        BigDecimal subtotal = new BigDecimal("20.00");
        PriceBreakdown breakdown = new PriceBreakdown(subtotal, new BigDecimal("2.50"),
                new BigDecimal("1.00"), new BigDecimal("0.50"));

        BigDecimal changedInput = subtotal.add(BigDecimal.TEN);
        BigDecimal changedSubtotal = breakdown.getSubtotal().add(BigDecimal.ONE);
        BigDecimal changedFee = breakdown.getDeliveryFee().add(BigDecimal.ONE);
        BigDecimal changedSurcharge = breakdown.getSurcharge().add(BigDecimal.ONE);
        BigDecimal changedDiscount = breakdown.getDiscount().add(BigDecimal.ONE);
        BigDecimal changedTotal = breakdown.getTotal().add(BigDecimal.ONE);

        assertAll(
                () -> assertMoney("30", changedInput),
                () -> assertMoney("21", changedSubtotal),
                () -> assertMoney("3.50", changedFee),
                () -> assertMoney("2", changedSurcharge),
                () -> assertMoney("1.50", changedDiscount),
                () -> assertMoney("24", changedTotal),
                () -> assertMoney("20", breakdown.getSubtotal()),
                () -> assertMoney("2.50", breakdown.getDeliveryFee()),
                () -> assertMoney("1", breakdown.getSurcharge()),
                () -> assertMoney("0.50", breakdown.getDiscount()),
                () -> assertMoney("23", breakdown.getTotal()));
    }

    static Stream<Arguments> invalidComponents() {
        return IntStream.range(0, 4).boxed().flatMap(index ->
                Stream.of(null, new BigDecimal("-0.000000000000000001"),
                        new BigDecimal("-1"), new BigDecimal("-1E+100"))
                        .map(invalid -> {
                            BigDecimal[] amounts = {BigDecimal.TEN, BigDecimal.ONE,
                                    BigDecimal.ONE, BigDecimal.ONE};
                            amounts[index] = invalid;
                            return Arguments.of((Object[]) amounts);
                        }));
    }

    private static void assertMoney(String expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual),
                () -> "Expected " + expected + " but was " + actual);
    }
}
