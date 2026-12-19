package com.smartfooddelivery.presentation;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartfooddelivery.domain.model.Customer;
import com.smartfooddelivery.domain.model.CarDriver;
import com.smartfooddelivery.domain.model.DeliveryAddress;
import com.smartfooddelivery.domain.model.GeoLocation;
import com.smartfooddelivery.domain.model.Manager;
import com.smartfooddelivery.domain.model.OrderItem;
import com.smartfooddelivery.domain.model.Payment;
import com.smartfooddelivery.domain.model.StandardOrder;
import com.smartfooddelivery.domain.model.User;
import com.smartfooddelivery.repository.file.FileDriverRepository;
import com.smartfooddelivery.repository.file.FileOrderRepository;
import com.smartfooddelivery.repository.file.FileRestaurantRepository;
import com.smartfooddelivery.repository.file.FileUserRepository;
import com.smartfooddelivery.service.AuthenticationService;
import com.smartfooddelivery.service.DeliveryPolicyService;
import jakarta.mail.Transport;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.MockedStatic;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mockStatic;

class DemoDataInitializerTest {
    @TempDir Path directory;
    private final String password = UUID.randomUUID().toString();

    @Test
    void shouldPersistRestoreAuthenticateAndRemainByteIdenticalOnSecondRun() throws Exception {
        seed(key -> password);
        var before = snapshots();
        assertEquals(3, before.size());
        var users = new FileUserRepository(directory);
        var restaurants = new FileRestaurantRepository(directory, users);
        var drivers = new FileDriverRepository(directory);
        var auth = new AuthenticationService(users);
        assertInstanceOf(Customer.class, auth.login("customer@demo.example", password));
        assertInstanceOf(Manager.class, auth.login("manager@demo.example", password));
        assertThrows(IllegalArgumentException.class, () -> auth.login("customer@demo.example", "incorrect"));
        assertEquals(2, restaurants.findAll().size());
        assertEquals(4, drivers.findAll().size());
        assertEquals(4, drivers.findAll().stream().map(Object::getClass).distinct().count());
        for (var restaurant : restaurants.findAll()) {
            assertTrue(restaurant.isOpen());
            assertEquals(3, restaurant.getMenu().getAvailableItems().size());
            assertInstanceOf(Manager.class, users.findById(restaurant.getManagerId()).orElseThrow());
            var item = restaurant.getMenu().getItems().getFirst();
            assertTrue(item.getPrice().signum() > 0);
            var customer = users.findByEmail("customer@demo.example").orElseThrow();
            var order = new StandardOrder(UUID.randomUUID(), customer.getId(), restaurant.getId(),
                    List.of(new OrderItem(item.getId(), item.getName(), item.getPrice(), 1)),
                    new DeliveryAddress("12 Demo Street", "Hebron", null, new GeoLocation(31.5340, 35.1010)),
                    Instant.parse("2026-01-01T00:00:00Z"));
            new DeliveryPolicyService().validate(order, restaurant);
            double delivery = restaurant.getLocation().distanceKmTo(order.getDeliveryAddress().getLocation());
            assertTrue(drivers.findAll().stream().allMatch(driver -> driver.isAvailable()
                    && driver.supportsDelivery(order, driver.getCurrentLocation().distanceKmTo(restaurant.getLocation()), delivery)));
        }
        String userJson = Files.readString(directory.resolve("users.json"));
        assertFalse(userJson.contains(password));
        var records = new ObjectMapper().readTree(userJson).get("records");
        assertEquals(2, records.size());
        records.forEach(record -> assertTrue(record.get("passwordHash").asText().startsWith("pbkdf2-sha256$600000$")));
        seed(key -> { throw new AssertionError("Existing accounts must not require credentials"); });
        assertSnapshotsEqual(before);
    }

