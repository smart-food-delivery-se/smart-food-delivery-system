package com.smartfooddelivery.strategy.pricing;

import com.smartfooddelivery.domain.model.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.stream.Stream;

import static com.smartfooddelivery.strategy.pricing.PricingTestFixtures.AT;
import static com.smartfooddelivery.strategy.pricing.PricingTestFixtures.assertAmount;
import static com.smartfooddelivery.strategy.pricing.PricingTestFixtures.order;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PeakHourPricingStrategyTest {
    @ParameterizedTest
    @CsvSource({"17:59:59.999999999, 0.00", "18:00:00, 10.00", "18:30:00, 10.00",
            "19:59:59.999999999, 10.00", "20:00:00, 0.00", "20:00:00.000000001, 0.00"})
    void shouldIncludeStartAndExcludeEndForDaytimeInterval(String time, String expected) {
        DynamicPricingStrategy strategy = peak("18:00", "20:00", "0.10", ZoneOffset.UTC);
        Instant at = Instant.parse("2026-01-15T" + time + "Z");

        BigDecimal adjustment = strategy.calculateAdjustment(order("standard"), new BigDecimal("100"), at);

        assertAmount(expected, adjustment);
    }

    @ParameterizedTest
    @CsvSource({"21:59:59.999999999, 0", "22:00:00, 10", "23:59:59, 10",
            "00:00:00, 10", "01:59:59.999999999, 10", "02:00:00, 0", "12:00:00, 0"})
    void shouldHandleBothSidesOfMidnightAndExcludeEnd(String time, String expected) {
        DynamicPricingStrategy strategy = peak("22:00", "02:00", "0.10", ZoneOffset.UTC);

        BigDecimal adjustment = strategy.calculateAdjustment(order("standard"), new BigDecimal("100"),
                Instant.parse("2026-01-15T" + time + "Z"));

        assertAmount(expected, adjustment);
    }

    @ParameterizedTest
    @CsvSource({"0, 100, 0", "2.5, 100, 250", "0.12345, 100, 12.35",
            "0.5, 2.01, 1.01", "0.5, 2.03, 1.02", "0.0049, 100, 0.49",
            "0.5, 0.0099, 0.00", "0.5, 0.01, 0.01", "1E+30, 1, 1E+30", "0.1, 0, 0"})
    void shouldMultiplyWithoutPrematureRoundingAndFinalizeHalfUp(String rate, String amount, String expected) {
        DynamicPricingStrategy strategy = peak("18:00", "20:00", rate, ZoneOffset.UTC);

        BigDecimal adjustment = strategy.calculateAdjustment(order("standard"), new BigDecimal(amount), AT);

        assertAmount(expected, adjustment);
    }

    @Test
    void shouldInterpretSameInstantInConfiguredZone() {
        DynamicPricingStrategy utc = peak("18:00", "20:00", "0.1", ZoneOffset.UTC);
        DynamicPricingStrategy plusTwo = peak("18:00", "20:00", "0.1", ZoneOffset.ofHours(2));
        Instant at = Instant.parse("2026-01-15T16:00:00Z");

        BigDecimal utcAdjustment = utc.calculateAdjustment(order("standard"), BigDecimal.TEN, at);
        BigDecimal localAdjustment = plusTwo.calculateAdjustment(order("standard"), BigDecimal.TEN, at);

        assertAmount("0", utcAdjustment);
        assertAmount("1", localAdjustment);
    }

    @ParameterizedTest
    @CsvSource({"2026-10-25T00:30:00Z", "2026-10-25T01:30:00Z"})
    void shouldApplySameWallTimeRuleToBothOccurrencesDuringDstOverlap(String instant) {
        DynamicPricingStrategy strategy = peak("02:00", "03:00", "0.1", ZoneId.of("Europe/Berlin"));

        BigDecimal adjustment = strategy.calculateAdjustment(order("standard"), BigDecimal.TEN,
                Instant.parse(instant));

        assertAmount("1", adjustment);
    }

    @ParameterizedTest
    @CsvSource({"2026-03-29T00:59:59Z, 0", "2026-03-29T01:00:00Z, 1"})
    void shouldUseActualLocalTimeAcrossDstSpringGap(String instant, String expected) {
        DynamicPricingStrategy strategy = peak("02:00", "04:00", "0.1", ZoneId.of("Europe/Berlin"));

        BigDecimal adjustment = strategy.calculateAdjustment(order("standard"), BigDecimal.TEN,
                Instant.parse(instant));

        assertAmount(expected, adjustment);
    }

    @ParameterizedTest
    @MethodSource("com.smartfooddelivery.strategy.pricing.PricingTestFixtures#nonExpressOrders")
    void shouldSupportNonExpressOrders(Order order) {
        DynamicPricingStrategy strategy = peak("18:00", "20:00", "0.1", ZoneOffset.UTC);

        assertTrue(strategy.supports(order));
        assertAmount("1", strategy.calculateAdjustment(order, BigDecimal.TEN, AT));
    }

    @Test
    void shouldNotSupportNullOrExpressOrder() {
        DynamicPricingStrategy strategy = peak("18:00", "20:00", "0.1", ZoneOffset.UTC);

        assertFalse(strategy.supports(null));
        assertFalse(strategy.supports(order("express")));
    }

    @ParameterizedTest
    @MethodSource("com.smartfooddelivery.strategy.pricing.PricingTestFixtures#invalidNonExpressInputs")
    void shouldRejectInvalidPricingInputs(Order order, BigDecimal subtotal, Instant at) {
        DynamicPricingStrategy strategy = peak("18:00", "20:00", "0.1", ZoneOffset.UTC);

        assertThrows(IllegalArgumentException.class, () -> strategy.calculateAdjustment(order, subtotal, at));
    }

    @ParameterizedTest
    @MethodSource("invalidConfigurations")
    void shouldRejectMissingConfigurationEqualEndpointsAndNegativeRates(
            ZoneId zone, LocalTime start, LocalTime end, BigDecimal rate) {
        assertThrows(IllegalArgumentException.class, () -> new PeakHourPricingStrategy(zone, start, end, rate));
    }

    static Stream<Arguments> invalidConfigurations() {
        LocalTime start = LocalTime.of(18, 0);
        LocalTime end = LocalTime.of(20, 0);
        return Stream.of(
                Arguments.of(null, start, end, BigDecimal.ONE),
                Arguments.of(ZoneOffset.UTC, null, end, BigDecimal.ONE),
                Arguments.of(ZoneOffset.UTC, start, null, BigDecimal.ONE),
                Arguments.of(ZoneOffset.UTC, start, start, BigDecimal.ONE),
                Arguments.of(ZoneOffset.UTC, start, end, null),
                Arguments.of(ZoneOffset.UTC, start, end, new BigDecimal("-0.00001")));
    }

    private static PeakHourPricingStrategy peak(String start, String end, String rate, ZoneId zone) {
        return new PeakHourPricingStrategy(zone, LocalTime.parse(start), LocalTime.parse(end), new BigDecimal(rate));
    }
}
