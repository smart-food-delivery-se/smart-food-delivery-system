package com.smartfooddelivery.presentation;

import com.smartfooddelivery.domain.model.BicycleDriver;
import com.smartfooddelivery.domain.model.CarDriver;
import com.smartfooddelivery.domain.model.Customer;
import com.smartfooddelivery.domain.model.Driver;
import com.smartfooddelivery.domain.model.ElectricVehicleDriver;
import com.smartfooddelivery.domain.model.GeoLocation;
import com.smartfooddelivery.domain.model.Manager;
import com.smartfooddelivery.domain.model.Menu;
import com.smartfooddelivery.domain.model.MenuItem;
import com.smartfooddelivery.domain.model.MotorcycleDriver;
import com.smartfooddelivery.domain.model.Restaurant;
import com.smartfooddelivery.domain.model.User;
import com.smartfooddelivery.repository.DriverRepository;
import com.smartfooddelivery.repository.RestaurantRepository;
import com.smartfooddelivery.repository.UserRepository;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Function;

/** Optional fictional fixtures; never updates existing records or publishes order events. */
final class DemoDataInitializer {
    private DemoDataInitializer() { }

    /**
     * Prepares missing entities before writing, so missing credentials or identity conflicts
     * cause no writes. Repository failures propagate; a later run resumes missing records.
     * Numeric values here are demo fixture choices, not production business policies.
     */
    static void initialize(UserRepository users, RestaurantRepository restaurants,
                           DriverRepository drivers, Function<String, String> environment) {
        var missingUsers = new ArrayList<User>();
        prepareUser(users, "manager", "manager@demo.example", Manager.class,
                "SMARTFOOD_DEMO_MANAGER_PASSWORD", environment, missingUsers);
        prepareUser(users, "customer", "customer@demo.example", Customer.class,
                "SMARTFOOD_DEMO_CUSTOMER_PASSWORD", environment, missingUsers);

        List<Restaurant> sampleRestaurants = List.of(
                restaurant("olive", "Olive Courtyard Kitchen", new GeoLocation(31.5326, 35.0998),
                        List.of(item("olive", "Falafel Plate", "18.00"),
                                item("olive", "Grilled Chicken Bowl", "32.00"),
                                item("olive", "Garden Salad", "16.00"))),
                restaurant("stone", "Stone Oven Table", new GeoLocation(31.5350, 35.1030),
                        List.of(item("stone", "Margherita Pizza", "28.00"),
                                item("stone", "Roasted Vegetable Flatbread", "24.00"),
                                item("stone", "Lentil Soup", "14.00"))));
        var pickup = new GeoLocation(31.5330, 35.1000);
        List<Driver> sampleDrivers = List.of(
                new BicycleDriver(id("bicycle"), "Demo Bicycle Courier", pickup, 15, 5),
                new MotorcycleDriver(id("motorcycle"), "Demo Motorcycle Courier", pickup, 35, 15),
                new CarDriver(id("car"), "Demo Car Courier", pickup, 30, 20),
                new ElectricVehicleDriver(id("electric"), "Demo Electric Courier", pickup, 30, 80));

        missingUsers.forEach(users::save);
        for (Restaurant restaurant : sampleRestaurants) {
            if (restaurants.findById(restaurant.getId()).isEmpty()) restaurants.save(restaurant);
        }
        for (Driver driver : sampleDrivers) {
            if (drivers.findById(driver.getId()).isEmpty()) drivers.save(driver);
        }
    }

    private static void prepareUser(UserRepository users, String key, String email, Class<? extends User> type,
                                    String passwordVariable, Function<String, String> environment,
                                    List<User> missingUsers) {
        UUID userId = id(key);
        var byId = users.findById(userId);
        var byEmail = users.findByEmail(email);
        if (byId.isPresent()) {
            User existing = byId.get();
            if (!type.isInstance(existing) || !email.equals(existing.getEmail())
                    || byEmail.isEmpty() || !userId.equals(byEmail.get().getId())) {
                throw new IllegalStateException("Demo account identity conflict for " + email + "; no demo records written.");
            }
            return;
        }
        if (byEmail.isPresent()) {
            throw new IllegalStateException("Demo email already belongs to another account: " + email + "; no demo records written.");
        }
        String password = environment.apply(passwordVariable);
        if (password == null || password.isBlank()) {
            throw new IllegalArgumentException("Missing nonblank environment variable: " + passwordVariable
                    + "; no demo records written.");
        }
        String hash = User.hashPassword(password);
        missingUsers.add(type == Manager.class
                ? new Manager(userId, "Demo Restaurant Manager", email, hash)
                : new Customer(userId, "Demo Customer", email, hash, "+1-202-555-0142"));
    }

    private static Restaurant restaurant(String key, String name, GeoLocation location, List<MenuItem> items) {
        UUID restaurantId = id(key);
        return new Restaurant(restaurantId, id("manager"), name, location, true,
                new BigDecimal("10.00"), 8, new Menu(restaurantId, items));
    }

    private static MenuItem item(String restaurant, String name, String price) {
        return new MenuItem(id(restaurant + "/" + name), name, new BigDecimal(price), true);
    }

    /** Fixed namespace and keys must remain stable across releases and partial retries. */
    private static UUID id(String key) {
        return UUID.nameUUIDFromBytes(("smartfood/demo/v1/" + key).getBytes(StandardCharsets.UTF_8));
    }
}
