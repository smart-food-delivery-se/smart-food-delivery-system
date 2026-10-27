package com.smartfooddelivery.domain.model;

public class DeliveryAddress {
    private final String street;
    private final String city;
    private final String details;
    private final GeoLocation location;

    public DeliveryAddress(String street, String city, String details, GeoLocation location) {
        if (!hasValidStructure(street, city, location)) {
            throw new IllegalArgumentException("Address requires a nonblank street and city and a location.");
        }
        if (details == null) {
            throw new IllegalArgumentException("Address details must not be null.");
        }
        this.street = street;
        this.city = city;
        this.details = details;
        this.location = location;
    }

    public boolean isStructurallyValid() {
        return hasValidStructure(street, city, location);
    }

    private static boolean hasValidStructure(String street, String city, GeoLocation location) {
        return street != null && !street.isBlank()
                && city != null && !city.isBlank() && location != null;
    }

    public GeoLocation getLocation() {
        return location;
    }

    public String getStreet() {
        return street;
    }

    public String getCity() {
        return city;
    }
}
