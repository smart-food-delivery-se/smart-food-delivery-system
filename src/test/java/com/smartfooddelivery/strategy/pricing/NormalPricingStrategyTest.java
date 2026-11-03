package com.smartfooddelivery.strategy.pricing;

import com.smartfooddelivery.domain.model.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.math.BigDecimal;
import java.time.Instant;

import static com.smartfooddelivery.strategy.pricing.PricingTestFixtures.AT;
import static com.smartfooddelivery.strategy.pricing.PricingTestFixtures.assertAmount;
import static com.smartfooddelivery.strategy.pricing.PricingTestFixtures.order;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NormalPricingStrategyTest {
    @ParameterizedTest
    @MethodSource("com.smartfooddelivery.strategy.pricing.PricingTestFixtures#nonExpressOrders")
    void shouldSupportStandardAndScheduledOrdersAndReturnZero(Order order) {
        DynamicPricingStrategy strategy = new NormalPricingStrategy();

        BigDecimal adjustment = strategy.calculateAdjustment(order, new BigDecimal("100.00"), AT);

        assertTrue(strategy.supports(order));
        assertAmount("0.00", adjustment);
        assertAmount("100.00", order.calculateSubtotal());
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "0.0000", "0.005", "100.12345", "1E+100"})
    void shouldReturnZeroForEveryValidNonnegativeSubtotal(String amount) {
        DynamicPricingStrategy strategy = new NormalPricingStrategy();
        BigDecimal subtotal = new BigDecimal(amount);

        BigDecimal adjustment = strategy.calculateAdjustment(order("standard"), subtotal, AT);

        assertAmount("0", adjustment);
    }

    @Test
    void shouldNotSupportNullOrExpressOrders() {
        DynamicPricingStrategy strategy = new NormalPricingStrategy();

        assertFalse(strategy.supports(null));
        assertFalse(strategy.supports(order("express")));
    }

    @ParameterizedTest
    @MethodSource("com.smartfooddelivery.strategy.pricing.PricingTestFixtures#invalidNonExpressInputs")
    void shouldRejectInvalidPricingInputs(Order order, BigDecimal subtotal, Instant at) {
        DynamicPricingStrategy strategy = new NormalPricingStrategy();

        assertThrows(IllegalArgumentException.class, () -> strategy.calculateAdjustment(order, subtotal, at));
    }
}
