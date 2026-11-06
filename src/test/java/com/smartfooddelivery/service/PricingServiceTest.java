package com.smartfooddelivery.service;

import com.smartfooddelivery.domain.enums.OrderStatus;
import com.smartfooddelivery.domain.model.GeoLocation;
import com.smartfooddelivery.domain.model.Order;
import com.smartfooddelivery.domain.model.PriceBreakdown;
import com.smartfooddelivery.domain.model.Restaurant;
import com.smartfooddelivery.strategy.delivery.DeliveryFeeStrategy;
import com.smartfooddelivery.strategy.delivery.DistanceBasedDeliveryFeeStrategy;
import com.smartfooddelivery.strategy.discount.PercentageDiscountStrategy;
import com.smartfooddelivery.strategy.pricing.DynamicPricingStrategy;
import com.smartfooddelivery.strategy.pricing.ExpressPricingStrategy;
import com.smartfooddelivery.strategy.pricing.NormalPricingStrategy;
import com.smartfooddelivery.strategy.pricing.PeakHourPricingStrategy;
import com.smartfooddelivery.strategy.pricing.PromotionalPricingStrategy;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.util.stream.Stream;

import static com.smartfooddelivery.support.PricingPaymentDriverFixtures.AT;
import static com.smartfooddelivery.support.PricingPaymentDriverFixtures.CLOCK;
import static com.smartfooddelivery.support.PricingPaymentDriverFixtures.OTHER_ID;
import static com.smartfooddelivery.support.PricingPaymentDriverFixtures.assertMoney;
import static com.smartfooddelivery.support.PricingPaymentDriverFixtures.mockPort;
import static com.smartfooddelivery.support.PricingPaymentDriverFixtures.order;
import static com.smartfooddelivery.support.PricingPaymentDriverFixtures.restaurant;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

class PricingServiceTest {
    @ParameterizedTest
    @MethodSource("pricingCases")
    void shouldCombineOneRealPricingStrategyWithDeliveryFee(boolean express, DynamicPricingStrategy strategy,
            String surcharge, String discount, String total) {
        Order order = order(express, new GeoLocation(0, 0), "100.00", 1);
        PricingService service = new PricingService(
                new DistanceBasedDeliveryFeeStrategy(new BigDecimal("2"), BigDecimal.ONE), CLOCK);

        PriceBreakdown first = service.calculatePrice(order, restaurant(), strategy);
        PriceBreakdown repeated = service.calculatePrice(order, restaurant(), strategy);

        assertBreakdown(first, "100", "2", surcharge, discount, total);
        assertBreakdown(repeated, "100", "2", surcharge, discount, total);
        assertTrue(order.getPriceBreakdown().isEmpty());
        assertTrue(order.getPayment().isEmpty());
        assertEquals(OrderStatus.PENDING, order.getStatus());
    }

    @Test
    void shouldCalculateGeographicDeliveryFeeFromRestaurantToCustomer() {
        Order order = order(false, new GeoLocation(0, 1), "12.50", 2);
        PricingService service = new PricingService(new DistanceBasedDeliveryFeeStrategy(
                new BigDecimal("2"), new BigDecimal("0.50")), CLOCK);

        PriceBreakdown result = service.calculatePrice(order, restaurant(), new NormalPricingStrategy());

        // One degree along the equator using the existing configured spherical radius.
        assertBreakdown(result, "25.00", "57.60", "0", "0", "82.60");
    }

    @Test
    void shouldFinalizeWholeSubtotalOnceBeforePercentageCalculation() {
        Order order = order(false, new GeoLocation(0, 0), "0.335", 3);
        PricingService service = new PricingService(new DistanceBasedDeliveryFeeStrategy(
                BigDecimal.ZERO, BigDecimal.ZERO), CLOCK);

        PriceBreakdown result = service.calculatePrice(order, restaurant(),
                new PromotionalPricingStrategy(new PercentageDiscountStrategy(new BigDecimal("0.50"))));

        assertBreakdown(result, "1.01", "0", "0", "0.51", "0.50");
        assertEquals(0, new BigDecimal("1.005").compareTo(order.calculateSubtotal()));
        assertEquals(new BigDecimal("0.335"), order.getItems().getFirst().getUnitPriceSnapshot());
    }

    @Test
    void shouldUseInjectedInstantAndInvokeEachCalculationExactlyOnceWithoutReplacingOrderPricing() {
        Order order = order(false, new GeoLocation(0, 1), "100", 1);
        PriceBreakdown existing = new PriceBreakdown(BigDecimal.TEN, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO);
        order.setPriceBreakdown(existing);
        DeliveryFeeStrategy delivery = mockPort(DeliveryFeeStrategy.class);
        DynamicPricingStrategy dynamic = mockPort(DynamicPricingStrategy.class);
        when(delivery.calculateFee(anyDouble())).thenReturn(new BigDecimal("2.005"));
        when(dynamic.supports(order)).thenReturn(true);
        when(dynamic.calculateAdjustment(order, new BigDecimal("100.00"), AT)).thenReturn(new BigDecimal("1.005"));
        PricingService service = new PricingService(delivery, CLOCK);

        PriceBreakdown result = service.calculatePrice(order, restaurant(), dynamic);

        assertBreakdown(result, "100", "2.01", "1.01", "0", "103.02");
        ArgumentCaptor<Double> distance = ArgumentCaptor.forClass(Double.class);
        verify(delivery).calculateFee(distance.capture());
        assertEquals(111.1950802335329, distance.getValue(), 1E-9);
        verify(dynamic).supports(order);
        verify(dynamic).calculateAdjustment(order, new BigDecimal("100.00"), AT);
        verifyNoMoreInteractions(delivery, dynamic);
        assertSame(existing, order.getPriceBreakdown().orElseThrow());
        assertTrue(order.getPayment().isEmpty());
    }

