package com.smartfooddelivery.domain.model;

/** An immutable geographic point in decimal degrees. */
public class GeoLocation {
    /** Mean spherical Earth radius, in kilometres. */
    private static final double EARTH_RADIUS_KM = 6371.0088;
    /** Latitude in degrees, from -90 through 90. */
    private final double latitude;
    /** Longitude in degrees, from -180 through 180. */
    private final double longitude;

    /**
     * Creates a point using decimal degrees.
     * @param latitude north/south coordinate
     * @param longitude east/west coordinate
     * @throws IllegalArgumentException if either coordinate is non-finite or out of range
     */
    public GeoLocation(double latitude, double longitude) {
        validateCoordinate(latitude, 90, "latitude");
        validateCoordinate(longitude, 180, "longitude");
        this.latitude = latitude;
        this.longitude = longitude;
    }

    /** Validates a finite coordinate against its inclusive bounds. */
    private static void validateCoordinate(double value, double limit, String name) {
        if (!Double.isFinite(value) || value < -limit || value > limit) {
            throw new IllegalArgumentException(name + " must be finite and within [-" + limit + ", " + limit + "]");
        }
    }

    /** @return latitude in decimal degrees */
    public double getLatitude() { return latitude; }

    /** @return longitude in decimal degrees */
    public double getLongitude() { return longitude; }

    /**
     * Calculates shortest surface distance on a spherical Earth using Haversine.
     * This is an approximation, not road distance or a route calculation.
     * @param other destination point
     * @return nonnegative distance in kilometres
     * @throws IllegalArgumentException if the destination is null
     */
    public double distanceKmTo(GeoLocation other) {
        if (other == null) {
            throw new IllegalArgumentException("Destination must not be null");
        }
        double lat1 = Math.toRadians(latitude);
        double lat2 = Math.toRadians(other.latitude);
        double halfLat = Math.toRadians(other.latitude - latitude) / 2;
        double halfLon = Math.toRadians(other.longitude - longitude) / 2;
        double a = Math.sin(halfLat) * Math.sin(halfLat)
                + Math.cos(lat1) * Math.cos(lat2) * Math.sin(halfLon) * Math.sin(halfLon);
        // Rounding near antipodal points may push a just outside [0, 1].
        a = Math.max(0, Math.min(1, a));
        return 2 * EARTH_RADIUS_KM * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
    }
}
