package com.smartfooddelivery.domain.model;

import java.math.BigDecimal;
import java.util.UUID;

public class MenuItem {

    private final UUID id;

    private final String name;

    private BigDecimal price;

    private boolean available;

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

    public boolean isAvailable() {
        return available;
    }

    public BigDecimal getPrice() {
        return price;
    }

    public UUID getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public void setAvailability(boolean available) {
        this.available = available;
    }

    public void changePrice(BigDecimal price) {
        if (price == null || price.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("Menu item price must be a positive amount.");
        }
        this.price = price;
    }
}
