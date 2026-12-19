package com.smartfooddelivery.presentation;

import com.smartfooddelivery.domain.enums.OrderStatus;
import com.smartfooddelivery.domain.model.Customer;
import com.smartfooddelivery.domain.model.DeliveryAddress;
import com.smartfooddelivery.domain.model.ExpressOrder;
import com.smartfooddelivery.domain.model.GeoLocation;
import com.smartfooddelivery.domain.model.Manager;
import com.smartfooddelivery.domain.model.MenuItem;
import com.smartfooddelivery.domain.model.Order;
import com.smartfooddelivery.domain.model.OrderItem;
import com.smartfooddelivery.domain.model.Restaurant;
import com.smartfooddelivery.domain.model.ScheduledOrder;
import com.smartfooddelivery.domain.model.StandardOrder;
import com.smartfooddelivery.domain.model.User;
import com.smartfooddelivery.repository.RestaurantRepository;
import com.smartfooddelivery.service.AuthenticationService;
import com.smartfooddelivery.service.CatalogService;
import com.smartfooddelivery.service.DriverAssignmentService;
import com.smartfooddelivery.service.OrderService;
import com.smartfooddelivery.service.PaymentService;
import com.smartfooddelivery.strategy.pricing.DynamicPricingStrategy;

import java.io.PrintWriter;
import java.time.Clock;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Scanner;
import java.util.UUID;

/**
 * Console navigation with customer ownership and restaurant-manager checks.
 * Services retain all lifecycle, pricing, payment, assignment, and event behavior.
 * Authorization here does not secure direct callers of the underlying services.
 * Input and output are borrowed; run does not close caller-owned streams.
 */
public final class ConsoleApplication {
    private final AuthenticationService authentication;
    private final CatalogService catalog;
    private final OrderService orders;
    private final DriverAssignmentService driverAssignment;
    private final PaymentService payments;
    private final RestaurantRepository restaurants;
    private final Clock clock;
    private final Map<String, DynamicPricingStrategy> pricingStrategies;
    private final Scanner input;
    private final PrintWriter output;
    private User session;
    private boolean running;

    /**
     * Creates a console using shared services and the restaurant lookup needed
     * for manager authorization, including restaurants that are currently closed.
     * Pricing choices have caller-supplied labels and configuration; no rates or
     * strategy instances are created here. All arguments and strategy entries
     * must be non-null, and the strategy map and labels must be nonempty.
     */
    public ConsoleApplication(AuthenticationService authentication, CatalogService catalog,
                              OrderService orders, DriverAssignmentService driverAssignment,
                              PaymentService payments, RestaurantRepository restaurants,
                              Clock clock, Map<String, DynamicPricingStrategy> pricingStrategies,
                              Readable input, PrintWriter output) {
        if (authentication == null || catalog == null || orders == null || driverAssignment == null
                || payments == null || restaurants == null || clock == null || input == null
                || output == null || pricingStrategies == null || pricingStrategies.isEmpty()) {
            throw new IllegalArgumentException("Console dependencies and pricing choices are required.");
        }
        pricingStrategies.forEach((label, strategy) -> {
            if (label == null || label.isBlank() || strategy == null) {
                throw new IllegalArgumentException("Pricing choices require a label and strategy.");
            }
        });
        this.authentication = authentication;
        this.catalog = catalog;
        this.orders = orders;
        this.driverAssignment = driverAssignment;
        this.payments = payments;
        this.restaurants = restaurants;
        this.clock = clock;
        this.pricingStrategies = Collections.unmodifiableMap(new LinkedHashMap<>(pricingStrategies));
        this.input = new Scanner(input);
        this.output = output;
    }

    /** Runs until Exit or end of input; expected operation errors return to the menu. */
    public void run() {
        running = true;
        session = null;
        output.println("Smart Food Delivery — enter /back at any prompt to return.");
        try {
            while (running) {
                printMenu();
                String choice = read("Choice");
                if (choice == null) {
                    continue;
                }
                try {
                    handleChoice(choice);
                } catch (DateTimeParseException exception) {
                    output.println("Enter a valid instant, for example 2026-12-01T12:00:00Z.");
                } catch (IllegalArgumentException | NoSuchElementException exception) {
                    output.println("Unable to complete operation: " + exception.getMessage());
                } catch (IllegalStateException exception) {
                    // Domain/services use this type for rejected lifecycle and use-case operations.
                    output.println("Operation rejected: " + exception.getMessage());
                }
            }
        } finally {
            session = null;
            output.println("Goodbye.");
            output.flush();
        }
    }

