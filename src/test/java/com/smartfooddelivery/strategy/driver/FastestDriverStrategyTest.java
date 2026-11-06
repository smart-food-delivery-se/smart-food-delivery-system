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
import org.junit.jupiter.params.provider.ValueSource;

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

class FastestDriverStrategyTest {
    @Test
    void shouldChooseFartherFasterDriverWhileNearestStrategyChoosesCloserSlowerDriver() {
        Driver nearSlow = driver(ORDER_ID, 0.01, 10);
        Driver farFast = driver(OTHER_ID, 0.10, 20);
        Driver slower = driver(RESTAURANT_ID, 0.05, 5);
        List<Driver> candidates = List.of(nearSlow, farFast, slower);
        Order order = order(false, new GeoLocation(0, 1), "10", 1);
        GeoLocation originalLocation = farFast.getCurrentLocation();
        DriverSelectionStrategy nearest = new NearestDriverStrategy();
        DriverSelectionStrategy fastest = new FastestDriverStrategy();

        Driver nearestResult = nearest.selectDriver(order, restaurant(), candidates).orElseThrow();
        Driver fastestResult = fastest.selectDriver(order, restaurant(), candidates).orElseThrow();

        assertSame(nearSlow, nearestResult);
        assertSame(farFast, fastestResult);
        assertSame(originalLocation, farFast.getCurrentLocation());
        assertEquals(DriverStatus.AVAILABLE, farFast.getStatus());
        assertEquals(DriverStatus.AVAILABLE, nearSlow.getStatus());
        assertEquals(DriverStatus.AVAILABLE, slower.getStatus());
        assertEquals(OrderStatus.PENDING, order.getStatus());
        assertTrue(order.getAssignedDriverId().isEmpty());
    }

    @Test
    void shouldIncludeDeliveryLegRatherThanRankingOnlyPickupTime() {
        Driver nearSlow = driver(ORDER_ID, 0.01, 10);
        Driver farFast = driver(OTHER_ID, 0.10, 20);
        List<Driver> candidates = List.of(nearSlow, farFast);
        DriverSelectionStrategy strategy = new FastestDriverStrategy();
        Order zeroDelivery = order(false, new GeoLocation(0, 0), "10", 1);
        Order longDelivery = order(false, new GeoLocation(0, 1), "10", 1);

        Driver zeroDeliveryWinner = strategy.selectDriver(zeroDelivery, restaurant(), candidates).orElseThrow();
        Driver longDeliveryWinner = strategy.selectDriver(longDelivery, restaurant(), candidates).orElseThrow();

        assertSame(nearSlow, zeroDeliveryWinner);
        assertSame(farFast, longDeliveryWinner);
    }

    @Test
    void shouldChooseCloserDriverAtEqualSpeedEvenIfFartherCandidateAppearsFirst() {
        Driver farther = driver(ORDER_ID, 0.1, 30);
        Driver closer = driver(OTHER_ID, 0.01, 30);
        DriverSelectionStrategy strategy = new FastestDriverStrategy();

        assertSame(closer, strategy.selectDriver(order(), restaurant(), List.of(farther, closer)).orElseThrow());
    }

    @Test
    void shouldRetainFirstCandidateOnEqualEstimatedTimes() {
        Driver first = driver(ORDER_ID, 0.01, 10);
        Driver second = driver(OTHER_ID, 0.01, 10);
        DriverSelectionStrategy strategy = new FastestDriverStrategy();

        assertSame(first, strategy.selectDriver(order(), restaurant(), List.of(first, second)).orElseThrow());
        assertSame(second, strategy.selectDriver(order(), restaurant(), List.of(second, first)).orElseThrow());
    }

    @ParameterizedTest
    @ValueSource(doubles = {1E-100, 0.001, 1E100, Double.MAX_VALUE})
    void shouldSupportVerySmallAndLargePositiveSpeedsWhenEtaIsFinite(double speed) {
        Driver candidate = driver(ORDER_ID, 0.01, speed);
        DriverSelectionStrategy strategy = new FastestDriverStrategy();

        assertSame(candidate, strategy.selectDriver(order(), restaurant(), List.of(candidate)).orElseThrow());
    }

    @Test
    void shouldHandleZeroRouteAtSmallestPositiveSpeedWithoutChangingDriverState() {
        Driver candidate = driver(ORDER_ID, 0, Double.MIN_VALUE);
        candidate.markBusy();
        DriverSelectionStrategy strategy = new FastestDriverStrategy();

        assertSame(candidate, strategy.selectDriver(order(), restaurant(), List.of(candidate)).orElseThrow());
        assertEquals(DriverStatus.BUSY, candidate.getStatus());
    }

    @Test
    void shouldRejectOverflowingEtaWithoutMutatingCandidate() {
        Driver candidate = driver(ORDER_ID, 0.01, Double.MIN_VALUE);
        DriverSelectionStrategy strategy = new FastestDriverStrategy();

        assertThrows(IllegalArgumentException.class, () -> strategy.selectDriver(order(), restaurant(), List.of(candidate)));
        assertEquals(DriverStatus.AVAILABLE, candidate.getStatus());
    }

    @Test
    void shouldReturnEmptyForEmptyCandidateList() {
        DriverSelectionStrategy strategy = new FastestDriverStrategy();

        assertTrue(strategy.selectDriver(order(), restaurant(), List.of()).isEmpty());
    }

    @ParameterizedTest
    @MethodSource("invalidSelectionInputs")
    void shouldRejectInvalidInputsIncludingMissingDeliveryLocation(
            Order order, Restaurant restaurant, List<Driver> candidates) {
        DriverSelectionStrategy strategy = new FastestDriverStrategy();

        assertThrows(IllegalArgumentException.class, () -> strategy.selectDriver(order, restaurant, candidates));
    }

    @ParameterizedTest
    @ValueSource(doubles = {0, -1, Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY})
    void shouldRejectInvalidSpeedsAtExistingDriverConstructionBoundary(double speed) {
        assertThrows(IllegalArgumentException.class, () -> driver(ORDER_ID, 0, speed));
    }

    static Stream<Arguments> invalidSelectionInputs() {
        return Stream.of(Arguments.of(null, restaurant(), List.of()), Arguments.of(order(), null, List.of()),
                Arguments.of(order(), restaurant(), null),
                Arguments.of(order(), restaurant(OTHER_ID, new GeoLocation(0, 0)), List.of()),
                Arguments.of(order(), restaurant(), Arrays.asList((Driver) null)),
                Arguments.of(order(false, null, "10", 1), restaurant(), List.of(driver(ORDER_ID, 0, 10))));
    }
}
