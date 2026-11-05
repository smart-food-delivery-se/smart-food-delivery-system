package com.smartfooddelivery.domain.model;

import java.util.UUID;

public class ElectricVehicleDriver extends Driver {
    private final double remainingRangeKm;

    public ElectricVehicleDriver(UUID id, String fullName, GeoLocation location, double speedKmh,
                                 double remainingRangeKm) {
        super(id, fullName, location, speedKmh);
        if (!Double.isFinite(remainingRangeKm) || remainingRangeKm < 0) {
            throw new IllegalArgumentException("Remaining range must be finite and nonnegative.");
        }
        this.remainingRangeKm = remainingRangeKm;
    }

    @Override
    public boolean supportsDelivery(Order order, double pickupKm, double deliveryKm) {
        supportsDistanceLimit(order, pickupKm, deliveryKm, Double.MAX_VALUE);
        return pickupKm + deliveryKm <= remainingRangeKm;
    }

    public double getRemainingRangeKm() {
        return remainingRangeKm;
    }
}
