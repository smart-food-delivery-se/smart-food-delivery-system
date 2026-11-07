package com.smartfooddelivery.presentation;

import com.smartfooddelivery.domain.model.Customer;
import com.smartfooddelivery.domain.model.DeliveryAddress;
import com.smartfooddelivery.domain.model.GeoLocation;
import com.smartfooddelivery.domain.model.Manager;
import com.smartfooddelivery.domain.model.Menu;
import com.smartfooddelivery.domain.model.MenuItem;
import com.smartfooddelivery.domain.model.OrderItem;
import com.smartfooddelivery.domain.model.Restaurant;
import com.smartfooddelivery.domain.model.StandardOrder;
import com.smartfooddelivery.repository.file.FileDriverRepository;
import com.smartfooddelivery.repository.file.FileOrderRepository;
import com.smartfooddelivery.repository.file.FileRestaurantRepository;
import com.smartfooddelivery.repository.file.FileUserRepository;
import io.github.cdimascio.dotenv.Dotenv;
import io.github.cdimascio.dotenv.DotenvBuilder;
import io.github.cdimascio.dotenv.DotenvException;
import jakarta.mail.Message;
import jakarta.mail.Transport;
import jakarta.mail.internet.InternetAddress;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.api.parallel.ResourceLock;
import org.junit.jupiter.api.parallel.Resources;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.MockedStatic;
import org.mockito.Mockito;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ResourceLock(Resources.SYSTEM_OUT)
@ResourceLock(Resources.SYSTEM_ERR)
@ResourceLock(Resources.SYSTEM_PROPERTIES)
@ResourceLock("java.lang.System.in")
@Timeout(30)
class MainEmailConfigurationTest {
    private static final String USERNAME = "smtp-account@example.test", PASSWORD = "fake-smtp-app-password";
    private static final String HASH = "pbkdf2-sha256$600000$AAECAwQFBgcICQoLDA0ODw$MqveIaQM7TaSspiZyG3r3aNZhwr6IYV9GJ97Rwo68EM";
    private static final UUID MANAGER = new UUID(0, 2631), CUSTOMER = new UUID(0, 2632),
            RESTAURANT = new UUID(0, 2633), ORDER = new UUID(0, 2634), ITEM = new UUID(0, 2635);
    @TempDir Path directory;
    private Dotenv dotenv;
    private DotenvBuilder builder;

    @BeforeEach
    void setUp() {
        dotenv = mock(Dotenv.class);
        builder = mock(DotenvBuilder.class);
        when(builder.ignoreIfMissing()).thenReturn(builder);
        when(builder.load()).thenReturn(dotenv);
    }

    static Stream<Arguments> missingCredentials() {
        return Stream.of(Arguments.of(null, PASSWORD), Arguments.of("", PASSWORD), Arguments.of(" ", PASSWORD),
                Arguments.of(USERNAME, null), Arguments.of(USERNAME, ""), Arguments.of(USERNAME, " "));
    }

    @ParameterizedTest
    @MethodSource("missingCredentials")
    void shouldDisableEmailForMissingCredentialsAndStillLaunchConsole(String username, String password) throws Exception {
        when(dotenv.get("EMAIL_USERNAME")).thenReturn(username);
        when(dotenv.get("EMAIL_PASSWORD")).thenReturn(password);
        try (MockedStatic<Dotenv> loader = mockStatic(Dotenv.class); MockedStatic<Transport> transport = mockStatic(Transport.class)) {
            loader.when(Dotenv::configure).thenReturn(builder);
            String output = runMain("0\n");
            assertTrue(output.contains("Email notifications disabled"));
            assertTrue(output.contains("Console notifications remain enabled"));
            assertTrue(output.contains("1 Restaurants"));
            assertTrue(output.contains("Goodbye."));
            verify(builder).ignoreIfMissing();
            verify(dotenv).get("EMAIL_USERNAME");
            verify(dotenv).get("EMAIL_PASSWORD");
            transport.verifyNoInteractions();
            assertNoSmtpSecrets(output);
        }
    }

