package com.smartfooddelivery.strategy.driver;

import com.smartfooddelivery.domain.enums.DriverStatus;
import com.smartfooddelivery.domain.enums.OrderStatus;
import com.smartfooddelivery.domain.model.Driver;
import com.smartfooddelivery.domain.model.GeoLocation;
import com.smartfooddelivery.domain.model.Order;
import com.smartfooddelivery.domain.model.Restaurant;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Stream;

import static com.smartfooddelivery.support.PricingPaymentDriverFixtures.ORDER_ID;
import static com.smartfooddelivery.support.PricingPaymentDriverFixtures.OTHER_ID;
import static com.smartfooddelivery.support.PricingPaymentDriverFixtures.RESTAURANT_ID;
import static com.smartfooddelivery.support.PricingPaymentDriverFixtures.driver;
import static com.smartfooddelivery.support.PricingPaymentDriverFixtures.order;
import static com.smartfooddelivery.support.PricingPaymentDriverFixtures.restaurant;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NearestDriverStrategyTest {
    @Test
    void shouldSelectNearestOfMultipleCandidatesUsingPickupLocationWithoutSortingOrMutation() {
        Driver farther = driver(ORDER_ID, 0.10, 60);
        Driver nearest = driver(OTHER_ID, 0.01, 10);
        Driver middle = driver(RESTAURANT_ID, 0.05, 30);
        List<Driver> candidates = new ArrayList<>(List.of(farther, nearest, middle));
        Order order = order(false, new GeoLocation(0, 1), "10", 1);
        Restaurant restaurant = restaurant();
        GeoLocation originalLocation = nearest.getCurrentLocation();
        DriverSelectionStrategy strategy = new NearestDriverStrategy();

        Driver selected = strategy.selectDriver(order, restaurant, candidates).orElseThrow();

        assertSame(nearest, selected);
        assertEquals(1.111950802335329, originalLocation.distanceKmTo(restaurant.getLocation()), 1E-10);
        assertEquals(List.of(farther, nearest, middle), candidates);
        assertSame(originalLocation, nearest.getCurrentLocation());
        assertEquals(DriverStatus.AVAILABLE, nearest.getStatus());
        assertEquals(DriverStatus.AVAILABLE, farther.getStatus());
        assertEquals(DriverStatus.AVAILABLE, middle.getStatus());
        assertEquals(OrderStatus.PENDING, order.getStatus());
        assertTrue(order.getAssignedDriverId().isEmpty());
    }

    @Test
    void shouldRetainFirstCandidateOnEqualPickupDistances() {
        Driver first = driver(ORDER_ID, 0.01, 10);
        Driver second = driver(OTHER_ID, 0.01, 100);
        DriverSelectionStrategy strategy = new NearestDriverStrategy();

        assertSame(first, strategy.selectDriver(order(), restaurant(), List.of(first, second)).orElseThrow());
        assertSame(second, strategy.selectDriver(order(), restaurant(), List.of(second, first)).orElseThrow());
    }

    @Test
    void shouldTrustSuppliedCandidatesInsteadOfDuplicatingAvailabilityOrTypeEligibilityFiltering() {
        Driver supplied = driver(ORDER_ID, 0, 10);
        supplied.markBusy();
        Driver farther = driver(OTHER_ID, 0.1, 100);
        DriverSelectionStrategy strategy = new NearestDriverStrategy();
        Order order = order(false, new GeoLocation(0, 1), "10", 1);

        assertSame(supplied, strategy.selectDriver(order, restaurant(), List.of(supplied, farther)).orElseThrow());
        assertEquals(DriverStatus.BUSY, supplied.getStatus());
        assertTrue(order.getAssignedDriverId().isEmpty());
    }

    @Test
    void shouldReturnEmptyForNoCandidatesAndHandleSingleCandidateAtRestaurant() {
        DriverSelectionStrategy strategy = new NearestDriverStrategy();
        Driver atRestaurant = driver(ORDER_ID, 0, 10);

        assertTrue(strategy.selectDriver(order(), restaurant(), List.of()).isEmpty());
        assertSame(atRestaurant, strategy.selectDriver(order(), restaurant(), List.of(atRestaurant)).orElseThrow());
    }

    @ParameterizedTest
    @MethodSource("invalidSelectionInputs")
    void shouldRejectMissingArgumentsMismatchedRestaurantAndNullCandidates(
            Order order, Restaurant restaurant, List<Driver> candidates) {
        DriverSelectionStrategy strategy = new NearestDriverStrategy();

        assertThrows(IllegalArgumentException.class, () -> strategy.selectDriver(order, restaurant, candidates));
    }

    static Stream<Arguments> invalidSelectionInputs() {
        return Stream.of(Arguments.of(null, restaurant(), List.of()), Arguments.of(order(), null, List.of()),
                Arguments.of(order(), restaurant(), null),
                Arguments.of(order(), restaurant(OTHER_ID, new GeoLocation(0, 0)), List.of()),
                Arguments.of(order(), restaurant(), Arrays.asList((Driver) null)));
    }
}
