package com.smartfooddelivery.domain.model;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DeliveryAddressTest {

    private static final GeoLocation LOCATION = new GeoLocation(31.95, 35.93);

    @Test
    void shouldExposeSuppliedFields() {
        DeliveryAddress address = new DeliveryAddress("12 Main St", "Amman", "Floor 2", LOCATION);

        assertAll(
                () -> assertEquals("12 Main St", address.getStreet()),
                () -> assertEquals("Amman", address.getCity()),
                () -> assertSame(LOCATION, address.getLocation()));
    }

    @Test
    void shouldBeValidWhenStreetCityAndLocationArePresent() {
        assertTrue(new DeliveryAddress("12 Main St", "Amman", null, LOCATION).isStructurallyValid());
    }

    @Test
    void shouldBeValidWithBlankDetails() {
        assertTrue(new DeliveryAddress("12 Main St", "Amman", "  ", LOCATION).isStructurallyValid());
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   "})
    void shouldBeInvalidWhenStreetIsMissingOrBlank(String street) {
        assertFalse(new DeliveryAddress(street, "Amman", null, LOCATION).isStructurallyValid());
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   "})
    void shouldBeInvalidWhenCityIsMissingOrBlank(String city) {
        assertFalse(new DeliveryAddress("12 Main St", city, null, LOCATION).isStructurallyValid());
    }

    @Test
    void shouldBeInvalidWhenLocationIsMissing() {
        assertFalse(new DeliveryAddress("12 Main St", "Amman", null, null).isStructurallyValid());
    }
}