    @Test
    void shouldReadCredentialsAndWireExactlyOneCustomerEmailAlongsideConsoleAfterPersistedStatusChange() throws Exception {
        seedPendingOrder();
        when(dotenv.get("EMAIL_USERNAME")).thenReturn(USERNAME);
        when(dotenv.get("EMAIL_PASSWORD")).thenReturn(PASSWORD);
        AtomicReference<Message> captured = new AtomicReference<>();
        try (MockedStatic<Dotenv> loader = mockStatic(Dotenv.class); MockedStatic<Transport> transport = mockStatic(Transport.class)) {
            loader.when(Dotenv::configure).thenReturn(builder);
            transport.when(() -> Transport.send(any(Message.class))).thenAnswer(call -> {
                captured.set(call.getArgument(0));
                var users = new FileUserRepository(directory);
                var drivers = new FileDriverRepository(directory);
                var restaurants = new FileRestaurantRepository(directory, users);
                var orders = new FileOrderRepository(directory, users, restaurants, drivers);
                assertEquals(com.smartfooddelivery.domain.enums.OrderStatus.CONFIRMED, orders.findById(ORDER).orElseThrow().getStatus());
                return null;
            });

            String output = runMain("3\nmanager@example.test\nT01 sample password\n6\n" + ORDER + "\nCONFIRMED\n0\n");

            assertTrue(output.contains("Customer email notifications configured"));
            assertTrue(output.contains("Order status updated."));
            assertTrue(output.contains("Notification to " + CUSTOMER));
            assertTrue(output.contains("Notification to " + MANAGER));
            assertNotNull(captured.get());
            assertEquals("customer@example.test", ((InternetAddress) captured.get().getAllRecipients()[0]).getAddress());
            assertEquals(USERNAME, ((InternetAddress) captured.get().getFrom()[0]).getAddress());
            assertTrue(captured.get().getContent().toString().contains(ORDER.toString()));
            assertTrue(captured.get().getContent().toString().contains("CONFIRMED"));
            transport.verify(() -> Transport.send(any(Message.class)), times(1));
            transport.verifyNoMoreInteractions();
            assertNoSmtpSecrets(output);
            assertFalse(output.contains("T01 sample password"));
            assertFalse(output.contains(HASH));
        }
        try (var files = Files.list(directory)) {
            for (Path file : files.filter(path -> path.toString().endsWith(".json")).toList()) {
                String saved = Files.readString(file);
                assertFalse(saved.contains(USERNAME));
                assertFalse(saved.contains(PASSWORD));
                assertFalse(saved.contains("EMAIL_PASSWORD"));
            }
        }
    }

    @Test
    void shouldDisableInvalidEmailConfigurationWithoutPrintingItsContents() throws Exception {
        when(dotenv.get("EMAIL_USERNAME")).thenReturn("private-invalid-account");
        when(dotenv.get("EMAIL_PASSWORD")).thenReturn(PASSWORD);
        try (MockedStatic<Dotenv> loader = mockStatic(Dotenv.class); MockedStatic<Transport> transport = mockStatic(Transport.class)) {
            loader.when(Dotenv::configure).thenReturn(builder);
            String output = runMain("0\n");
            assertTrue(output.contains("Email notifications disabled"));
            assertTrue(output.contains("EMAIL_USERNAME"));
            assertTrue(output.contains("Goodbye."));
            assertFalse(output.contains("private-invalid-account"));
            assertNoSmtpSecrets(output);
            transport.verifyNoInteractions();
        }
    }

