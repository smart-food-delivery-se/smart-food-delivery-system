package com.smartfooddelivery.domain.model;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * An ordered line item captured at order placement time. The item name and
 * unit price are snapshots so later menu changes do not alter past orders.
 */
public class OrderItem {

    /** Identifier of the menu item this line was ordered from. */
    private final UUID menuItemId;

    /** Menu item name at the time of ordering, preserved as supplied. */
    private final String itemNameSnapshot;

    /** Authoritative unit price at the time of ordering. */
    private final BigDecimal unitPriceSnapshot;

    /** Number of units ordered. */
    private final int quantity;

    /**
     * Creates an order line item with a price and name snapshot.
     *
     * @param menuItemId non-null identifier of the ordered menu item
     * @param itemNameSnapshot nonblank menu item name at order time
     * @param unitPriceSnapshot positive unit price at order time
     * @param quantity positive number of units ordered
     * @throws IllegalArgumentException if any argument is missing or out of range
     */
    public OrderItem(UUID menuItemId, String itemNameSnapshot, BigDecimal unitPriceSnapshot, int quantity) {
        if (menuItemId == null) {
            throw new IllegalArgumentException("Menu item id must not be null.");
        }
        if (itemNameSnapshot == null || itemNameSnapshot.isBlank()) {
            throw new IllegalArgumentException("Item name snapshot must not be null or blank.");
        }
        if (unitPriceSnapshot == null || unitPriceSnapshot.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("Unit price snapshot must be a positive amount.");
        }
        if (quantity <= 0) {
            throw new IllegalArgumentException("Quantity must be positive.");
        }
        this.menuItemId = menuItemId;
        this.itemNameSnapshot = itemNameSnapshot;
        this.unitPriceSnapshot = unitPriceSnapshot;
        this.quantity = quantity;
    }

    /**
     * Returns the identifier of the ordered menu item.
     *
     * @return menu item id
     */
    public UUID getMenuItemId() {
        return menuItemId;
    }

    /**
     * Returns the number of units ordered.
     *
     * @return quantity
     */
    public int getQuantity() {
        return quantity;
    }

    /**
     * Returns the unit price captured at order time.
     *
     * @return unit price snapshot
     */
    public BigDecimal getUnitPriceSnapshot() {
        return unitPriceSnapshot;
    }

    /**
     * Returns this line's total, computed from the price snapshot and quantity.
     *
     * @return unit price snapshot multiplied by quantity
     */
    public BigDecimal getLineTotal() {
        return unitPriceSnapshot.multiply(BigDecimal.valueOf(quantity));
    }
}
