package com.smartfooddelivery.domain.model;

import com.smartfooddelivery.domain.enums.DriverStatus;
import java.util.UUID;

public abstract class Driver {
    private final UUID id;
    private final String fullName;
    private GeoLocation currentLocation;
    private DriverStatus status;
    private final double averageSpeedKmh;

    protected Driver(UUID id, String fullName, GeoLocation currentLocation, double averageSpeedKmh) {
        if (id == null) {
            throw new IllegalArgumentException("Driver id must not be null.");
        }
        if (fullName == null || fullName.isBlank()) {
            throw new IllegalArgumentException("Driver name must not be null or blank.");
        }
        if (currentLocation == null) {
            throw new IllegalArgumentException("Driver location must not be null.");
        }
        if (!Double.isFinite(averageSpeedKmh) || averageSpeedKmh <= 0) {
            throw new IllegalArgumentException("Average speed must be finite and positive.");
        }
        this.id = id;
        this.fullName = fullName;
        this.currentLocation = currentLocation;
        this.averageSpeedKmh = averageSpeedKmh;
        this.status = DriverStatus.AVAILABLE;
    }

    public UUID getId() {
        return id;
    }

    public GeoLocation getCurrentLocation() {
        return currentLocation;
    }

    public DriverStatus getStatus() {
        return status;
    }

    public boolean isAvailable() {
        return status == DriverStatus.AVAILABLE;
    }

    public double getAverageSpeedKmh() {
        return averageSpeedKmh;
    }

    public void markBusy() {
        status = DriverStatus.BUSY;
    }

    public void markAvailable() {
        status = DriverStatus.AVAILABLE;
    }

    public void updateLocation(GeoLocation location) {
        if (location == null) {
            throw new IllegalArgumentException("Driver location must not be null.");
        }
        currentLocation = location;
    }

    public abstract boolean supportsDelivery(Order order, double pickupKm, double deliveryKm);

    protected final boolean supportsDistanceLimit(Order order, double pickupKm, double deliveryKm,
                                                 double maxDeliveryKm) {
        if (order == null) {
            throw new IllegalArgumentException("Order must not be null.");
        }
        if (!Double.isFinite(pickupKm) || pickupKm < 0) {
            throw new IllegalArgumentException("Pickup distance must be finite and nonnegative.");
        }
        if (!Double.isFinite(deliveryKm) || deliveryKm < 0) {
            throw new IllegalArgumentException("Delivery distance must be finite and nonnegative.");
        }
        return deliveryKm <= maxDeliveryKm;
    }
}
