package com.smartfooddelivery.repository.memory;

import com.smartfooddelivery.domain.model.DeliveryAddress;
import com.smartfooddelivery.domain.model.GeoLocation;
import com.smartfooddelivery.domain.model.Order;
import com.smartfooddelivery.domain.model.OrderItem;
import com.smartfooddelivery.domain.model.StandardOrder;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class InMemoryOrderRepositoryTest {

    private InMemoryOrderRepository repository;

    @BeforeEach
    void setUp() {
        repository = new InMemoryOrderRepository();
    }

    private static Order newOrder(UUID id) {
        OrderItem item = new OrderItem(UUID.randomUUID(), "Falafel Wrap", new BigDecimal("10.00"), 1);
        DeliveryAddress address = new DeliveryAddress("12 Main St", "Amman", null, new GeoLocation(31.95, 35.93));
        return new StandardOrder(id, UUID.randomUUID(), UUID.randomUUID(), List.of(item), address,
                Instant.parse("2026-01-01T10:00:00Z"));
    }

    @Test
    void shouldFindSavedOrderById() {
        Order order = newOrder(UUID.randomUUID());
        repository.save(order);

        Optional<Order> found = repository.findById(order.getId());

        assertTrue(found.isPresent());
        assertSame(order, found.get());
    }

    @Test
    void shouldReturnEmptyWhenOrderIsMissing() {
        repository.save(newOrder(UUID.randomUUID()));

        assertTrue(repository.findById(UUID.randomUUID()).isEmpty());
    }

    @Test
    void shouldReturnEmptyListWhenNothingIsSaved() {
        assertTrue(repository.findAll().isEmpty());
    }

    @Test
    void shouldReturnAllSavedOrdersInSaveOrder() {
        Order first = newOrder(UUID.randomUUID());
        Order second = newOrder(UUID.randomUUID());
        repository.save(first);
        repository.save(second);

        assertEquals(List.of(first, second), repository.findAll());
    }

    @Test
    void shouldReplaceOrderWithSameIdWithoutDuplicating() {
        UUID id = UUID.randomUUID();
        Order original = newOrder(id);
        Order replacement = newOrder(id);
        repository.save(original);
        repository.save(replacement);

        assertEquals(1, repository.findAll().size());
        assertSame(replacement, repository.findById(id).orElseThrow());
    }

    @Test
    void shouldNotExposeInternalStorageThroughFindAll() {
        repository.save(newOrder(UUID.randomUUID()));

        List<Order> all = repository.findAll();

        assertThrows(UnsupportedOperationException.class, () -> all.add(newOrder(UUID.randomUUID())));
        assertEquals(1, repository.findAll().size());
    }

    @Test
    void shouldNotChangeEarlierFindAllSnapshotAfterLaterSave() {
        repository.save(newOrder(UUID.randomUUID()));
        List<Order> snapshot = repository.findAll();

        repository.save(newOrder(UUID.randomUUID()));

        assertEquals(1, snapshot.size());
    }

    @Test
    void shouldRejectNullOrder() {
        assertThrows(IllegalArgumentException.class, () -> repository.save(null));
    }

    @Test
    void shouldRejectNullIdOnFind() {
        assertThrows(IllegalArgumentException.class, () -> repository.findById(null));
    }

    @Test
    void shouldKeepInstancesIndependentAndReturnEmptyForUnknownIdInEmptyRepository() {
        InMemoryOrderRepository second = new InMemoryOrderRepository();
        UUID id = new UUID(0, 301);
        assertTrue(repository.findById(id).isEmpty());
        Order firstOrder = newOrder(id);
        Order secondOrder = newOrder(id);
        repository.save(firstOrder);
        assertTrue(second.findById(id).isEmpty());
        assertTrue(second.findAll().isEmpty());

        second.save(secondOrder);

        assertSame(firstOrder, repository.findById(id).orElseThrow());
        assertSame(secondOrder, second.findById(id).orElseThrow());
        assertEquals(List.of(firstOrder), repository.findAll());
        assertEquals(List.of(secondOrder), second.findAll());
    }

    @Test
    void shouldRetainDomainStateAndKeepOneEntryAcrossRepeatedSaves() {
        Order order = newOrder(new UUID(0, 302));
        repository.save(order);
        order.cancel();

        repository.save(order);

        assertSame(order, repository.findById(order.getId()).orElseThrow());
        assertEquals(com.smartfooddelivery.domain.enums.OrderStatus.CANCELLED,
                repository.findAll().getFirst().getStatus());
        assertEquals(List.of(order), repository.findAll());
    }

    @Test
    void shouldPreserveRecordsWhenNullOperationsFailAndCollectionsAreModified() {
        Order order = newOrder(new UUID(0, 303));
        repository.save(order);
        List<Order> snapshot = repository.findAll();

        assertThrows(IllegalArgumentException.class, () -> repository.save(null));
        assertThrows(IllegalArgumentException.class, () -> repository.findById(null));
        assertThrows(UnsupportedOperationException.class, snapshot::clear);
        assertThrows(UnsupportedOperationException.class, () -> snapshot.remove(order));
        assertThrows(UnsupportedOperationException.class, () -> snapshot.set(0, newOrder(new UUID(0, 304))));
        assertEquals(List.of(order), repository.findAll());
        assertSame(order, repository.findById(order.getId()).orElseThrow());
    }
}