    @ParameterizedTest
    @CsvSource({"1.0049, 1.00, 0, 101.00", "1.005, 1.01, 0, 101.01",
            "-1.005, 0, 1.01, 98.99", "0, 0, 0, 100.00", "-100, 0, 100, 0.00"})
    void shouldSplitSignedAdjustmentAndRoundFinalAmounts(String adjustment, String surcharge, String discount, String total) {
        Order order = order();
        DynamicPricingStrategy dynamic = mockPort(DynamicPricingStrategy.class);
        when(dynamic.supports(order)).thenReturn(true);
        when(dynamic.calculateAdjustment(order, new BigDecimal("100.00"), AT)).thenReturn(new BigDecimal(adjustment));
        PricingService service = new PricingService(distance -> BigDecimal.ZERO, CLOCK);

        PriceBreakdown result = service.calculatePrice(order, restaurant(), dynamic);

        assertBreakdown(result, "100", "0", surcharge, discount, total);
    }

    @ParameterizedTest
    @MethodSource("incompatibleStrategies")
    void shouldRejectIncompatibleRealOrderStrategyCombinations(Order order, DynamicPricingStrategy strategy) {
        DeliveryFeeStrategy delivery = mockPort(DeliveryFeeStrategy.class);
        PricingService service = new PricingService(delivery, CLOCK);

        assertThrows(IllegalArgumentException.class, () -> service.calculatePrice(order, restaurant(), strategy));
        verifyNoInteractions(delivery);
    }

    @Test
    void shouldRejectMissingArgumentsWrongRestaurantAndMissingDestination() {
        PricingService service = new PricingService(distance -> BigDecimal.ZERO, CLOCK);
        DynamicPricingStrategy normal = new NormalPricingStrategy();

        assertThrows(IllegalArgumentException.class, () -> service.calculatePrice(null, restaurant(), normal));
        assertThrows(IllegalArgumentException.class, () -> service.calculatePrice(order(), null, normal));
        assertThrows(IllegalArgumentException.class, () -> service.calculatePrice(order(), restaurant(), null));
        assertThrows(IllegalArgumentException.class, () -> service.calculatePrice(order(),
                restaurant(OTHER_ID, new GeoLocation(0, 0)), normal));
        assertThrows(IllegalArgumentException.class, () -> service.calculatePrice(
                order(false, null, "100", 1), restaurant(), normal));
        assertThrows(IllegalArgumentException.class, () -> new PricingService(null, CLOCK));
        assertThrows(IllegalArgumentException.class, () -> new PricingService(distance -> BigDecimal.ZERO, null));
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"-0.0001", "-1"})
    void shouldRejectInvalidDeliveryResultsBeforeRoundingCanHideNegativeSigns(String value) {
        DeliveryFeeStrategy delivery = distance -> value == null ? null : new BigDecimal(value);
        PricingService service = new PricingService(delivery, CLOCK);

        assertThrows(IllegalStateException.class, () -> service.calculatePrice(order(), restaurant(), new NormalPricingStrategy()));
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"-100.0001", "-101"})
    void shouldRejectNullAdjustmentOrDiscountAboveEligibleSubtotal(String value) {
        Order order = order();
        DynamicPricingStrategy dynamic = mockPort(DynamicPricingStrategy.class);
        when(dynamic.supports(order)).thenReturn(true);
        when(dynamic.calculateAdjustment(order, new BigDecimal("100.00"), AT))
                .thenReturn(value == null ? null : new BigDecimal(value));
        PricingService service = new PricingService(distance -> BigDecimal.ZERO, CLOCK);

        assertThrows(IllegalStateException.class, () -> service.calculatePrice(order, restaurant(), dynamic));
    }

    static Stream<Arguments> pricingCases() {
        return Stream.of(
                Arguments.of(false, new NormalPricingStrategy(), "0", "0", "102"),
                Arguments.of(false, peak(), "10", "0", "112"),
                Arguments.of(true, new ExpressPricingStrategy(new BigDecimal("5.555")), "5.56", "0", "107.56"),
                Arguments.of(false, new PromotionalPricingStrategy(new PercentageDiscountStrategy(new BigDecimal("0.15"))), "0", "15", "87"));
    }

    static Stream<Arguments> incompatibleStrategies() {
        Order express = order(true, new GeoLocation(0, 0), "100", 1);
        return Stream.of(Arguments.of(express, new NormalPricingStrategy()), Arguments.of(express, peak()),
                Arguments.of(express, new PromotionalPricingStrategy(new PercentageDiscountStrategy(BigDecimal.ONE))),
                Arguments.of(order(), new ExpressPricingStrategy(BigDecimal.ONE)));
    }

    private static PeakHourPricingStrategy peak() {
        return new PeakHourPricingStrategy(ZoneOffset.UTC, LocalTime.of(18, 0), LocalTime.of(20, 0), new BigDecimal("0.10"));
    }

    private static void assertBreakdown(PriceBreakdown price, String subtotal, String fee,
            String surcharge, String discount, String total) {
        assertMoney(subtotal, price.getSubtotal());
        assertMoney(fee, price.getDeliveryFee());
        assertMoney(surcharge, price.getSurcharge());
        assertMoney(discount, price.getDiscount());
        assertMoney(total, price.getTotal());
    }
}