    private void printMenu() {
        output.println();
        output.println("1 Restaurants | 2 Restaurant menu | 0 Exit");
        if (session == null) {
            output.println("3 Login");
        } else if (session instanceof Customer) {
            output.println("3 Logout | 4 Place order | 5 View own order by ID | 6 Cancel own order | 7 Cash payment request");
        } else if (session instanceof Manager) {
            output.println("3 Logout | 5 View restaurant order by ID | 6 Change status | 7 Assign driver");
        }
    }

    private void handleChoice(String choice) {
        switch (choice) {
            case "0" -> running = false;
            case "1" -> showRestaurants();
            case "2" -> showMenu();
            case "3" -> {
                if (session == null) {
                    login();
                } else {
                    session = null;
                    output.println("Logged out.");
                }
            }
            default -> {
                if (session instanceof Customer customer) {
                    customerAction(choice, customer);
                } else if (session instanceof Manager manager) {
                    managerAction(choice, manager);
                } else {
                    output.println("Invalid option.".concat(" Login is required for order operations."));
                }
            }
        }
    }

    private void login() {
        String email = read("Email");
        if (email == null) return;
        String password = read("Password");
        if (password == null) return;
        User authenticated = authentication.login(email, password);
        if (!(authenticated instanceof Customer) && !(authenticated instanceof Manager)) {
            output.println("This account type has no console menu.");
            return;
        }
        session = authenticated;
        output.println("Logged in as " + session.getFullName() + ".");
    }

    private void showRestaurants() {
        List<Restaurant> available = catalog.getOpenRestaurants();
        if (available.isEmpty() == true) output.println("No open restaurants.");
        // Restaurant has no public name accessor in the current domain contract.
        available.forEach(restaurant -> output.println("Restaurant " + restaurant.getId()));
    }

    private void showMenu() {
        String id = read("Restaurant ID");
        if (id == null) return;
        displayItems(catalog.getAvailableMenuItems(UUID.fromString(id)));
    }

    private void displayItems(List<MenuItem> items) {
        if (items.isEmpty()) output.println("No available menu items.");
        items.forEach(item -> output.println(item.getId() + " | " + item.getName() + " | " + item.getPrice()));
    }

    private void customerAction(String choice, Customer customer) {
        if (choice.equals("4")) {
            placeOrder(customer);
            return;
        }
        if (!List.of("5", "6", "7").contains(choice)) {
            output.println("Invalid option.");
            return;
        }
        Order order = readAuthorizedOrder(customer);
        if (order == null) return;
        switch (choice) {
            case "5" -> displayOrder(order);
            case "6" -> {
                orders.cancelOrder(order.getId());
                output.println("Order cancelled.");
            }
            case "7" -> output.println("Cash payment request: " + payments.processCash(order.getId()).getStatus());
            default -> throw new IllegalStateException("Unexpected customer action.");
        }
    }

    private void managerAction(String choice, Manager manager) {
        if (!List.of("5", "6", "7").contains(choice)) {
            output.println("Invalid option.");
            return;
        }
        Order order = readAuthorizedOrder(manager);
        if (order == null) return;
        switch (choice) {
            case "5" -> displayOrder(order);
            case "6" -> {
                output.println("Statuses: CONFIRMED, PREPARING, READY, OUT_FOR_DELIVERY, DELIVERED");
                String next = read("New status");
                if (next == null) return;
                orders.changeStatus(order.getId(), OrderStatus.valueOf(next));
                output.println("Order status updated.");
            }
            case "7" -> output.println("Assigned driver " + driverAssignment.assignDriver(order.getId()).getId());
            default -> throw new IllegalStateException("Unexpected manager action.");
        }
    }

    private Order readAuthorizedOrder(User user) {
        String id = read("Order ID");
        if (id == null) return null;
        Order order = orders.getOrder(UUID.fromString(id));
        boolean authorized = user instanceof Customer && user.getId().equals(order.getCustomerId());
        if (user instanceof Manager) {
            authorized = restaurants.findById(order.getRestaurantId())
                    .filter(restaurant -> order.getRestaurantId().equals(restaurant.getId()))
                    .filter(restaurant -> user.getId().equals(restaurant.getManagerId())).isPresent();
        }
        if (!authorized) {
            output.println("You do not have access to this order.");
            return null;
        }
        return order;
    }