    @Test
    void shouldSanitizeDotenvParsingFailureAndKeepApplicationAvailable() throws Exception {
        when(builder.load()).thenThrow(new DotenvException("Private dotenv content " + PASSWORD));
        try (MockedStatic<Dotenv> loader = mockStatic(Dotenv.class); MockedStatic<Transport> transport = mockStatic(Transport.class)) {
            loader.when(Dotenv::configure).thenReturn(builder);
            String output = runMain("0\n");
            assertTrue(output.contains("unable to load .env configuration"));
            assertTrue(output.contains("Goodbye."));
            assertNoSmtpSecrets(output);
            transport.verifyNoInteractions();
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"missing", "file", "environment-overrides-file"})
    void shouldUseRealDotenvFilesAndEnvironmentPrecedenceInIsolatedOfflineJvm(String mode) throws Exception {
        if (!mode.equals("missing")) Files.writeString(directory.resolve(".env"),
                "EMAIL_USERNAME=fixture@example.test\nEMAIL_PASSWORD=fixture-placeholder\n");
        Path output = directory.resolve("startup.log");
        String javaBinary = System.getProperty("os.name").startsWith("Windows") ? "java.exe" : "java";
        List<String> command = new ArrayList<>();
        command.add(Path.of(System.getProperty("java.home"), "bin", javaBinary).toString());
        command.add("-javaagent:" + Path.of(Mockito.class.getProtectionDomain().getCodeSource().getLocation().toURI()));
        command.addAll(List.of("-Dsmartfood.delivery.baseFee=0", "-Dsmartfood.delivery.feePerKm=0",
                "-Dsmartfood.pricing.expressSurcharge=0", "-Dsmartfood.driver.selection=nearest",
                "-Dsmartfood.data.directory=" + directory.resolve("data"), "-cp",
                System.getProperty("surefire.test.class.path", System.getProperty("java.class.path")), OfflineMain.class.getName()));
        ProcessBuilder processBuilder = new ProcessBuilder(command).directory(directory.toFile())
                .redirectErrorStream(true).redirectOutput(output.toFile());
        processBuilder.environment().remove("EMAIL_USERNAME");
        processBuilder.environment().remove("EMAIL_PASSWORD");
        if (mode.equals("environment-overrides-file")) processBuilder.environment().put("EMAIL_USERNAME", "invalid-environment-sender");
        Process process = processBuilder.start();
        boolean finished;
        try {
            try (var input = process.getOutputStream()) { input.write("0\n".getBytes(StandardCharsets.UTF_8)); }
            finished = process.waitFor(20, TimeUnit.SECONDS);
        } finally {
            if (process.isAlive()) { process.destroyForcibly(); process.waitFor(5, TimeUnit.SECONDS); }
        }
        String console = Files.readString(output);
        assertTrue(finished, "Startup must finish within its time limit");
        assertEquals(0, process.exitValue(), console);
        assertTrue(console.contains("Goodbye."));
        assertTrue(console.contains(mode.equals("file") ? "Customer email notifications configured" : "Email notifications disabled"));
        if (mode.equals("environment-overrides-file")) assertTrue(console.contains("EMAIL_USERNAME must be one valid email address"));
        assertFalse(console.contains("fixture-placeholder"));
        assertFalse(console.contains("fixture@example.test"));
    }

    /** Child-process entry point keeps even configuration startup guarded against SMTP calls. */
    public static class OfflineMain {
        public static void main(String[] args) {
            try (MockedStatic<Transport> transport = mockStatic(Transport.class)) {
                Main.main(args);
                transport.verifyNoInteractions();
            }
        }
    }

    private String runMain(String input) throws Exception {
        Map<String, String> configuration = Map.of("smartfood.data.directory", directory.toString(), "smartfood.delivery.baseFee", "0",
                "smartfood.delivery.feePerKm", "0", "smartfood.pricing.expressSurcharge", "0", "smartfood.driver.selection", "nearest");
        Map<String, String> savedProperties = new LinkedHashMap<>();
        var originalInput = System.in;
        var originalOutput = System.out;
        var originalError = System.err;
        var output = new ByteArrayOutputStream();
        try (var captured = new PrintStream(output, true, StandardCharsets.UTF_8)) {
            configuration.forEach((key, value) -> { savedProperties.put(key, System.getProperty(key)); System.setProperty(key, value); });
            System.setIn(new ByteArrayInputStream(input.getBytes(StandardCharsets.UTF_8)));
            System.setOut(captured);
            System.setErr(captured);
            Main.main(new String[0]);
        } finally {
            System.setIn(originalInput);
            System.setOut(originalOutput);
            System.setErr(originalError);
            savedProperties.forEach((key, value) -> { if (value == null) System.clearProperty(key); else System.setProperty(key, value); });
        }
        return output.toString(StandardCharsets.UTF_8);
    }

    private void seedPendingOrder() {
        var users = new FileUserRepository(directory);
        users.save(new Manager(MANAGER, "Manager", "manager@example.test", HASH));
        users.save(new Customer(CUSTOMER, "Customer", "customer@example.test", HASH, "123"));
        var drivers = new FileDriverRepository(directory);
        var restaurants = new FileRestaurantRepository(directory, users);
        var location = new GeoLocation(0, 0);
        restaurants.save(new Restaurant(RESTAURANT, MANAGER, "Restaurant", location, true, BigDecimal.ZERO, 10,
                new Menu(RESTAURANT, List.of(new MenuItem(ITEM, "Meal", BigDecimal.TEN, true)))));
        var orders = new FileOrderRepository(directory, users, restaurants, drivers);
        orders.save(new StandardOrder(ORDER, CUSTOMER, RESTAURANT, List.of(new OrderItem(ITEM, "Meal", BigDecimal.TEN, 1)),
                new DeliveryAddress("Street", "City", null, location), Instant.parse("2026-01-01T00:00:00Z")));
    }

    private static void assertNoSmtpSecrets(String text) {
        assertFalse(text.contains(USERNAME));
        assertFalse(text.contains(PASSWORD));
    }
}