    @Test
    void shouldPreserveEditedExistingRecordsAndOrdersWhileFillingMissingFixtures() throws Exception {
        seed(key -> password);
        var users = new FileUserRepository(directory);
        var restaurants = new FileRestaurantRepository(directory, users);
        var drivers = new FileDriverRepository(directory);
        var restaurant = restaurants.findAll().getFirst();
        restaurant.setOpen(false);
        restaurant.getMenu().getItems().getFirst().changePrice(new java.math.BigDecimal("99.00"));
        restaurants.save(restaurant);
        var driver = drivers.findAll().getFirst();
        driver.markBusy();
        drivers.save(driver);
        var customer = users.findByEmail("customer@demo.example").orElseThrow();
        var item = restaurant.getMenu().getItems().getFirst();
        var orders = new FileOrderRepository(directory, users, restaurants, drivers);
        var order = new StandardOrder(UUID.randomUUID(), customer.getId(), restaurant.getId(),
                List.of(new OrderItem(item.getId(), item.getName(), item.getPrice(), 1)),
                new DeliveryAddress("Demo Street", "Hebron", null, restaurant.getLocation()),
                Instant.parse("2026-01-01T00:00:00Z"));
        var payment = new Payment(UUID.randomUUID(), order.getId(), item.getPrice());
        payment.markPaid();
        order.attachPayment(payment);
        orders.save(order);
        users.save(new Customer(UUID.randomUUID(), "Existing customer", "existing@example.test",
                User.hashPassword(password), "123"));
        drivers.save(new CarDriver(UUID.randomUUID(), "Existing driver", restaurant.getLocation(), 25, 10));
        Map<String, byte[]> before = snapshots();
        seed(key -> null);
        assertSnapshotsEqual(before);

        // Simulate an interrupted first initialization using a separate store containing only users.
        Path partial = directory.resolve("partial");
        var partialUsers = new FileUserRepository(partial);
        partialUsers.save(users.findByEmail("manager@demo.example").orElseThrow());
        partialUsers.save(customer);
        byte[] savedUsers = Files.readAllBytes(partial.resolve("users.json"));
        DemoDataInitializer.initialize(partialUsers, new FileRestaurantRepository(partial, partialUsers),
                new FileDriverRepository(partial), key -> null);
        assertArrayEquals(savedUsers, Files.readAllBytes(partial.resolve("users.json")));
        assertEquals(2, new FileRestaurantRepository(partial, partialUsers).findAll().size());
        assertEquals(4, new FileDriverRepository(partial).findAll().size());
    }

    @Test
    void shouldRejectMissingCredentialsBeforeWritingAnything() throws Exception {
        for (String missing : List.of("SMARTFOOD_DEMO_MANAGER_PASSWORD", "SMARTFOOD_DEMO_CUSTOMER_PASSWORD")) {
            var failure = assertThrows(IllegalArgumentException.class,
                    () -> seed(key -> key.equals(missing) ? " " : password));
            assertTrue(failure.getMessage().contains(missing));
            assertFalse(failure.getMessage().contains(password));
            assertTrue(snapshots().isEmpty());
        }
    }

    @Test
    void shouldRejectEmailAndStableIdConflictsWithoutOverwriting() throws Exception {
        var users = new FileUserRepository(directory);
        users.save(new Manager(UUID.randomUUID(), "Existing manager", "manager@demo.example", User.hashPassword(password)));
        var before = snapshots();
        assertThrows(IllegalStateException.class, () -> seed(key -> password));
        assertSnapshotsEqual(before);
        Path collision = directory.resolve("collision");
        var collisionUsers = new FileUserRepository(collision);
        UUID stableId = UUID.nameUUIDFromBytes("smartfood/demo/v1/manager".getBytes(StandardCharsets.UTF_8));
        collisionUsers.save(new Customer(stableId, "Existing customer", "other@example.test", User.hashPassword(password), "123"));
        byte[] saved = Files.readAllBytes(collision.resolve("users.json"));
        assertThrows(IllegalStateException.class, () -> DemoDataInitializer.initialize(collisionUsers,
                new FileRestaurantRepository(collision, collisionUsers), new FileDriverRepository(collision), key -> password));
        assertArrayEquals(saved, Files.readAllBytes(collision.resolve("users.json")));
        assertFalse(Files.exists(collision.resolve("restaurants.json")));
    }

