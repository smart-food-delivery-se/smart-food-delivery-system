package com.smartfooddelivery.domain.enums;

/**
 * Lifecycle states of an order. Transition rules are owned by {@code Order},
 * not by this enum.
 */
public enum OrderStatus {
    PENDING,
    CONFIRMED,
    PREPARING,
    READY,
    OUT_FOR_DELIVERY,
    DELIVERED,
    CANCELLED
}
