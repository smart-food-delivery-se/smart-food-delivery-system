package com.smartfooddelivery.domain.model;

import java.util.UUID;

public class MotorcycleDriver extends Driver {
    private final double maxDeliveryKm;

    public MotorcycleDriver(UUID id, String fullName, GeoLocation location, double speedKmh, double maxDeliveryKm) {
        super(id, fullName, location, speedKmh);
        if (!Double.isFinite(maxDeliveryKm) || maxDeliveryKm < 0) {
            throw new IllegalArgumentException("Maximum delivery distance must be finite and nonnegative.");
        }
        this.maxDeliveryKm = maxDeliveryKm;
    }

    @Override
    public boolean supportsDelivery(Order order, double pickupKm, double deliveryKm) {
        return supportsDistanceLimit(order, pickupKm, deliveryKm, maxDeliveryKm);
    }
}
