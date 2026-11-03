package com.smartfooddelivery.domain.model;

import java.math.BigDecimal;
import java.util.UUID;

/** Restaurant identity, manager association, menu, and configured delivery limits. */
public class Restaurant {

    /** Stable restaurant identifier. */
    private final UUID id;

    /** Manager receiving restaurant-facing notifications. */
    private final UUID managerId;

    /** Required restaurant name, preserved as supplied. */
    private final String name;

    /** Location used by the existing geographic distance calculation. */
    private final GeoLocation location;

    /** Whether the restaurant is currently open. */
    private boolean open;

    /** Configured nonnegative minimum subtotal, without implicit rounding. */
    private final BigDecimal minimumOrderValue;

    /** Configured finite, nonnegative delivery radius in kilometres. */
    private final double deliveryRadiusKm;

    /** Restaurant menu. */
    private final Menu menu;

    /**
     * Creates a restaurant using caller-supplied configuration.
     *
     * @param id non-null restaurant identifier
     * @param managerId non-null manager identifier
     * @param name nonblank restaurant name
     * @param location non-null restaurant location
     * @param open initial opening state
     * @param minimumOrderValue non-null, nonnegative minimum subtotal
     * @param deliveryRadiusKm finite, nonnegative delivery radius
     * @param menu non-null restaurant menu
     * @throws IllegalArgumentException if required data is missing or invalid
     */
    public Restaurant(UUID id, UUID managerId, String name, GeoLocation location,
                      boolean open, BigDecimal minimumOrderValue, double deliveryRadiusKm, Menu menu) {
        if (id == null || managerId == null) {
            throw new IllegalArgumentException("Restaurant and manager ids must not be null.");
        }
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Restaurant name must not be null or blank.");
        }
        if (location == null || menu == null) {
            throw new IllegalArgumentException("Restaurant location and menu must not be null.");
        }
        if (minimumOrderValue == null || minimumOrderValue.signum() < 0) {
            throw new IllegalArgumentException("Minimum order value must not be null or negative.");
        }
        if (!Double.isFinite(deliveryRadiusKm) || deliveryRadiusKm < 0) {
            throw new IllegalArgumentException("Delivery radius must be finite and nonnegative.");
        }
        this.id = id;
        this.managerId = managerId;
        this.name = name;
        this.location = location;
        this.open = open;
        this.minimumOrderValue = minimumOrderValue;
        this.deliveryRadiusKm = deliveryRadiusKm;
        this.menu = menu;
    }

    /** @return whether the restaurant is currently open */
    public boolean isOpen() {
        return open;
    }

    /** @param open new opening state */
    public void setOpen(boolean open) {
        this.open = open;
    }

    /**
     * Checks whether the destination is within the configured delivery radius,
     * including its boundary, using the existing GeoLocation distance method.
     * Address text validation and minimum-subtotal enforcement belong to delivery policy.
     *
     * @param address non-null address with a non-null location
     * @return whether the distance is at most the configured radius
     * @throws IllegalArgumentException if the address or its location is missing
     */
    public boolean isInDeliveryZone(DeliveryAddress address) {
        if (address == null || address.getLocation() == null) {
            throw new IllegalArgumentException("Delivery address and location must not be null.");
        }
        return location.distanceKmTo(address.getLocation()) <= deliveryRadiusKm;
    }

    /** @return restaurant menu */
    public Menu getMenu() {
        return menu;
    }

    /** @return restaurant identifier */
    public UUID getId() {
        return id;
    }

    /** @return associated manager identifier */
    public UUID getManagerId() {
        return managerId;
    }

    /** @return restaurant location */
    public GeoLocation getLocation() {
        return location;
    }

    /** @return configured minimum subtotal without rounding */
    public BigDecimal getMinimumOrderValue() {
        return minimumOrderValue;
    }
}
