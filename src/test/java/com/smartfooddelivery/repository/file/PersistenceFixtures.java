package com.smartfooddelivery.repository.file;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartfooddelivery.domain.enums.OrderStatus;
import com.smartfooddelivery.domain.model.CarDriver;
import com.smartfooddelivery.domain.model.Customer;
import com.smartfooddelivery.domain.model.DeliveryAddress;
import com.smartfooddelivery.domain.model.GeoLocation;
import com.smartfooddelivery.domain.model.Manager;
import com.smartfooddelivery.domain.model.Menu;
import com.smartfooddelivery.domain.model.MenuItem;
import com.smartfooddelivery.domain.model.Order;
import com.smartfooddelivery.domain.model.OrderItem;
import com.smartfooddelivery.domain.model.Restaurant;
import com.smartfooddelivery.domain.model.StandardOrder;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

/** Real, deterministic domain data shared only by file-persistence tests. */
final class PersistenceFixtures {
    static final UUID MANAGER = id(1), CUSTOMER = id(2), RESTAURANT = id(3), DRIVER = id(4), ITEM = id(5), ORDER = id(6);
    static final Instant CREATED = Instant.parse("2020-01-01T12:00:00Z");
    static final Clock CLOCK = Clock.fixed(CREATED, ZoneOffset.UTC);
    static final GeoLocation LOCATION = new GeoLocation(31, 35);
    static final String HASH = "pbkdf2-sha256$600000$AAECAwQFBgcICQoLDA0ODw$"
            + "MqveIaQM7TaSspiZyG3r3aNZhwr6IYV9GJ97Rwo68EM";
    static final String PASSWORD = "T01 sample password";
    private PersistenceFixtures() { }

    record Repositories(FileUserRepository users, FileDriverRepository drivers,
                        FileRestaurantRepository restaurants, FileOrderRepository orders) { }

    static Repositories open(Path directory) {
        var users = new FileUserRepository(directory);
        var drivers = new FileDriverRepository(directory);
        var restaurants = new FileRestaurantRepository(directory, users);
        return new Repositories(users, drivers, restaurants, new FileOrderRepository(directory, users, restaurants, drivers));
    }

    static Repositories seed(Path directory) {
        var repositories = open(directory);
        repositories.users().save(manager(MANAGER));
        repositories.users().save(customer(CUSTOMER, "Customer"));
        repositories.drivers().save(driver(DRIVER));
        repositories.restaurants().save(restaurant(RESTAURANT, "Restaurant", true));
        return repositories;
    }

    static UUID id(long value) { return new UUID(0, value); }
    static Manager manager(UUID id) { return new Manager(id, "Manager", "manager" + id + "@example.test", HASH); }
    static Customer customer(UUID id, String name) { return new Customer(id, name, "customer" + id + "@example.test", HASH, "123"); }
    static CarDriver driver(UUID id) { return new CarDriver(id, "Driver", LOCATION, 30, 10); }
    static Restaurant restaurant(UUID id, String name, boolean open) {
        return new Restaurant(id, MANAGER, name, LOCATION, open, new BigDecimal("1.00"), 10,
                new Menu(id, List.of(new MenuItem(ITEM, "Meal", new BigDecimal("12.3450"), true))));
    }
    static List<OrderItem> items() { return List.of(new OrderItem(ITEM, "Historical Meal", new BigDecimal("12.3450"), 2)); }
    static DeliveryAddress address() { return new DeliveryAddress("Test Street", "Test City", "Floor 2", LOCATION); }
    static Order order(UUID id) { return new StandardOrder(id, CUSTOMER, RESTAURANT, items(), address(), CREATED); }
    static void advance(Order order, OrderStatus target) {
        if (target == OrderStatus.CANCELLED) { order.cancel(); return; }
        for (OrderStatus status : List.of(OrderStatus.CONFIRMED, OrderStatus.PREPARING, OrderStatus.READY,
                OrderStatus.OUT_FOR_DELIVERY, OrderStatus.DELIVERED)) {
            if (order.getStatus() == target) return;
            if (status == OrderStatus.OUT_FOR_DELIVERY) order.assignDriver(DRIVER);
            order.transitionTo(status);
        }
    }
    static JsonNode json(Path file) throws IOException { return new ObjectMapper().readTree(file.toFile()); }
}
