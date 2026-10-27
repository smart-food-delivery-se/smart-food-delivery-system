package com.smartfooddelivery.domain.model;

import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

public class Menu {
    private final UUID restaurantId;
    private final List<MenuItem> items;

    public Menu(UUID restaurantId, List<MenuItem> items) {
        if (restaurantId == null) {
            throw new IllegalArgumentException("Restaurant id must not be null.");
        }
        if (items == null) {
            throw new IllegalArgumentException("Menu items must not be null.");
        }
        Set<UUID> itemIds = new HashSet<>();
        for (MenuItem item : items) {
            if (item == null) {
                throw new IllegalArgumentException("Menu items must not contain null.");
            }
            if (!itemIds.add(item.getId())) {
                throw new IllegalArgumentException("Menu item ids must be unique within a menu.");
            }
        }
        this.restaurantId = restaurantId;
        this.items = List.copyOf(items);
    }

    public List<MenuItem> getAvailableItems() {
        return items.stream().filter(MenuItem::isAvailable).toList();
    }

    public Optional<MenuItem> findItem(UUID itemId) {
        if (itemId == null) {
            throw new IllegalArgumentException("Menu item id must not be null.");
        }
        return items.stream().filter(item -> item.getId().equals(itemId)).findFirst();
    }

    public List<MenuItem> getItems() {
        return items;
    }
}
