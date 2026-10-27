package com.smartfooddelivery.domain.model;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DeliveryAddressTest {
    private static final GeoLocation LOCATION = new GeoLocation(31.95, 35.91);

    @Test
    void shouldPreserveAddressAndAcceptEmptyDetails() {
        DeliveryAddress address = new DeliveryAddress(" Test street ", "Test city", "", LOCATION);
        assertEquals(" Test street ", address.getStreet());
        assertEquals("Test city", address.getCity());
        assertSame(LOCATION, address.getLocation());
        assertTrue(address.isStructurallyValid());
    }

    @Test
    void shouldAcceptAdditionalDetails() {
        DeliveryAddress address = new DeliveryAddress("Street", "City", "Floor 2", LOCATION);
        assertTrue(address.isStructurallyValid());
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "\t\n", "\u2003"})
    void shouldRejectInvalidStreet(String street) {
        assertThrows(IllegalArgumentException.class,
                () -> new DeliveryAddress(street, "City", "", LOCATION));
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "\t\n", "\u2003"})
    void shouldRejectInvalidCity(String city) {
        assertThrows(IllegalArgumentException.class,
                () -> new DeliveryAddress("Street", city, "", LOCATION));
    }

    @Test
    void shouldRejectNullDetails() {
        assertThrows(IllegalArgumentException.class,
                () -> new DeliveryAddress("Street", "City", null, LOCATION));
    }

    @Test
    void shouldRejectNullLocation() {
        assertThrows(IllegalArgumentException.class,
                () -> new DeliveryAddress("Street", "City", "", null));
    }
}
