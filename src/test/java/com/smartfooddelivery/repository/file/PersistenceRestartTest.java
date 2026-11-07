package com.smartfooddelivery.repository.file;

import com.smartfooddelivery.domain.enums.OrderStatus;
import com.smartfooddelivery.domain.enums.PaymentStatus;
import com.smartfooddelivery.domain.model.Customer;
import com.smartfooddelivery.observer.OrderEventPublisher;
import com.smartfooddelivery.presentation.Main;
import com.smartfooddelivery.service.AuthenticationService;
import com.smartfooddelivery.service.CatalogService;
import com.smartfooddelivery.service.DeliveryPolicyService;
import com.smartfooddelivery.service.DriverAssignmentService;
import com.smartfooddelivery.service.OrderService;
import com.smartfooddelivery.service.PaymentService;
import com.smartfooddelivery.service.PricingService;
import com.smartfooddelivery.integration.CashPaymentProcessor;
import com.smartfooddelivery.strategy.delivery.DistanceBasedDeliveryFeeStrategy;
import com.smartfooddelivery.strategy.driver.NearestDriverStrategy;
import com.smartfooddelivery.strategy.pricing.NormalPricingStrategy;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.api.parallel.ResourceLock;
import org.junit.jupiter.api.parallel.Resources;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

import static com.smartfooddelivery.repository.file.PersistenceFixtures.CLOCK;
import static com.smartfooddelivery.repository.file.PersistenceFixtures.CUSTOMER;
import static com.smartfooddelivery.repository.file.PersistenceFixtures.DRIVER;
import static com.smartfooddelivery.repository.file.PersistenceFixtures.ORDER;
import static com.smartfooddelivery.repository.file.PersistenceFixtures.PASSWORD;
import static com.smartfooddelivery.repository.file.PersistenceFixtures.RESTAURANT;
import static com.smartfooddelivery.repository.file.PersistenceFixtures.open;
import static com.smartfooddelivery.repository.file.PersistenceFixtures.order;
import static com.smartfooddelivery.repository.file.PersistenceFixtures.seed;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PersistenceRestartTest {
    @TempDir Path directory;

    @Test
    void shouldContinueAuthenticationOrderPaymentAndAssignmentServicesAcrossRestarts() throws Exception {
        var initial = seed(directory);
        var firstRestart = open(directory);
        var customer = firstRestart.users().findById(CUSTOMER).orElseThrow();
        assertInstanceOf(Customer.class, new AuthenticationService(firstRestart.users()).login(customer.getEmail(), PASSWORD));
        assertEquals(1, new CatalogService(firstRestart.restaurants()).getOpenRestaurants().size());
        var service = orderService(firstRestart);
        service.placeOrder(order(ORDER), new NormalPricingStrategy());

        var secondRestart = open(directory);
        service = orderService(secondRestart);
        service.changeStatus(ORDER, OrderStatus.CONFIRMED);
        service.changeStatus(ORDER, OrderStatus.PREPARING);
        service.changeStatus(ORDER, OrderStatus.READY);
        var assignment = new DriverAssignmentService(secondRestart.orders(), secondRestart.drivers(), secondRestart.restaurants(),
                new NearestDriverStrategy(), new OrderEventPublisher());
        assertEquals(DRIVER, assignment.assignDriver(ORDER).getId());
        var payment = new PaymentService(secondRestart.orders(), new CashPaymentProcessor()).processCash(ORDER);
        assertEquals(PaymentStatus.PENDING, payment.getStatus());

        var thirdRestart = open(directory);
        var assigned = thirdRestart.orders().findById(ORDER).orElseThrow();
        assertEquals(OrderStatus.READY, assigned.getStatus());
        assertEquals(DRIVER, assigned.getAssignedDriverId().orElseThrow());
        assertFalse(thirdRestart.drivers().findById(DRIVER).orElseThrow().isAvailable());
        assertEquals(new BigDecimal("25.69"), assigned.getPriceBreakdown().orElseThrow().getTotal());
        assertEquals(PaymentStatus.PENDING, assigned.getPayment().orElseThrow().getStatus());
        assertThrows(IllegalStateException.class, () -> new PaymentService(thirdRestart.orders(), new CashPaymentProcessor()).processCash(ORDER));
        orderService(thirdRestart).changeStatus(ORDER, OrderStatus.OUT_FOR_DELIVERY);
        assigned.getPayment().orElseThrow().markPaid();
        thirdRestart.orders().save(assigned); // Collection confirmation has no service API.
        orderService(thirdRestart).changeStatus(ORDER, OrderStatus.DELIVERED);

        var finalRestart = open(directory);
        var delivered = finalRestart.orders().findById(ORDER).orElseThrow();
        assertEquals(OrderStatus.DELIVERED, delivered.getStatus());
        assertEquals(PaymentStatus.PAID, delivered.getPayment().orElseThrow().getStatus());
        byte[] before = Files.readAllBytes(directory.resolve("orders.json"));
        assertThrows(IllegalStateException.class, () -> orderService(finalRestart).cancelOrder(ORDER));
        assertArrayEquals(before, Files.readAllBytes(directory.resolve("orders.json")));
        // Loading never changes the original repository's cached entity identities.
        assertTrue(initial.orders().findAll().isEmpty());
    }

    @Test
    @Timeout(10)
    @ResourceLock(Resources.SYSTEM_OUT)
    @ResourceLock(Resources.SYSTEM_PROPERTIES)
    @ResourceLock("java.lang.System.in")
    void shouldLoadSavedDataThroughMainWithoutSeedingOrRewritingIt() throws Exception {
        var repositories = seed(directory);
        repositories.orders().save(order(ORDER));
        Map<Path, byte[]> savedFiles = new LinkedHashMap<>();
        for (String filename : new String[] {"users.json", "restaurants.json", "orders.json", "drivers.json"}) {
            Path file = directory.resolve(filename);
            savedFiles.put(file, Files.readAllBytes(file));
        }
        Map<String, String> configuration = Map.of("smartfood.data.directory", directory.toString(),
                "smartfood.delivery.baseFee", "0", "smartfood.delivery.feePerKm", "0",
                "smartfood.pricing.expressSurcharge", "0", "smartfood.driver.selection", "nearest");
        Map<String, String> originalProperties = new LinkedHashMap<>();
        var originalInput = System.in;
        var originalOutput = System.out;
        var output = new ByteArrayOutputStream();
        try (var captured = new PrintStream(output, true, StandardCharsets.UTF_8)) {
            configuration.forEach((key, value) -> { originalProperties.put(key, System.getProperty(key)); System.setProperty(key, value); });
            System.setIn(new ByteArrayInputStream("1\n0\n".getBytes(StandardCharsets.UTF_8)));
            System.setOut(captured);
            Main.main(new String[0]);
        } finally {
            System.setIn(originalInput);
            System.setOut(originalOutput);
            originalProperties.forEach((key, value) -> { if (value == null) System.clearProperty(key); else System.setProperty(key, value); });
        }
        String console = output.toString(StandardCharsets.UTF_8);
        assertTrue(console.contains("1 Restaurants"));
        assertTrue(console.contains(RESTAURANT.toString()));
        assertTrue(console.contains("Goodbye."));
        for (var entry : savedFiles.entrySet()) assertArrayEquals(entry.getValue(), Files.readAllBytes(entry.getKey()));
        assertEquals(1, open(directory).orders().findAll().size());
    }

    private static OrderService orderService(PersistenceFixtures.Repositories repositories) {
        return new OrderService(repositories.users(), repositories.restaurants(), repositories.orders(), new DeliveryPolicyService(),
                new PricingService(new DistanceBasedDeliveryFeeStrategy(BigDecimal.ONE, BigDecimal.ZERO), CLOCK),
                new OrderEventPublisher(), CLOCK);
    }
}
