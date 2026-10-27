package com.smartfooddelivery.domain.model;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RestaurantTest {
    private static final UUID ID = new UUID(0, 10);
    private static final UUID MANAGER_ID = new UUID(0, 20);
    private static final GeoLocation LOCATION = new GeoLocation(0, 0);

    private Restaurant restaurant(boolean open, double radius) {
        return new Restaurant(ID, MANAGER_ID, "Restaurant", LOCATION, open,
                new BigDecimal("10.00"), radius, new Menu(ID, List.of()));
    }

    private DeliveryAddress address(GeoLocation location) {
        return new DeliveryAddress("Test street", "Test city", "", location);
    }

    @Test
    void shouldPreserveRestaurantInformationAndMenu() {
        MenuItem item = new MenuItem(new UUID(0, 1), "Wrap", BigDecimal.ONE, true);
        Menu menu = new Menu(ID, List.of(item));
        Restaurant restaurant = new Restaurant(ID, MANAGER_ID, "Restaurant", LOCATION,
                true, new BigDecimal("10.125"), 5, menu);
        assertEquals(ID, restaurant.getId());
        assertEquals(MANAGER_ID, restaurant.getManagerId());
        assertSame(LOCATION, restaurant.getLocation());
        assertSame(menu, restaurant.getMenu());
        assertSame(item, restaurant.getMenu().findItem(item.getId()).orElseThrow());
        assertEquals(0, new BigDecimal("10.125").compareTo(restaurant.getMinimumOrderValue()));
        assertTrue(restaurant.isOpen());
    }

    @Test
    void shouldSupportInitiallyClosedAndOpenRestaurants() {
        assertFalse(restaurant(false, 5).isOpen());
        assertTrue(restaurant(true, 5).isOpen());
    }

    @Test
    void shouldOpenAndCloseWithoutChangingOtherState() {
        Restaurant restaurant = restaurant(false, 5);
        restaurant.setOpen(true);
        assertTrue(restaurant.isOpen());
        restaurant.setOpen(false);
        assertFalse(restaurant.isOpen());
        assertEquals(ID, restaurant.getId());
        assertEquals(0, new BigDecimal("10.00").compareTo(restaurant.getMinimumOrderValue()));
    }

    @Test
    void shouldAcceptDestinationInsideAndRejectOutsideRadius() {
        Restaurant restaurant = restaurant(true, 5);
        assertTrue(restaurant.isInDeliveryZone(address(new GeoLocation(0, 0.01))));
        assertFalse(restaurant.isInDeliveryZone(address(new GeoLocation(0, 0.1))));
    }

    @Test
    void shouldIncludeExactBoundaryWithoutExtraTolerance() {
        GeoLocation destination = new GeoLocation(0, 0.02);
        double distance = LOCATION.distanceKmTo(destination);
        assertTrue(restaurant(true, distance).isInDeliveryZone(address(destination)));
        assertFalse(restaurant(true, Math.nextDown(distance)).isInDeliveryZone(address(destination)));
        assertTrue(restaurant(true, Math.nextUp(distance)).isInDeliveryZone(address(destination)));
    }

    @Test
    void shouldKeepGeographicZoneIndependentOfOpeningStatus() {
        Restaurant restaurant = restaurant(false, 5);
        assertTrue(restaurant.isInDeliveryZone(address(LOCATION)));
        assertFalse(restaurant.isInDeliveryZone(address(new GeoLocation(0, 1))));
    }

    @Test
    void shouldAllowZeroRadiusForSameLocationOnly() {
        Restaurant restaurant = restaurant(true, 0);
        assertTrue(restaurant.isInDeliveryZone(address(LOCATION)));
        assertFalse(restaurant.isInDeliveryZone(address(new GeoLocation(0, 0.00001))));
    }

    @Test
    void shouldRejectNullAddressAsOutsideZone() {
        assertFalse(restaurant(true, 5).isInDeliveryZone(null));
    }

    @Test
    void shouldRejectStructurallyInvalidAddressAsOutsideZone() {
        DeliveryAddress invalid = new DeliveryAddress("Street", "City", "", LOCATION) {
            @Override
            public boolean isStructurallyValid() {
                return false;
            }
        };
        assertFalse(restaurant(true, 5).isInDeliveryZone(invalid));
    }

    @Test
    void shouldRejectNullIdentifiers() {
        Menu menu = new Menu(ID, List.of());
        assertThrows(IllegalArgumentException.class, () -> new Restaurant(null, MANAGER_ID,
                "Restaurant", LOCATION, true, BigDecimal.ZERO, 5, menu));
        assertThrows(IllegalArgumentException.class, () -> new Restaurant(ID, null,
                "Restaurant", LOCATION, true, BigDecimal.ZERO, 5, menu));
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "\t\r\n", "\u2003"})
    void shouldRejectInvalidName(String name) {
        assertThrows(IllegalArgumentException.class, () -> new Restaurant(ID, MANAGER_ID,
                name, LOCATION, true, BigDecimal.ZERO, 5, new Menu(ID, List.of())));
    }

    @Test
    void shouldRejectMissingLocationOrMenu() {
        assertThrows(IllegalArgumentException.class, () -> new Restaurant(ID, MANAGER_ID,
                "Restaurant", null, true, BigDecimal.ZERO, 5, new Menu(ID, List.of())));
        assertThrows(IllegalArgumentException.class, () -> new Restaurant(ID, MANAGER_ID,
                "Restaurant", LOCATION, true, BigDecimal.ZERO, 5, null));
    }

    @Test
    void shouldRejectNullMinimumOrderValue() {
        assertThrows(IllegalArgumentException.class, () -> new Restaurant(ID, MANAGER_ID,
                "Restaurant", LOCATION, true, null, 5, new Menu(ID, List.of())));
    }

    @ParameterizedTest
    @ValueSource(strings = {"-0.01", "-100"})
    void shouldRejectNegativeMinimumOrderValue(String minimum) {
        assertThrows(IllegalArgumentException.class, () -> new Restaurant(ID, MANAGER_ID,
                "Restaurant", LOCATION, true, new BigDecimal(minimum), 5, new Menu(ID, List.of())));
    }

    @Test
    void shouldAllowZeroMinimumWithoutImposingCurrencyOrRounding() {
        Restaurant restaurant = new Restaurant(ID, MANAGER_ID, "Restaurant", LOCATION,
                true, BigDecimal.ZERO, 5, new Menu(ID, List.of()));
        assertEquals(0, BigDecimal.ZERO.compareTo(restaurant.getMinimumOrderValue()));
    }

    @ParameterizedTest
    @ValueSource(doubles = {-0.01, Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY})
    void shouldRejectInvalidRadius(double radius) {
        assertThrows(IllegalArgumentException.class, () -> restaurant(true, radius));
    }
}
