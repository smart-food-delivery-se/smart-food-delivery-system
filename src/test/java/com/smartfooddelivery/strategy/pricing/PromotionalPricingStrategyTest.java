package com.smartfooddelivery.strategy.pricing;

import com.smartfooddelivery.domain.model.Order;
import com.smartfooddelivery.domain.model.PriceBreakdown;
import com.smartfooddelivery.strategy.discount.DiscountStrategy;
import com.smartfooddelivery.strategy.discount.NoDiscountStrategy;
import com.smartfooddelivery.strategy.discount.PercentageDiscountStrategy;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.MockMakers;

import java.math.BigDecimal;
import java.time.Instant;

import static com.smartfooddelivery.strategy.pricing.PricingTestFixtures.AT;
import static com.smartfooddelivery.strategy.pricing.PricingTestFixtures.assertAmount;
import static com.smartfooddelivery.strategy.pricing.PricingTestFixtures.order;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.withSettings;

class PromotionalPricingStrategyTest {
    @ParameterizedTest
    @CsvSource({"0, 0", "0.00, 0", "0.01, -0.01", "5.2500, -5.25", "100, -100"})
    void shouldDelegateExactlyOnceAndNegateFinalizedDiscount(String returned, String expected) {
        DiscountStrategy discounts = mockDiscounts();
        BigDecimal subtotal = new BigDecimal("100.00");
        when(discounts.calculateDiscount(subtotal)).thenReturn(new BigDecimal(returned));
        DynamicPricingStrategy strategy = new PromotionalPricingStrategy(discounts);

        BigDecimal adjustment = strategy.calculateAdjustment(order("standard"), subtotal, AT);

        assertAmount(expected, adjustment);
        verify(discounts, times(1)).calculateDiscount(subtotal);
        verifyNoMoreInteractions(discounts);
    }

    @Test
    void shouldNotAccumulateDiscountAcrossRepeatedCalculationsOrApplyItTwiceInBreakdown() {
        Order order = order("standard");
        DiscountStrategy discounts = mockDiscounts();
        BigDecimal subtotal = order.calculateSubtotal();
        when(discounts.calculateDiscount(subtotal)).thenReturn(new BigDecimal("15.00"));
        DynamicPricingStrategy strategy = new PromotionalPricingStrategy(discounts);

        BigDecimal first = strategy.calculateAdjustment(order, subtotal, AT);
        BigDecimal repeated = strategy.calculateAdjustment(order, subtotal, AT.plusSeconds(1));
        PriceBreakdown bill = new PriceBreakdown(subtotal, new BigDecimal("2.00"), BigDecimal.ZERO, repeated.negate());

        assertAmount("-15.00", first);
        assertAmount("-15.00", repeated);
        assertAmount("87.00", bill.getTotal());
        assertAmount("100.00", order.calculateSubtotal());
        verify(discounts, times(2)).calculateDiscount(subtotal);
        verifyNoMoreInteractions(discounts);
    }

    @Test
    void shouldIntegrateRealPercentageAndNoDiscountStrategies() {
        DynamicPricingStrategy percentage = new PromotionalPricingStrategy(new PercentageDiscountStrategy(new BigDecimal("0.15")));
        DynamicPricingStrategy none = new PromotionalPricingStrategy(new NoDiscountStrategy());

        BigDecimal discounted = percentage.calculateAdjustment(order("standard"), new BigDecimal("10.0000"), AT);
        BigDecimal undiscounted = none.calculateAdjustment(order("standard"), BigDecimal.ZERO, AT);

        assertAmount("-1.50", discounted);
        assertAmount("0", undiscounted);
        assertThrows(IllegalArgumentException.class,
                () -> percentage.calculateAdjustment(order("standard"), new BigDecimal("0.005"), AT));
    }

    @ParameterizedTest
    @MethodSource("com.smartfooddelivery.strategy.pricing.PricingTestFixtures#nonExpressOrders")
    void shouldSupportStandardAndScheduledOrdersWithoutConsultingDiscountCalculator(Order order) {
        DiscountStrategy discounts = mockDiscounts();
        DynamicPricingStrategy strategy = new PromotionalPricingStrategy(discounts);

        assertTrue(strategy.supports(order));
        assertFalse(strategy.supports(order("express")));
        assertFalse(strategy.supports(null));
        verifyNoInteractions(discounts);
    }

    @ParameterizedTest
    @MethodSource("com.smartfooddelivery.strategy.pricing.PricingTestFixtures#invalidNonExpressInputs")
    void shouldRejectInvalidInputsBeforeDelegating(Order order, BigDecimal subtotal, Instant at) {
        DiscountStrategy discounts = mockDiscounts();
        DynamicPricingStrategy strategy = new PromotionalPricingStrategy(discounts);

        assertThrows(IllegalArgumentException.class, () -> strategy.calculateAdjustment(order, subtotal, at));
        verifyNoInteractions(discounts);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"-0.01", "100.01", "0.005"})
    void shouldRejectInvalidDiscountResultsRatherThanCorrectingThem(String value) {
        DiscountStrategy discounts = mockDiscounts();
        BigDecimal subtotal = new BigDecimal("100.00");
        when(discounts.calculateDiscount(subtotal)).thenReturn(value == null ? null : new BigDecimal(value));
        DynamicPricingStrategy strategy = new PromotionalPricingStrategy(discounts);

        assertThrows(IllegalStateException.class, () -> strategy.calculateAdjustment(order("standard"), subtotal, AT));
        verify(discounts).calculateDiscount(subtotal);
        verifyNoMoreInteractions(discounts);
    }

    @Test
    void shouldPropagateDiscountCalculatorRejectionWithoutRetrying() {
        DiscountStrategy discounts = mockDiscounts();
        IllegalArgumentException rejection = new IllegalArgumentException("Invalid eligible subtotal");
        when(discounts.calculateDiscount(BigDecimal.TEN)).thenThrow(rejection);
        DynamicPricingStrategy strategy = new PromotionalPricingStrategy(discounts);

        IllegalArgumentException actual = assertThrows(IllegalArgumentException.class,
                () -> strategy.calculateAdjustment(order("standard"), BigDecimal.TEN, AT));

        assertSame(rejection, actual);
        verify(discounts).calculateDiscount(BigDecimal.TEN);
        verifyNoMoreInteractions(discounts);
    }

    @Test
    void shouldRejectMissingDiscountCalculator() {
        assertThrows(IllegalArgumentException.class, () -> new PromotionalPricingStrategy(null));
    }

    private static DiscountStrategy mockDiscounts() {
        return mock(DiscountStrategy.class, withSettings().mockMaker(MockMakers.PROXY));
    }
}
