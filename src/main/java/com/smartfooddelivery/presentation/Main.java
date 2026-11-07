package com.smartfooddelivery.presentation;

import com.smartfooddelivery.integration.CashPaymentProcessor;
import com.smartfooddelivery.integration.ConsoleNotificationSender;
import com.smartfooddelivery.integration.EmailNotificationSender;
import com.smartfooddelivery.integration.EmailService;
import com.smartfooddelivery.integration.NotificationSender;
import com.smartfooddelivery.observer.CustomerNotificationObserver;
import com.smartfooddelivery.observer.DriverNotificationObserver;
import com.smartfooddelivery.observer.OrderEventPublisher;
import com.smartfooddelivery.observer.RestaurantNotificationObserver;
import com.smartfooddelivery.repository.DriverRepository;
import com.smartfooddelivery.repository.OrderRepository;
import com.smartfooddelivery.repository.RestaurantRepository;
import com.smartfooddelivery.repository.UserRepository;
import com.smartfooddelivery.repository.file.FileDriverRepository;
import com.smartfooddelivery.repository.file.FileOrderRepository;
import com.smartfooddelivery.repository.file.FileRestaurantRepository;
import com.smartfooddelivery.repository.file.FileUserRepository;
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
import io.github.cdimascio.dotenv.Dotenv;
import io.github.cdimascio.dotenv.DotenvException;

import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Clock;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Application composition root. Required JVM properties are
 * {@code smartfood.delivery.baseFee}, {@code smartfood.delivery.feePerKm},
 * {@code smartfood.pricing.expressSurcharge} (nonnegative decimals), and
 * {@code smartfood.driver.selection} ({@code nearest} or {@code fastest}).
 * Data loads from {@code smartfood.data.directory}, defaulting to {@code data}.
 * Optional {@code smartfood.demo.seed=true} adds missing demo fixtures using
 * locally configured demo passwords in environment variables or .env; see docs/DEMO_DATA.md.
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

        Path dataDirectory = Path.of(System.getProperty("smartfood.data.directory", "data"));
        UserRepository users = new FileUserRepository(dataDirectory);
        DriverRepository drivers = new FileDriverRepository(dataDirectory);
        RestaurantRepository restaurants = new FileRestaurantRepository(dataDirectory, users);
        OrderRepository orders = new FileOrderRepository(dataDirectory, users, restaurants, drivers);
        if (Boolean.getBoolean("smartfood.demo.seed")) {
            DemoDataInitializer.initialize(users, restaurants, drivers, demoConfiguration()::get);
            System.out.println("Demo initialization complete; existing records preserved.");
        }
        Clock clock = Clock.systemUTC();
        NotificationSender sender = new ConsoleNotificationSender();
        OrderEventPublisher events = new OrderEventPublisher();
        events.register(new CustomerNotificationObserver(sender));
        events.register(new RestaurantNotificationObserver(sender, restaurants));
        events.register(new DriverNotificationObserver(sender));
        registerCustomerEmail(events, users);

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

    /** Loads local demo credentials; process environment takes precedence over .env. */
    private static Dotenv demoConfiguration() {
        try {
            return Dotenv.configure().ignoreIfMissing().load();
        } catch (DotenvException exception) {
            // Parser errors may contain secrets from any entry, including SMTP credentials.
            throw new IllegalStateException("Unable to load local .env configuration for demo initialization; no demo records written.");
        }
    }

    /** Adds exactly one email observer when credentials exist; console observers remain independent. */
    private static void registerCustomerEmail(OrderEventPublisher events, UserRepository users) {
        Dotenv dotenv;
        try {
            dotenv = Dotenv.configure().ignoreIfMissing().load();
        } catch (DotenvException exception) {
            // Dotenv parser failures may quote local configuration contents.
            System.err.println("Email notifications disabled: unable to load .env configuration.");
            return;
        }
        String username = dotenv.get("EMAIL_USERNAME");
        String password = dotenv.get("EMAIL_PASSWORD");
        if (username == null || username.isBlank() || password == null || password.isBlank()) {
            System.out.println("Email notifications disabled: configure both EMAIL_USERNAME and EMAIL_PASSWORD. Console notifications remain enabled.");
            return;
        }
        EmailService emailService;
        try {
            emailService = new EmailService(username, password);
        } catch (IllegalArgumentException exception) {
            System.err.println("Email notifications disabled: " + exception.getMessage());
            return;
        }
        events.register(new CustomerNotificationObserver(new EmailNotificationSender(users, emailService)));
        System.out.println("Customer email notifications configured. Delivery occurs only after successful order events.");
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
