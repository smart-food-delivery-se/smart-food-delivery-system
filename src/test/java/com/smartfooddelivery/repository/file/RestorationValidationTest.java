package com.smartfooddelivery.repository.file;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.smartfooddelivery.domain.enums.OrderStatus;
import com.smartfooddelivery.domain.model.Payment;
import com.smartfooddelivery.domain.model.PriceBreakdown;
import com.smartfooddelivery.domain.model.StandardOrder;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Stream;

import static com.smartfooddelivery.repository.file.PersistenceFixtures.CREATED;
import static com.smartfooddelivery.repository.file.PersistenceFixtures.CUSTOMER;
import static com.smartfooddelivery.repository.file.PersistenceFixtures.DRIVER;
import static com.smartfooddelivery.repository.file.PersistenceFixtures.HASH;
import static com.smartfooddelivery.repository.file.PersistenceFixtures.ORDER;
import static com.smartfooddelivery.repository.file.PersistenceFixtures.RESTAURANT;
import static com.smartfooddelivery.repository.file.PersistenceFixtures.address;
import static com.smartfooddelivery.repository.file.PersistenceFixtures.advance;
import static com.smartfooddelivery.repository.file.PersistenceFixtures.id;
import static com.smartfooddelivery.repository.file.PersistenceFixtures.items;
import static com.smartfooddelivery.repository.file.PersistenceFixtures.open;
import static com.smartfooddelivery.repository.file.PersistenceFixtures.order;
import static com.smartfooddelivery.repository.file.PersistenceFixtures.seed;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RestorationValidationTest {
    @TempDir Path directory;

    static Stream<Arguments> invalidRecords() {
        String absent = "\"" + id(999) + "\"";
        return Stream.of(
                Arguments.of("users.json", "/type", "\"UnknownUser\""),
                Arguments.of("users.json", "/id", "\"invalid-uuid\""),
                Arguments.of("users.json", "/fullName", "12"),
                Arguments.of("users.json", "/email", "null"),
                Arguments.of("users.json", "/passwordHash", "\"plaintext candidate\""),
                Arguments.of("users.json", "/fullName", "REMOVE"),
                Arguments.of("users.json", "/unexpected", "true"),
                Arguments.of("restaurants.json", "/type", "\"UnknownRestaurant\""),
                Arguments.of("restaurants.json", "/managerId", absent),
                Arguments.of("restaurants.json", "/managerId", "\"" + CUSTOMER + "\""),
                Arguments.of("restaurants.json", "/open", "1"),
                Arguments.of("restaurants.json", "/minimumOrderValue", "-1"),
                Arguments.of("restaurants.json", "/deliveryRadiusKm", "-1"),
                Arguments.of("restaurants.json", "/deliveryRadiusKm", "1e999"),
                Arguments.of("restaurants.json", "/menu/restaurantId", absent),
                Arguments.of("restaurants.json", "/menu/items", "{}"),
                Arguments.of("restaurants.json", "/menu/items/0/price", "\"12.00\""),
                Arguments.of("restaurants.json", "/menu/items/0/available", "\"true\""),
                Arguments.of("drivers.json", "/type", "\"UnknownDriver\""),
                Arguments.of("drivers.json", "/status", "\"UnknownStatus\""),
                Arguments.of("drivers.json", "/averageSpeedKmh", "0"),
                Arguments.of("drivers.json", "/maxItemsPerOrder", "1.5"),
                Arguments.of("drivers.json", "/maxItemsPerOrder", "2147483648"),
                Arguments.of("drivers.json", "/currentLocation/latitude", "91"),
                Arguments.of("orders.json", "/type", "\"UnknownOrder\""),
                Arguments.of("orders.json", "/customerId", absent),
                Arguments.of("orders.json", "/customerId", "\"" + PersistenceFixtures.MANAGER + "\""),
                Arguments.of("orders.json", "/restaurantId", absent),
                Arguments.of("orders.json", "/assignedDriverId", absent),
                Arguments.of("orders.json", "/items", "[]"),
                Arguments.of("orders.json", "/items/0/quantity", "0"),
                Arguments.of("orders.json", "/deliveryAddress/details", "1"),
                Arguments.of("orders.json", "/priceBreakdown/total", "999"),
                Arguments.of("orders.json", "/payment/orderId", absent),
                Arguments.of("orders.json", "/payment/status", "\"UnknownStatus\""),
                Arguments.of("orders.json", "/status", "\"PENDING\""),
                Arguments.of("orders.json", "/status", "\"CANCELLED\""),
                Arguments.of("orders.json", "/unexpected", "true")
        );
    }

    @ParameterizedTest
    @MethodSource("invalidRecords")
    void shouldRejectInvalidDomainRecordsAndRelationshipsWithoutChangingFiles(String filename, String pointer, String replacement) throws Exception {
        var repositories = seed(directory);
        var order = order(ORDER);
        order.setPriceBreakdown(new PriceBreakdown(BigDecimal.TEN, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO));
        order.attachPayment(new Payment(id(30), ORDER, BigDecimal.TEN));
        advance(order, OrderStatus.READY);
        order.assignDriver(DRIVER);
        repositories.orders().save(order);
        Path file = directory.resolve(filename);
        ObjectMapper mapper = new ObjectMapper().enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS);
        ObjectNode root = (ObjectNode) mapper.readTree(file.toFile());
        JsonNode record = root.get("records").get(0);
        int slash = pointer.lastIndexOf('/');
        ObjectNode parent = (ObjectNode) record.at(pointer.substring(0, slash));
        if (replacement.equals("REMOVE")) parent.remove(pointer.substring(slash + 1));
        else parent.set(pointer.substring(slash + 1), mapper.readTree(replacement));
        Files.writeString(file, root.toString());
        byte[] corrupted = Files.readAllBytes(file);

        IllegalStateException error = assertThrows(IllegalStateException.class, () -> open(directory));

        assertTrue(error.getMessage().contains(filename));
        assertFalse(error.getMessage().contains(HASH));
        assertFalse(error.getMessage().contains("plaintext candidate"));
        assertArrayEquals(corrupted, Files.readAllBytes(file));
    }

    @Test
    void shouldRejectInvalidHistoricalTimestampWithSanitizedFileLevelError() throws Exception {
        var repositories = seed(directory);
        repositories.orders().save(order(ORDER));
        Path file = directory.resolve("orders.json");
        ObjectNode root = (ObjectNode) new ObjectMapper().readTree(file.toFile());
        ((ObjectNode) root.get("records").get(0)).put("createdAt", "invalid historical timestamp");
        Files.writeString(file, root.toString());
        byte[] before = Files.readAllBytes(file);
        IllegalStateException error = assertThrows(IllegalStateException.class, () -> open(directory));
        assertTrue(error.getMessage().contains("orders.json"));
        assertFalse(error.getMessage().contains("invalid historical timestamp"));
        assertArrayEquals(before, Files.readAllBytes(file));
    }

    @Test
    void shouldRejectUnsupportedDomainSubclassOnSaveWithoutReplacingExistingFile() throws Exception {
        var repositories = seed(directory);
        repositories.orders().save(order(ORDER));
        byte[] before = Files.readAllBytes(directory.resolve("orders.json"));
        StandardOrder unsupported = new StandardOrder(id(99), CUSTOMER, RESTAURANT, items(), address(), CREATED) { };
        assertThrows(IllegalArgumentException.class, () -> repositories.orders().save(unsupported));
        assertArrayEquals(before, Files.readAllBytes(directory.resolve("orders.json")));
        assertTrue(repositories.orders().findById(id(99)).isEmpty());
    }
}
