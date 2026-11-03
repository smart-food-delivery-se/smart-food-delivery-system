package com.smartfooddelivery.strategy.pricing;

import com.smartfooddelivery.domain.model.Order;
import com.smartfooddelivery.domain.model.PriceBreakdown;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.math.BigDecimal;
import java.time.Instant;

import static com.smartfooddelivery.strategy.pricing.PricingTestFixtures.AT;
import static com.smartfooddelivery.strategy.pricing.PricingTestFixtures.assertAmount;
import static com.smartfooddelivery.strategy.pricing.PricingTestFixtures.order;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ExpressPricingStrategyTest {
    @ParameterizedTest
    @CsvSource({"5.50, 5.50", "0, 0.00", "0.000, 0.00", "1.0049, 1.00",
            "1.005, 1.01", "1.015, 1.02", "9.995, 10.00", "1E+100, 1E+100"})
    void shouldReturnConfiguredSurchargeRoundedHalfUp(String configured, String expected) {
        DynamicPricingStrategy strategy = new ExpressPricingStrategy(new BigDecimal(configured));

        BigDecimal adjustment = strategy.calculateAdjustment(order("express"), BigDecimal.ZERO, AT);

        assertAmount(expected, adjustment);
    }

    @Test
    void shouldSupportOnlyExpressOrders() {
        DynamicPricingStrategy strategy = new ExpressPricingStrategy(BigDecimal.ONE);

        assertTrue(strategy.supports(order("express")));
        assertFalse(strategy.supports(order("standard")));
        assertFalse(strategy.supports(order("scheduled")));
        assertFalse(strategy.supports(null));
    }

    @Test
    void shouldCalculateExpressChargeOnceWithoutAccumulatingOrChangingOrder() {
        Order express = order("express");
        DynamicPricingStrategy strategy = new ExpressPricingStrategy(new BigDecimal("5.50"));

        BigDecimal first = strategy.calculateAdjustment(express, express.calculateSubtotal(), AT);
        BigDecimal repeated = strategy.calculateAdjustment(express, express.calculateSubtotal(), AT.plusSeconds(1));
        PriceBreakdown bill = new PriceBreakdown(express.calculateSubtotal(), new BigDecimal("2.00"),
                repeated, BigDecimal.ZERO);

        assertAmount("5.50", first);
        assertAmount("5.50", repeated);
        assertAmount("100.00", express.calculateSubtotal());
        assertAmount("107.50", bill.getTotal());
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"-0.00001", "-1", "-1E+100"})
    void shouldRejectInvalidSurcharge(String configured) {
        BigDecimal surcharge = configured == null ? null : new BigDecimal(configured);

        assertThrows(IllegalArgumentException.class, () -> new ExpressPricingStrategy(surcharge));
    }

    @ParameterizedTest
    @MethodSource("com.smartfooddelivery.strategy.pricing.PricingTestFixtures#invalidExpressInputs")
    void shouldRejectInvalidPricingInputs(Order order, BigDecimal subtotal, Instant at) {
        DynamicPricingStrategy strategy = new ExpressPricingStrategy(BigDecimal.ONE);

        assertThrows(IllegalArgumentException.class, () -> strategy.calculateAdjustment(order, subtotal, at));
    }
}