    private void placeOrder(Customer customer) {
        showRestaurants();
        String restaurantInput = read("Restaurant ID");
        if (restaurantInput == null) return;
        UUID restaurantId = UUID.fromString(restaurantInput);
        List<MenuItem> menu = catalog.getAvailableMenuItems(restaurantId);
        displayItems(menu);
        if (menu.isEmpty()) return;
        List<OrderItem> items = collectItems(menu);
        if (items.isEmpty()) return;
        String type = read("Order type: 1 Standard, 2 Express, 3 Scheduled");
        if (type == null) return;
        List<String> addressFields = readFields("Street", "City", "Delivery details (optional)", "Latitude", "Longitude");
        if (addressFields.isEmpty()) return;
        DeliveryAddress address = new DeliveryAddress(addressFields.get(0), addressFields.get(1), addressFields.get(2),
                new GeoLocation(Double.parseDouble(addressFields.get(3)), Double.parseDouble(addressFields.get(4))));
        UUID id = UUID.randomUUID();
        Instant createdAt = clock.instant();
        Order draft;
        switch (type) {
            case "1" -> draft = new StandardOrder(id, customer.getId(), restaurantId, items, address, createdAt);
            case "2" -> draft = new ExpressOrder(id, customer.getId(), restaurantId, items, address, createdAt);
            case "3" -> {
                String scheduled = read("Scheduled instant (ISO-8601 with offset, e.g. 2026-12-01T12:00:00Z)");
                if (scheduled == null) return;
                draft = new ScheduledOrder(id, customer.getId(), restaurantId, items, address, createdAt, Instant.parse(scheduled));
            }
            default -> {
                output.println("Invalid order type.");
                return;
            }
        }
        List<Map.Entry<String, DynamicPricingStrategy>> choices = pricingStrategies.entrySet().stream()
                .filter(entry -> entry.getValue().supports(draft)).toList();
        if (choices.isEmpty()) {
            output.println("No pricing strategy is configured for this order type.");
            return;
        }
        for (int index = 0; index < choices.size(); index++) {
            output.println((index + 1) + " " + choices.get(index).getKey());
        }
        String selection = read("Pricing choice");
        if (selection == null) return;
        int index = Integer.parseInt(selection) - 1;
        if (index < 0 || index >= choices.size()) {
            output.println("Invalid pricing choice.");
            return;
        }
        displayOrder(orders.placeOrder(draft, choices.get(index).getValue()));
    }

    private List<OrderItem> collectItems(List<MenuItem> menu) {
        List<OrderItem> items = new ArrayList<>();
        while (running) {
            String id = read("Menu item ID (done to finish)");
            if (id == null) return List.of();
            if (id.equals("done")) return items;
            UUID itemId = UUID.fromString(id);
            MenuItem item = menu.stream().filter(candidate -> itemId.equals(candidate.getId())).findFirst()
                    .orElseThrow(() -> new IllegalArgumentException("Choose an item from the displayed menu."));
            String quantity = read("Quantity");
            if (quantity == null) return List.of();
            items.add(new OrderItem(item.getId(), item.getName(), item.getPrice(), Integer.parseInt(quantity)));
        }
        return List.of();
    }

    private List<String> readFields(String... labels) {
        List<String> values = new ArrayList<>();
        for (String label : labels) {
            String value = read(label);
            if (value == null) return List.of();
            values.add(value);
        }
        return values;
    }

    private void displayOrder(Order order) {
        output.println("Order " + order.getId() + " | Restaurant " + order.getRestaurantId() + " | " + order.getStatus());
        order.getItems().forEach(item -> output.println(item.getMenuItemId() + " | quantity " + item.getQuantity()
                + " | unit price " + item.getUnitPriceSnapshot() + " | line total " + item.getLineTotal()));
        order.getAssignedDriverId().ifPresent(id -> output.println("Driver " + id));
        order.getPriceBreakdown().ifPresent(price -> output.println("Subtotal " + price.getSubtotal()
                + " | Delivery " + price.getDeliveryFee() + " | Surcharge " + price.getSurcharge()
                + " | Discount " + price.getDiscount() + " | Total " + price.getTotal()));
        order.getPayment().ifPresent(payment -> output.println("Payment " + payment.getStatus()));
    }

    /** Null means the current interaction was cancelled, or input ended. */
    private String read(String prompt) {
        output.print(prompt + ": ");
        output.flush();
        if (!input.hasNextLine()) {
            if (input.ioException() != null) {
                throw new IllegalStateException("Console input failed.", input.ioException());
            }
            running = false;
            return null;
        }
        String line = input.nextLine();
        return line.equals("/back") ? null : line;
    }
}
