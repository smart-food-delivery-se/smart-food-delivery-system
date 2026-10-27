package com.smartfooddelivery.domain.model;

import java.math.BigDecimal;
import java.util.UUID;

/** A single menu item with a positive price and controlled availability. */
public class MenuItem {

    /** Stable identifier supplied by the catalog. */
    private final UUID id;

    /** Nonblank display name, preserved as supplied. */
    private final String name;

    /** Current positive price, without currency conversion or rounding. */
    private BigDecimal price;

    /** Whether the item can currently be ordered. */
    private boolean available;

    /**
     * Creates a menu item with the approved domain constructor.
     *
     * @param id non-null item identifier
     * @param name non-null, nonblank item name
     * @param price strictly positive price
     * @param available initial availability
     * @throws IllegalArgumentException if an argument violates an invariant
     */
    public MenuItem(UUID id, String name, BigDecimal price, boolean available) {
        if (id == null) {
            throw new IllegalArgumentException("Menu item id must not be null.");
        }
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Menu item name must not be null or blank.");
        }
        this.id = id;
        this.name = name;
        changePrice(price);
        this.available = available;
    }

    /** @return whether this item is currently available */
    public boolean isAvailable() {
        return available;
    }

    /** @return the current immutable decimal price */
    public BigDecimal getPrice() {
        return price;
    }

    /** @return the stable item identifier */
    public UUID getId() {
        return id;
    }

    /** @return the item name as originally supplied */
    public String getName() {
        return name;
    }

    /**
     * Changes availability without modifying identity or price.
     * @param available new availability
     */
    public void setAvailability(boolean available) {
        this.available = available;
    }

    /**
     * Replaces the price only after validating it, preserving the previous
     * price when validation fails. No scale or currency policy is imposed here.
     *
     * @param price strictly positive new price
     * @throws IllegalArgumentException if the price is null, zero, or negative
     */
    public void changePrice(BigDecimal price) {
        if (price == null || price.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("Menu item price must be a positive amount.");
        }
        this.price = price;
    }
}
