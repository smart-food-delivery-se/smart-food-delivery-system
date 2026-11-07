package com.smartfooddelivery.presentation;

import com.smartfooddelivery.integration.CashPaymentProcessor;
import com.smartfooddelivery.integration.ConsoleNotificationSender;
import com.smartfooddelivery.integration.NotificationSender;
import com.smartfooddelivery.observer.CustomerNotificationObserver;
import com.smartfooddelivery.observer.DriverNotificationObserver;
import com.smartfooddelivery.observer.OrderEventPublisher;
import com.smartfooddelivery.observer.RestaurantNotificationObserver;
import com.smartfooddelivery.repository.DriverRepository;
import com.smartfooddelivery.repository.OrderRepository;
import com.smartfooddelivery.repository.RestaurantRepository;
import com.smartfooddelivery.repository.UserRepository;
import com.smartfooddelivery.repository.memory.InMemoryDriverRepository;
import com.smartfooddelivery.repository.memory.InMemoryOrderRepository;
import com.smartfooddelivery.repository.memory.InMemoryRestaurantRepository;
import com.smartfooddelivery.repository.memory.InMemoryUserRepository;
import com.smartfooddelivery.service.AuthenticationService;
import com.smartfooddelivery.service.CatalogService;
import com.smartfooddelivery.service.DeliveryPolicyService;
import com.smartfooddelivery.service.DriverAssignmentService;
import com.smartfooddelivery.service.OrderService;
import com.smartfooddelivery.service.PaymentService;
import com.smartfooddelivery.service.PricingService;
import com.smartfooddelivery.strategy.delivery.DistanceBasedDeliveryFeeStrategy;
import com.smartfooddelivery.strategy.driver.DriverSelectionStrategy;
import com.smartfooddelivery.strategy.driver.FastestDriverStrategy;
import com.smartfooddelivery.strategy.driver.NearestDriverStrategy;
import com.smartfooddelivery.strategy.pricing.DynamicPricingStrategy;
import com.smartfooddelivery.strategy.pricing.ExpressPricingStrategy;
import com.smartfooddelivery.strategy.pricing.NormalPricingStrategy;

import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Application composition root. Required JVM properties are
 * {@code smartfood.delivery.baseFee}, {@code smartfood.delivery.feePerKm},
 * {@code smartfood.pricing.expressSurcharge} (nonnegative decimals), and
 * {@code smartfood.driver.selection} ({@code nearest} or {@code fastest}).
 * No deployment rates or sample credentials are prescribed by the design.
 */
public final class Main {
    /** Prevents construction of the entry-point utility class. */
    private Main() { }

    /**
     * Configures shared dependencies and runs the console until Exit or EOF.
     * Configuration errors propagate with a property-specific message.
     *
     * @param args unused command-line arguments; configuration uses JVM properties
     */
    public static void main(String[] args) {
        var deliveryFee = new DistanceBasedDeliveryFeeStrategy(
                configuredAmount("smartfood.delivery.baseFee"), configuredAmount("smartfood.delivery.feePerKm"));
        Map<String, DynamicPricingStrategy> pricingChoices = new LinkedHashMap<>();
        pricingChoices.put("Normal", new NormalPricingStrategy());
        pricingChoices.put("Express", new ExpressPricingStrategy(configuredAmount("smartfood.pricing.expressSurcharge")));
        DriverSelectionStrategy selection = switch (requiredProperty("smartfood.driver.selection")) {
            case "nearest" -> new NearestDriverStrategy();
            case "fastest" -> new FastestDriverStrategy();
            default -> throw new IllegalArgumentException("smartfood.driver.selection must be nearest or fastest.");
        };

        UserRepository users = new InMemoryUserRepository();
        RestaurantRepository restaurants = new InMemoryRestaurantRepository();
        OrderRepository orders = new InMemoryOrderRepository();
        DriverRepository drivers = new InMemoryDriverRepository();
        Clock clock = Clock.systemUTC();
        NotificationSender sender = new ConsoleNotificationSender();
        OrderEventPublisher events = new OrderEventPublisher();
        events.register(new CustomerNotificationObserver(sender));
        events.register(new RestaurantNotificationObserver(sender, restaurants));
        events.register(new DriverNotificationObserver(sender));

        var authentication = new AuthenticationService(users);
        var catalog = new CatalogService(restaurants);
        var pricing = new PricingService(deliveryFee, clock);
        var orderService = new OrderService(users, restaurants, orders,
                new DeliveryPolicyService(), pricing, events, clock);
        var payments = new PaymentService(orders, new CashPaymentProcessor());
        var assignment = new DriverAssignmentService(orders, drivers, restaurants, selection, events);
        new ConsoleApplication(authentication, catalog, orderService, assignment, payments, restaurants,
                clock, pricingChoices, new InputStreamReader(System.in, StandardCharsets.UTF_8),
                new PrintWriter(System.out, true, StandardCharsets.UTF_8)).run();
    }

    /** Reads a required deployment value without exposing its contents in errors. */
    private static String requiredProperty(String name) {
        String value = System.getProperty(name);
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("Missing required JVM property: " + name);
        }
        return value;
    }

    /** Validates monetary configuration without introducing rates or rounding rules. */
    private static BigDecimal configuredAmount(String name) {
        BigDecimal amount;
        try {
            amount = new BigDecimal(requiredProperty(name));
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException(name + " must be a nonnegative decimal.");
        }
        if (amount.signum() < 0) {
            throw new IllegalArgumentException(name + " must be a nonnegative decimal.");
        }
        return amount;
    }
}
