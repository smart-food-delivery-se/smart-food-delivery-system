package com.smartfooddelivery.service;

import com.smartfooddelivery.domain.model.DeliveryAddress;
import com.smartfooddelivery.domain.model.Order;
import com.smartfooddelivery.domain.model.Restaurant;

/**
 * Rejects orders that violate delivery policy: a malformed address, a destination
 * outside the restaurant's delivery zone, or a food subtotal below the restaurant minimum.
 */
public class DeliveryPolicyService {

    /**
     * Validates the order against the restaurant's delivery policy. The checks run in
     * order: address structure, delivery zone, then minimum subtotal.
     *
     * @param order non-null order to validate
     * @param restaurant non-null restaurant that will fulfil the order
     * @throws IllegalArgumentException if an argument is null or the order violates a policy
     */
    public void validate(Order order, Restaurant restaurant) {
        if (order == null || restaurant == null) {
            throw new IllegalArgumentException("Order and restaurant must not be null.");
        }
        DeliveryAddress address = order.getDeliveryAddress();
        if (!address.isStructurallyValid()) {
            throw new IllegalArgumentException("Delivery address is invalid.");
        }
        if (!restaurant.isInDeliveryZone(address)) {
            throw new IllegalArgumentException("Delivery address is outside the restaurant's delivery zone.");
        }
        // Compared on the food subtotal only; BigDecimal.compareTo ignores scale differences.
        if (order.calculateSubtotal().compareTo(restaurant.getMinimumOrderValue()) < 0) {
            throw new IllegalArgumentException("Order subtotal is below the restaurant's minimum order value.");
        }
    }
}
