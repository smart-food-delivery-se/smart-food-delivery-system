package com.smartfooddelivery.domain.model;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/** Restaurant menu with defensive list storage and read-only collection views. */
public class Menu {

    /** Restaurant that owns this menu. */
    private final UUID restaurantId;

    /** Fixed collection of existing menu items; item state remains controlled by MenuItem. */
    private final List<MenuItem> items;

    /**
     * Creates a menu from existing menu items. An empty menu is permitted.
     *
     * @param restaurantId non-null owning restaurant identifier
     * @param items non-null list without null elements, copied defensively
     * @throws IllegalArgumentException if required information is missing
     */
    public Menu(UUID restaurantId, List<MenuItem> items) {
        if (restaurantId == null) {
            throw new IllegalArgumentException("Restaurant id must not be null.");
        }
        if (items == null || items.stream().anyMatch(Objects::isNull)) {
            throw new IllegalArgumentException("Menu items must not be null or contain null.");
        }
        this.restaurantId = restaurantId;
        this.items = List.copyOf(items);
    }

    /**
     * Returns the items currently marked available.
     *
     * @return unmodifiable snapshot of available items
     */
    public List<MenuItem> getAvailableItems() {
        return items.stream().filter(MenuItem::isAvailable).toList();
    }

    /**
     * Finds an item by its identifier, regardless of availability.
     *
     * @param itemId non-null item identifier
     * @return matching item, or empty if absent
     * @throws IllegalArgumentException if the identifier is null
     */
    public Optional<MenuItem> findItem(UUID itemId) {
        if (itemId == null) {
            throw new IllegalArgumentException("Menu item id must not be null.");
        }
        return items.stream().filter(item -> itemId.equals(item.getId())).findFirst();
    }

    /**
     * Returns the menu's items without allowing collection mutation.
     *
     * @return unmodifiable list of menu items
     */
    public List<MenuItem> getItems() {
        return items;
    }
}
