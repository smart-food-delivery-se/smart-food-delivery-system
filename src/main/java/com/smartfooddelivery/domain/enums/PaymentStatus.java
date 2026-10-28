package com.smartfooddelivery.domain.enums;

/**
 * Payment states. Transition rules are owned by {@code Payment}.
 */
public enum PaymentStatus {
    PENDING,
    PAID,
    FAILED
}
