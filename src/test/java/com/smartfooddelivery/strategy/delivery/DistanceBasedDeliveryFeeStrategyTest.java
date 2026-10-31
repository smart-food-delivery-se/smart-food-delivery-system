package com.smartfooddelivery.strategy.delivery;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;

import java.math.BigDecimal;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class DistanceBasedDeliveryFeeStrategyTest {

    @ParameterizedTest
    @CsvSource({
            "2.50, 1.20, 5, 8.50",
            "2.50, 1.20, 0, 2.50",
            "2.50, 1.20, -0.0, 2.50",
            "2.50, 1.20, 0.25, 2.80",
            "2.50, 1.20, 1000000, 1200002.50",
            "0, 1.20, 5, 6.00",
            "2.50, 0, 5, 2.50",
            "0, 0, 5, 0.00",
            "0.00, 0E+20, 0, 0.00",
            "10, 2.75, 5, 23.75",
            "0, 0.10, 3, 0.30",
            "0, 1, 4.9E-324, 0.00",
            "0, 1, 1.7976931348623157E308, 1.7976931348623157E308",
            "1E+100, 1, 0, 1E+100"
    })
    void shouldCalculateConfiguredFeeThroughStrategyContract(
            String baseFee, String feePerKm, double distanceKm, String expected) {
        DeliveryFeeStrategy strategy = new DistanceBasedDeliveryFeeStrategy(
                new BigDecimal(baseFee), new BigDecimal(feePerKm));

        BigDecimal fee = strategy.calculateFee(distanceKm);

        assertFinalFee(expected, fee);
    }

    @ParameterizedTest
    @CsvSource({
            "0, 1, 1.0049, 1.00",
            "0, 1, 1.005, 1.01",
            "0, 1, 1.0051, 1.01",
            "0, 1, 1.015, 1.02",
            "0, 1, 0.0049, 0.00",
            "0, 1, 0.005, 0.01",
            "0, 1, 9.995, 10.00",
            "2.505, 1, 0, 2.51",
            "2.504, 1, 0, 2.50",
            "0.004, 0.004, 1, 0.01",
            "0.004, 0.004, 3, 0.02",
            "0, 0.0049, 100, 0.49",
            "0, 1, 0.00499, 0.00"
    })
    void shouldRoundOnlyFinalSumToTwoDecimalsUsingHalfUp(
            String baseFee, String feePerKm, double distanceKm, String expected) {
        DeliveryFeeStrategy strategy = new DistanceBasedDeliveryFeeStrategy(
                new BigDecimal(baseFee), new BigDecimal(feePerKm));

        BigDecimal fee = strategy.calculateFee(distanceKm);

        assertFinalFee(expected, fee);
    }

    @ParameterizedTest
    @MethodSource("invalidRates")
    void shouldRejectNullOrNegativeConfiguredRates(BigDecimal baseFee, BigDecimal feePerKm) {
        assertThrows(IllegalArgumentException.class,
                () -> new DistanceBasedDeliveryFeeStrategy(baseFee, feePerKm));
    }

    @ParameterizedTest
    @MethodSource("invalidDistances")
    void shouldRejectInvalidDistanceEvenWhenBothRatesAreZero(double distanceKm) {
        DeliveryFeeStrategy strategy = new DistanceBasedDeliveryFeeStrategy(BigDecimal.ZERO, BigDecimal.ZERO);

        assertThrows(IllegalArgumentException.class, () -> strategy.calculateFee(distanceKm));
    }

    @Test
    void shouldKeepRatesAndCalculationsIndependentAcrossCallsAndInstances() {
        BigDecimal baseFee = new BigDecimal("2.004");
        BigDecimal feePerKm = new BigDecimal("0.004");
        DeliveryFeeStrategy first = new DistanceBasedDeliveryFeeStrategy(baseFee, feePerKm);
        DeliveryFeeStrategy second = new DistanceBasedDeliveryFeeStrategy(BigDecimal.TEN, BigDecimal.ONE);

        BigDecimal initial = first.calculateFee(3);
        BigDecimal differentDistance = first.calculateFee(1);
        BigDecimal differentRates = second.calculateFee(3);
        BigDecimal repeated = first.calculateFee(3);

        assertAll(
                () -> assertFinalFee("2.02", initial),
                () -> assertFinalFee("2.01", differentDistance),
                () -> assertFinalFee("13.00", differentRates),
                () -> assertFinalFee("2.02", repeated),
                () -> assertEquals(new BigDecimal("2.004"), baseFee),
                () -> assertEquals(new BigDecimal("0.004"), feePerKm));
    }

    static Stream<Arguments> invalidRates() {
        return Stream.of(null, new BigDecimal("-0.000000000000000001"),
                        new BigDecimal("-1"), new BigDecimal("-1E+100"))
                .flatMap(invalid -> Stream.of(
                        Arguments.of(invalid, BigDecimal.ONE),
                        Arguments.of(BigDecimal.ONE, invalid)));
    }

    static Stream<Double> invalidDistances() {
        return Stream.of(-Double.MIN_VALUE, -0.01, -1.0, -Double.MAX_VALUE,
                Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY);
    }

    private static void assertFinalFee(String expected, BigDecimal actual) {
        assertAll(
                () -> assertEquals(0, new BigDecimal(expected).compareTo(actual),
                        () -> "Expected " + expected + " but was " + actual),
                () -> assertEquals(2, actual.scale(), "Finalized fee must have two decimal places"));
    }
}