    @ParameterizedTest
    @ValueSource(strings = {"environment", "file", "environment-overrides-file"})
    void shouldOptInThroughMainAndLoadCatalogOnRestartWithoutEmails(String source) throws Exception {
        if (!source.equals("environment")) {
            String filePassword = source.equals("file") ? password : UUID.randomUUID().toString();
            Files.writeString(directory.resolve(".env"), "SMARTFOOD_DEMO_MANAGER_PASSWORD=" + filePassword
                    + "\nSMARTFOOD_DEMO_CUSTOMER_PASSWORD=" + filePassword + "\n");
        }
        String disabled = launch(false, source);
        assertTrue(disabled.contains("No open restaurants"));
        assertTrue(snapshots().isEmpty());
        String seeded = launch(true, source);
        assertTrue(seeded.contains(demoId("olive").toString()));
        assertTrue(seeded.contains(demoId("stone").toString()));
        assertTrue(seeded.contains("Falafel Plate"));
        assertTrue(seeded.contains("Margherita Pizza"));
        assertTrue(seeded.contains("Logged in as Demo Customer"));
        assertTrue(seeded.contains("Logged in as Demo Restaurant Manager"));
        var before = snapshots();
        assertEquals(3, before.size());
        String restarted = launch(false, source);
        assertTrue(restarted.contains(demoId("olive").toString()));
        assertTrue(restarted.contains(demoId("stone").toString()));
        assertTrue(restarted.contains("Falafel Plate"));
        assertTrue(restarted.contains("Margherita Pizza"));
        assertSnapshotsEqual(before);
        assertTrue(launch(true, source).contains("Demo initialization complete"));
        assertSnapshotsEqual(before);
    }

    private String launch(boolean enabled, String source) throws Exception {
        String javaExecutable = System.getProperty("os.name").startsWith("Windows") ? "java.exe" : "java";
        var command = List.of(Path.of(System.getProperty("java.home"), "bin", javaExecutable).toString(),
                "-javaagent:" + Path.of(org.mockito.Mockito.class.getProtectionDomain().getCodeSource().getLocation().toURI()),
                "-cp", System.getProperty("java.class.path"), "-Dsmartfood.data.directory=" + directory,
                "-Dsmartfood.demo.seed=" + enabled, "-Dsmartfood.delivery.baseFee=0", "-Dsmartfood.delivery.feePerKm=0",
                "-Dsmartfood.pricing.expressSurcharge=0", "-Dsmartfood.driver.selection=nearest", OfflineMain.class.getName());
        Path output = directory.resolve("startup.log");
        var builder = new ProcessBuilder(command).directory(directory.toFile()).redirectErrorStream(true).redirectOutput(output.toFile());
        for (String key : List.of("SMARTFOOD_DEMO_MANAGER_PASSWORD", "SMARTFOOD_DEMO_CUSTOMER_PASSWORD")) {
            if (source.equals("file")) builder.environment().remove(key);
            else builder.environment().put(key, password);
        }
        builder.environment().remove("EMAIL_USERNAME");
        builder.environment().remove("EMAIL_PASSWORD");
        Process process = builder.start();
        try {
            process.getOutputStream().write(("1\n2\n" + demoId("olive") + "\n2\n" + demoId("stone")
                    + "\n3\ncustomer@demo.example\n" + password + "\n3\n3\nmanager@demo.example\n"
                    + password + "\n0\n").getBytes(StandardCharsets.UTF_8));
            process.getOutputStream().close();
            assertTrue(process.waitFor(30, TimeUnit.SECONDS), "Main must exit promptly");
            String console = Files.readString(output);
            assertEquals(0, process.exitValue(), console);
            assertFalse(console.contains(password));
            return console;
        } finally {
            if (process.isAlive()) process.destroyForcibly();
        }
    }

    public static class OfflineMain {
        public static void main(String[] args) {
            try (MockedStatic<Transport> transport = mockStatic(Transport.class)) {
                Main.main(args);
                transport.verifyNoInteractions();
            }
        }
    }

    private void seed(Function<String, String> environment) {
        var users = new FileUserRepository(directory);
        DemoDataInitializer.initialize(users, new FileRestaurantRepository(directory, users),
                new FileDriverRepository(directory), environment);
    }

    private static UUID demoId(String key) {
        return UUID.nameUUIDFromBytes(("smartfood/demo/v1/" + key).getBytes(StandardCharsets.UTF_8));
    }

    private Map<String, byte[]> snapshots() throws Exception {
        var snapshots = new LinkedHashMap<String, byte[]>();
        try (var files = Files.list(directory)) {
            for (Path file : files.filter(path -> path.toString().endsWith(".json")).toList()) {
                snapshots.put(file.getFileName().toString(), Files.readAllBytes(file));
            }
        }
        return snapshots;
    }

    private void assertSnapshotsEqual(Map<String, byte[]> before) throws Exception {
        var after = snapshots();
        assertEquals(before.keySet(), after.keySet());
        before.forEach((name, bytes) -> assertArrayEquals(bytes, after.get(name), name));
    }
}
