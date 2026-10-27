package com.smartfooddelivery.domain.model;

/**
 * Where an order is delivered. Construction accepts any supplied text so that
 * delivery policy can reject a malformed address through
 * {@link #isStructurallyValid()} instead of failing at object creation.
 */
public class DeliveryAddress {

    /** Street line, preserved as supplied. */
    private final String street;

    /** City name, preserved as supplied. */
    private final String city;

    /** Optional extra instructions such as floor or landmark; may be null or blank. */
    private final String details;

    /** Geographic position of the address. */
    private final GeoLocation location;

    /**
     * Creates a delivery address.
     *
     * @param street street line
     * @param city city name
     * @param details optional extra instructions
     * @param location geographic position
     */
    public DeliveryAddress(String street, String city, String details, GeoLocation location) {
        this.street = street;
        this.city = city;
        this.details = details;
        this.location = location;
    }

    /**
     * Checks that the required parts of the address are present.
     *
     * @return true if street and city are nonblank and a location is set
     */
    public boolean isStructurallyValid() {
        return street != null && !street.isBlank()
                && city != null && !city.isBlank()
                && location != null;
    }

    /**
     * Returns the geographic position of the address.
     *
     * @return location
     */
    public GeoLocation getLocation() {
        return location;
    }

    /**
     * Returns the street line.
     *
     * @return street
     */
    public String getStreet() {
        return street;
    }

    /**
     * Returns the city name.
     *
     * @return city
     */
    public String getCity() {
        return city;
    }
}
