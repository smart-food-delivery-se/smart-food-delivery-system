package com.smartfooddelivery.domain.model;

import java.math.BigDecimal;
import java.util.UUID;

public class Restaurant {
    private final UUID id;
    private final UUID managerId;
    private final String name;
    private final GeoLocation location;
    private boolean open;
    private final BigDecimal minimumOrderValue;
    private final double deliveryRadiusKm;
    private final Menu menu;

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
        if (minimumOrderValue == null || minimumOrderValue.compareTo(BigDecimal.ZERO) < 0) {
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

    public boolean isOpen() {
        return open;
    }

    public void setOpen(boolean open) {
        this.open = open;
    }

    public boolean isInDeliveryZone(DeliveryAddress address) {
        if (address == null || !address.isStructurallyValid()) {
            return false;
        }
        return location.distanceKmTo(address.getLocation()) <= deliveryRadiusKm;
    }

    public Menu getMenu() {
        return menu;
    }

    public UUID getId() {
        return id;
    }

    public UUID getManagerId() {
        return managerId;
    }

    public GeoLocation getLocation() {
        return location;
    }

    public BigDecimal getMinimumOrderValue() {
        return minimumOrderValue;
    }
}
