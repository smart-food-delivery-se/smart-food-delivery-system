package com.smartfooddelivery.domain.model;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RestaurantTest {
    private static final UUID ID = UUID.fromString("00000000-0000-4000-8000-000000000911");
    private static final UUID MANAGER_ID = UUID.fromString("00000000-0000-4000-8000-000000000912");
    private static final GeoLocation LOCATION = new GeoLocation(31, 35);
    private static final Menu MENU = new Menu(ID, List.of());

    @Test
    void shouldPreserveIdentityManagerMenuLocationAndExactMinimum() {
        BigDecimal minimum = new BigDecimal("10.0001");

        Restaurant restaurant = new Restaurant(ID, MANAGER_ID, "Sample Restaurant", LOCATION, true, minimum, 10, MENU);

        assertAll(
                () -> assertEquals(ID, restaurant.getId()),
                () -> assertEquals(MANAGER_ID, restaurant.getManagerId()),
                () -> assertSame(MENU, restaurant.getMenu()),
                () -> assertSame(LOCATION, restaurant.getLocation()),
                () -> assertEquals(0, minimum.compareTo(restaurant.getMinimumOrderValue())),
                () -> assertEquals(minimum.scale(), restaurant.getMinimumOrderValue().scale()),
                () -> assertTrue(restaurant.isOpen()));
    }

    @Test
    void shouldChangeOnlyOpeningStateAndKeepRestaurantsIndependent() {
        Restaurant first = restaurant(BigDecimal.ZERO, 0);
        Restaurant second = restaurant(BigDecimal.TEN, 10);

        first.setOpen(false);

        assertFalse(first.isOpen());
        assertTrue(second.isOpen());
        first.setOpen(true);
        assertTrue(first.isOpen());
        assertEquals(ID, first.getId());
        assertEquals(MANAGER_ID, first.getManagerId());
        assertSame(MENU, first.getMenu());
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "0.0000", "0.00001", "1E+100"})
    void shouldAcceptNonnegativeConfiguredMinimumWithoutInventingCurrencyLimit(String value) {
        BigDecimal minimum = new BigDecimal(value);

        Restaurant restaurant = restaurant(minimum, 0);

        assertEquals(0, minimum.compareTo(restaurant.getMinimumOrderValue()));
        assertEquals(minimum.scale(), restaurant.getMinimumOrderValue().scale());
    }

    @Test
    void shouldIncludeExactRadiusAndRejectDestinationsImmediatelyBeyondIt() {
        DeliveryAddress destination = new DeliveryAddress("Road", "City", null, new GeoLocation(31.01, 35));
        double exactDistance = LOCATION.distanceKmTo(destination.getLocation());
        Restaurant atBoundary = restaurant(BigDecimal.ZERO, exactDistance);
        Restaurant justInside = restaurant(BigDecimal.ZERO, Math.nextUp(exactDistance));
        Restaurant justOutside = restaurant(BigDecimal.ZERO, Math.nextDown(exactDistance));

        assertTrue(atBoundary.isInDeliveryZone(destination));
        assertTrue(justInside.isInDeliveryZone(destination));
        assertFalse(justOutside.isInDeliveryZone(destination));
    }

    @Test
    void shouldSupportZeroRadiusAndKeepAddressTextAndOpeningValidationSeparate() {
        Restaurant restaurant = restaurant(BigDecimal.ZERO, 0);
        restaurant.setOpen(false);

        boolean sameLocation = restaurant.isInDeliveryZone(new DeliveryAddress(null, null, null, LOCATION));
        boolean differentLocation = restaurant.isInDeliveryZone(
                new DeliveryAddress("Road", "City", null, new GeoLocation(31.01, 35)));

        assertTrue(sameLocation);
        assertFalse(differentLocation);
    }

    @Test
    void shouldAcceptLargeFiniteRadiusWithoutHardcodedMaximum() {
        Restaurant restaurant = restaurant(BigDecimal.ZERO, Double.MAX_VALUE);

        assertTrue(restaurant.isInDeliveryZone(
                new DeliveryAddress("Road", "City", null, new GeoLocation(-31, -145))));
    }

    @Test
    void shouldRejectMissingAddressOrDestinationLocation() {
        Restaurant restaurant = restaurant(BigDecimal.ZERO, 10);

        assertThrows(IllegalArgumentException.class, () -> restaurant.isInDeliveryZone(null));
        assertThrows(IllegalArgumentException.class,
                () -> restaurant.isInDeliveryZone(new DeliveryAddress("Road", "City", null, null)));
    }

    @ParameterizedTest
    @MethodSource("invalidConstruction")
    void shouldRejectMissingRequiredFieldsAndInvalidLimits(UUID id, UUID managerId, String name,
            GeoLocation location, BigDecimal minimum, double radius, Menu menu) {
        assertThrows(IllegalArgumentException.class,
                () -> new Restaurant(id, managerId, name, location, true, minimum, radius, menu));
    }

    static Stream<Arguments> invalidConstruction() {
        return Stream.of(
                Arguments.of(null, MANAGER_ID, "Name", LOCATION, BigDecimal.ZERO, 10, MENU),
                Arguments.of(ID, null, "Name", LOCATION, BigDecimal.ZERO, 10, MENU),
                Arguments.of(ID, MANAGER_ID, null, LOCATION, BigDecimal.ZERO, 10, MENU),
                Arguments.of(ID, MANAGER_ID, "", LOCATION, BigDecimal.ZERO, 10, MENU),
                Arguments.of(ID, MANAGER_ID, " \t", LOCATION, BigDecimal.ZERO, 10, MENU),
                Arguments.of(ID, MANAGER_ID, "Name", null, BigDecimal.ZERO, 10, MENU),
                Arguments.of(ID, MANAGER_ID, "Name", LOCATION, BigDecimal.ZERO, 10, null),
                Arguments.of(ID, MANAGER_ID, "Name", LOCATION, null, 10, MENU),
                Arguments.of(ID, MANAGER_ID, "Name", LOCATION, new BigDecimal("-0.001"), 10, MENU),
                Arguments.of(ID, MANAGER_ID, "Name", LOCATION, BigDecimal.ZERO, -Double.MIN_VALUE, MENU),
                Arguments.of(ID, MANAGER_ID, "Name", LOCATION, BigDecimal.ZERO, Double.NaN, MENU),
                Arguments.of(ID, MANAGER_ID, "Name", LOCATION, BigDecimal.ZERO, Double.POSITIVE_INFINITY, MENU),
                Arguments.of(ID, MANAGER_ID, "Name", LOCATION, BigDecimal.ZERO, Double.NEGATIVE_INFINITY, MENU));
    }

    private static Restaurant restaurant(BigDecimal minimum, double radius) {
        return new Restaurant(ID, MANAGER_ID, "Sample Restaurant", LOCATION, true, minimum, radius, MENU);
    }
}
