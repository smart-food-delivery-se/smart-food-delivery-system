package com.smartfooddelivery.domain.model;

import java.util.UUID;

public class CarDriver extends Driver {
    private final int maxItemsPerOrder;

    public CarDriver(UUID id, String fullName, GeoLocation location, double speedKmh,
                     int maxItemsPerOrder) {
        super(id, fullName, location, speedKmh);
        if (maxItemsPerOrder <= 0) {
            throw new IllegalArgumentException("Maximum items per order must be positive.");
        }
        this.maxItemsPerOrder = maxItemsPerOrder;
    }

    @Override
    public boolean supportsDelivery(Order order, double pickupKm, double deliveryKm) {
        supportsDistanceLimit(order, pickupKm, deliveryKm, Double.MAX_VALUE);
        long totalQuantity = 0;
        for (OrderItem item : order.getItems()) {
            totalQuantity += item.getQuantity();
            if (totalQuantity > maxItemsPerOrder) {
                return false;
            }
        }
        return true;
    }
}
