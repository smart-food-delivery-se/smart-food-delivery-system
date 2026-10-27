package com.smartfooddelivery.domain.model;

public class GeoLocation {
    
    private static final double EARTH_RADIUS_KM = 6371.0088;
    
    private final double latitude;
    
    private final double longitude;

    public GeoLocation(double latitude, double longitude) {
        validateCoordinate(latitude, 90, "latitude");
        validateCoordinate(longitude, 180, "longitude");
        this.latitude = latitude;
        this.longitude = longitude;
    }

    private static void validateCoordinate(double value, double limit, String name) {
        if (!Double.isFinite(value) || value < -limit || value > limit) {
            throw new IllegalArgumentException(name + " must be finite and within [-" + limit + ", " + limit + "]");
        }
    }

    public double getLatitude() { return latitude; }

    public double getLongitude() { return longitude; }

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

        a = Math.max(0, Math.min(1, a));
        return 2 * EARTH_RADIUS_KM * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
    }
}
