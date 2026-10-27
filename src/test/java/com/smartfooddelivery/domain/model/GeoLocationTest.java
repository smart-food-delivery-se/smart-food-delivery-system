package com.smartfooddelivery.domain.model;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GeoLocationTest {
    @Test void preservesCoordinatesAndAcceptsBoundaries() {
        GeoLocation point = new GeoLocation(-90, 180);
        assertEquals(-90, point.getLatitude());
        assertEquals(180, point.getLongitude());
        assertDoesNotThrow(() -> new GeoLocation(90, -180));
    }

    @ParameterizedTest
    @ValueSource(doubles = {-90.0001, 90.0001, Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY})
    void rejectsInvalidLatitude(double value) {
        assertThrows(IllegalArgumentException.class, () -> new GeoLocation(value, 0));
    }

    @ParameterizedTest
    @ValueSource(doubles = {-180.0001, 180.0001, Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY})
    void rejectsInvalidLongitude(double value) {
        assertThrows(IllegalArgumentException.class, () -> new GeoLocation(0, value));
    }

    @Test void samePointHasZeroDistance() {
        assertEquals(0, new GeoLocation(31.95, 35.91).distanceKmTo(new GeoLocation(31.95, 35.91)), 1e-9);
    }

    @Test void oneDegreeAlongEquatorIsAbout111Point195Km() {
        assertEquals(111.195, new GeoLocation(0, 0).distanceKmTo(new GeoLocation(0, 1)), 0.001);
    }

    @Test void londonToNewYorkIsAbout5570KmAndSymmetric() {
        GeoLocation london = new GeoLocation(51.5074, -0.1278);
        GeoLocation newYork = new GeoLocation(40.7128, -74.0060);
        assertEquals(5570, london.distanceKmTo(newYork), 2);
        assertEquals(london.distanceKmTo(newYork), newYork.distanceKmTo(london), 1e-9);
    }

    @Test void crossesDateLineByShortPath() {
        assertEquals(222.390, new GeoLocation(0, 179).distanceKmTo(new GeoLocation(0, -179)), 0.001);
    }

    @Test void oppositePointsProduceFiniteHalfCircumference() {
        double distance = new GeoLocation(0, 0).distanceKmTo(new GeoLocation(0, 180));
        assertTrue(Double.isFinite(distance));
        assertEquals(20015.114, distance, 0.001);
    }

    @Test void equivalentLongitudesAndPoleHaveZeroDistance() {
        assertEquals(0, new GeoLocation(0, -180).distanceKmTo(new GeoLocation(0, 180)), 1e-8);
        assertEquals(0, new GeoLocation(90, 0).distanceKmTo(new GeoLocation(90, 100)), 1e-8);
    }

    @Test void rejectsNullDestination() {
        assertThrows(IllegalArgumentException.class, () -> new GeoLocation(0, 0).distanceKmTo(null));
    }
}
