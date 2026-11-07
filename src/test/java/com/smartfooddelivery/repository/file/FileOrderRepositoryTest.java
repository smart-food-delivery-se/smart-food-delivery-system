package com.smartfooddelivery.repository.file;

import com.smartfooddelivery.domain.enums.OrderStatus;
import com.smartfooddelivery.domain.enums.PaymentStatus;
import com.smartfooddelivery.domain.model.DeliveryAddress;
import com.smartfooddelivery.domain.model.ExpressOrder;
import com.smartfooddelivery.domain.model.Order;
import com.smartfooddelivery.domain.model.Payment;
import com.smartfooddelivery.domain.model.PriceBreakdown;
import com.smartfooddelivery.domain.model.ScheduledOrder;
import com.smartfooddelivery.domain.model.StandardOrder;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.stream.Stream;

import static com.smartfooddelivery.repository.file.PersistenceFixtures.CREATED;
import static com.smartfooddelivery.repository.file.PersistenceFixtures.CUSTOMER;
import static com.smartfooddelivery.repository.file.PersistenceFixtures.DRIVER;
import static com.smartfooddelivery.repository.file.PersistenceFixtures.ITEM;
import static com.smartfooddelivery.repository.file.PersistenceFixtures.ORDER;
import static com.smartfooddelivery.repository.file.PersistenceFixtures.RESTAURANT;
import static com.smartfooddelivery.repository.file.PersistenceFixtures.address;
import static com.smartfooddelivery.repository.file.PersistenceFixtures.advance;
import static com.smartfooddelivery.repository.file.PersistenceFixtures.id;
import static com.smartfooddelivery.repository.file.PersistenceFixtures.items;
import static com.smartfooddelivery.repository.file.PersistenceFixtures.json;
import static com.smartfooddelivery.repository.file.PersistenceFixtures.open;
import static com.smartfooddelivery.repository.file.PersistenceFixtures.order;
import static com.smartfooddelivery.repository.file.PersistenceFixtures.seed;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FileOrderRepositoryTest {
    @TempDir Path directory;

    static Stream<Arguments> orderStates() {
        return Stream.of("standard", "express", "scheduled").flatMap(type -> Arrays.stream(OrderStatus.values())
                .map(status -> Arguments.of(type, status)));
    }

    @ParameterizedTest
    @MethodSource("orderStates")
    void shouldRoundTripEveryOrderSubtypeAndLifecycleStateWithSnapshotsAndRelationships(String type, OrderStatus status) throws Exception {
        var repositories = seed(directory);
        Order original = switch (type) {
            case "express" -> new ExpressOrder(ORDER, CUSTOMER, RESTAURANT, items(), address(), CREATED);
            case "scheduled" -> new ScheduledOrder(ORDER, CUSTOMER, RESTAURANT, items(), address(), CREATED, CREATED.plusSeconds(60));
            default -> order(ORDER);
        };
        original.setPriceBreakdown(new PriceBreakdown(new BigDecimal("24.69"), new BigDecimal("1.25"),
                new BigDecimal("2.00"), new BigDecimal("0.50")));
        Payment payment = new Payment(id(30), ORDER, new BigDecimal("27.44"));
        payment.markPaid();
        original.attachPayment(payment);
        advance(original, status);
        if (status == OrderStatus.READY) original.assignDriver(DRIVER);
        if (original.getAssignedDriverId().isPresent()) {
            var driver = repositories.drivers().findById(DRIVER).orElseThrow();
            driver.markBusy();
            repositories.drivers().save(driver);
        }
        repositories.orders().save(original);

        var reloaded = open(directory);
        Order restored = reloaded.orders().findById(ORDER).orElseThrow();

        assertNotSame(original, restored);
        assertSame(restored, reloaded.orders().findAll().getFirst());
        assertEquals(original.getClass(), restored.getClass());
        assertEquals(ORDER, restored.getId());
        assertEquals(CUSTOMER, restored.getCustomerId());
        assertEquals(RESTAURANT, restored.getRestaurantId());
        assertEquals(status, restored.getStatus());
        assertEquals(CREATED, restored.getCreatedAt());
        assertEquals(original.getAssignedDriverId(), restored.getAssignedDriverId());
        assertEquals(ITEM, restored.getItems().getFirst().getMenuItemId());
        assertEquals(2, restored.getItems().getFirst().getQuantity());
        assertEquals(new BigDecimal("12.3450"), restored.getItems().getFirst().getUnitPriceSnapshot());
        assertEquals("Test Street", restored.getDeliveryAddress().getStreet());
        assertEquals("Test City", restored.getDeliveryAddress().getCity());
        assertEquals(31, restored.getDeliveryAddress().getLocation().getLatitude());
        assertEquals(35, restored.getDeliveryAddress().getLocation().getLongitude());
        var price = restored.getPriceBreakdown().orElseThrow();
        assertEquals(new BigDecimal("24.69"), price.getSubtotal());
        assertEquals(new BigDecimal("1.25"), price.getDeliveryFee());
        assertEquals(new BigDecimal("2.00"), price.getSurcharge());
        assertEquals(new BigDecimal("0.50"), price.getDiscount());
        assertEquals(new BigDecimal("27.44"), price.getTotal());
        assertEquals(PaymentStatus.PAID, restored.getPayment().orElseThrow().getStatus());
        assertEquals(new BigDecimal("27.44"), restored.getPayment().orElseThrow().getAmount());
        assertTrue(reloaded.users().findById(restored.getCustomerId()).isPresent());
        assertTrue(reloaded.restaurants().findById(restored.getRestaurantId()).isPresent());
        if (restored instanceof ScheduledOrder scheduled) assertEquals(CREATED.plusSeconds(60), scheduled.getScheduledFor());
        if (restored.getAssignedDriverId().isPresent()) assertTrue(!reloaded.drivers().findById(DRIVER).orElseThrow().isAvailable());
        // A second save/reload retains fields without public getters, including payment identity and address details.
        reloaded.orders().save(restored);
        var record = json(directory.resolve("orders.json")).get("records").get(0);
        assertEquals("Floor 2", record.get("deliveryAddress").get("details").textValue());
        assertEquals("Historical Meal", record.get("items").get(0).get("itemNameSnapshot").textValue());
        assertEquals(id(30).toString(), record.get("payment").get("id").textValue());
        assertEquals(ORDER.toString(), record.get("payment").get("orderId").textValue());
    }

    @ParameterizedTest
    @EnumSource(PaymentStatus.class)
    void shouldPersistPaymentStatusUpdatesOnlyAfterExplicitOrderSave(PaymentStatus status) {
        var repositories = seed(directory);
        Order order = order(ORDER);
        order.setPriceBreakdown(new PriceBreakdown(new BigDecimal("24.69"), BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO));
        Payment payment = new Payment(id(30), ORDER, new BigDecimal("24.69"));
        order.attachPayment(payment);
        repositories.orders().save(order);
        if (status == PaymentStatus.PAID) payment.markPaid();
        if (status == PaymentStatus.FAILED) payment.markFailed();
        assertEquals(PaymentStatus.PENDING, open(directory).orders().findById(ORDER).orElseThrow().getPayment().orElseThrow().getStatus());
        repositories.orders().save(order);
        assertEquals(status, open(directory).orders().findById(ORDER).orElseThrow().getPayment().orElseThrow().getStatus());
    }

    @Test
    void shouldPreserveUnpricedDraftAndNullableAddressPartsWithoutInventingDefaults() {
        var repositories = seed(directory);
        Order draft = new StandardOrder(ORDER, CUSTOMER, RESTAURANT, items(), new DeliveryAddress(null, null, null, null), CREATED);
        repositories.orders().save(draft);
        Order restored = open(directory).orders().findById(ORDER).orElseThrow();
        assertTrue(restored.getPayment().isEmpty());
        assertTrue(restored.getPriceBreakdown().isEmpty());
        assertTrue(restored.getAssignedDriverId().isEmpty());
        assertEquals(null, restored.getDeliveryAddress().getLocation());
    }

    @Test
    void shouldReplaceExistingOrderWithoutDuplicatingAndKeepUnmodifiableSnapshots() {
        var repositories = seed(directory);
        Order original = order(ORDER);
        repositories.orders().save(original);
        var snapshot = repositories.orders().findAll();
        repositories.orders().save(order(id(40)));
        Order replacement = order(ORDER);
        replacement.cancel();
        repositories.orders().save(replacement);
        var reloaded = open(directory).orders();
        assertEquals(2, reloaded.findAll().size());
        assertEquals(OrderStatus.CANCELLED, reloaded.findById(ORDER).orElseThrow().getStatus());
        assertEquals(ORDER, reloaded.findAll().getFirst().getId());
        assertEquals(1, snapshot.size());
        assertSame(original, snapshot.getFirst());
        assertThrows(UnsupportedOperationException.class, snapshot::clear);
    }
}
