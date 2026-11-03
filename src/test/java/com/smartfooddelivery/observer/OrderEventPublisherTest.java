package com.smartfooddelivery.observer;

import com.smartfooddelivery.domain.enums.OrderStatus;
import com.smartfooddelivery.domain.model.Driver;
import com.smartfooddelivery.domain.model.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.ResourceLock;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InOrder;

import java.util.ArrayList;
import java.util.List;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.LogRecord;
import java.util.logging.Logger;

import static com.smartfooddelivery.observer.NotificationTestFixtures.assignedOrder;
import static com.smartfooddelivery.observer.NotificationTestFixtures.driver;
import static com.smartfooddelivery.observer.NotificationTestFixtures.mockPort;
import static com.smartfooddelivery.observer.NotificationTestFixtures.orderAt;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;

class OrderEventPublisherTest {
    @Test
    void shouldDeliverBothEventKindsToMultipleObserversInRegistrationOrderWithoutDuplicates() {
        OrderEventPublisher publisher = new OrderEventPublisher();
        OrderObserver first = mockPort(OrderObserver.class);
        OrderObserver second = mockPort(OrderObserver.class);
        publisher.register(first);
        publisher.register(first);
        publisher.register(second);
        Order confirmed = orderAt(OrderStatus.CONFIRMED);
        Order assigned = assignedOrder();
        Driver driver = driver();

        publisher.publishStatusChanged(confirmed, OrderStatus.PENDING, OrderStatus.CONFIRMED);
        publisher.publishDriverAssigned(assigned, driver);

        InOrder calls = inOrder(first, second);
        calls.verify(first).onStatusChanged(confirmed, OrderStatus.PENDING, OrderStatus.CONFIRMED);
        calls.verify(second).onStatusChanged(confirmed, OrderStatus.PENDING, OrderStatus.CONFIRMED);
        calls.verify(first).onDriverAssigned(assigned, driver);
        calls.verify(second).onDriverAssigned(assigned, driver);
        verifyNoMoreInteractions(first, second);
    }

    @Test
    void shouldStopBothKindsOfFutureEventsAfterUnregisterAndAllowReregistration() {
        OrderEventPublisher publisher = new OrderEventPublisher();
        OrderObserver removed = mockPort(OrderObserver.class);
        publisher.register(removed);
        publisher.unregister(removed);
        publisher.unregister(removed);
        Order order = assignedOrder();
        Driver driver = driver();

        publisher.publishStatusChanged(order, OrderStatus.PREPARING, OrderStatus.READY);
        publisher.publishDriverAssigned(order, driver);

        verifyNoInteractions(removed);
        publisher.register(removed);
        publisher.publishDriverAssigned(order, driver);
        verify(removed).onDriverAssigned(order, driver);
        verifyNoMoreInteractions(removed);
    }

    @Test
    void shouldUseSnapshotWhenObserverChangesRegistrationsDuringCallback() {
        OrderEventPublisher publisher = new OrderEventPublisher();
        OrderObserver first = mockPort(OrderObserver.class);
        OrderObserver removed = mockPort(OrderObserver.class);
        OrderObserver added = mockPort(OrderObserver.class);
        publisher.register(first);
        publisher.register(removed);
        Order order = orderAt(OrderStatus.CONFIRMED);
        doAnswer(call -> {
            publisher.unregister(removed);
            publisher.register(added);
            return null;
        }).when(first).onStatusChanged(order, OrderStatus.PENDING, OrderStatus.CONFIRMED);

        publisher.publishStatusChanged(order, OrderStatus.PENDING, OrderStatus.CONFIRMED);

        verify(removed).onStatusChanged(order, OrderStatus.PENDING, OrderStatus.CONFIRMED);
        verifyNoInteractions(added);
        publisher.publishStatusChanged(order, OrderStatus.PENDING, OrderStatus.CONFIRMED);
        verify(first, times(2)).onStatusChanged(order, OrderStatus.PENDING, OrderStatus.CONFIRMED);
        verify(added).onStatusChanged(order, OrderStatus.PENDING, OrderStatus.CONFIRMED);
        verifyNoMoreInteractions(first, removed, added);
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    @ResourceLock("order-notification-logger")
    void shouldLogFailureAndContinueBothEventKindsWithoutChangingSuccessfulState(boolean assignment) {
        OrderEventPublisher publisher = new OrderEventPublisher();
        OrderObserver failing = mockPort(OrderObserver.class);
        OrderObserver remaining = mockPort(OrderObserver.class);
        publisher.register(failing);
        publisher.register(remaining);
        Order order = assignedOrder();
        Driver driver = driver();
        RuntimeException failure = new IllegalStateException("Sample delivery failure");
        if (assignment) {
            doThrow(failure).when(failing).onDriverAssigned(order, driver);
        } else {
            doThrow(failure).when(failing).onStatusChanged(order, OrderStatus.PREPARING, OrderStatus.READY);
        }
        Logger logger = Logger.getLogger(OrderEventPublisher.class.getName());
        List<LogRecord> records = new ArrayList<>();
        Handler handler = new Handler() {
            @Override public void publish(LogRecord record) { records.add(record); }
            @Override public void flush() { }
            @Override public void close() { }
        };
        Level oldLevel = logger.getLevel();
        boolean oldParents = logger.getUseParentHandlers();
        logger.addHandler(handler);
        logger.setLevel(Level.ALL);
        logger.setUseParentHandlers(false);
        try {
            if (assignment) {
                assertDoesNotThrow(() -> publisher.publishDriverAssigned(order, driver));
                verify(remaining).onDriverAssigned(order, driver);
            } else {
                assertDoesNotThrow(() -> publisher.publishStatusChanged(order, OrderStatus.PREPARING, OrderStatus.READY));
                verify(remaining).onStatusChanged(order, OrderStatus.PREPARING, OrderStatus.READY);
            }
            assertEquals(1, records.size());
            assertEquals(Level.WARNING, records.getFirst().getLevel());
            assertSame(failure, records.getFirst().getThrown());
            assertEquals(OrderStatus.READY, order.getStatus());
            assertEquals(driver.getId(), order.getAssignedDriverId().orElseThrow());
        } finally {
            logger.removeHandler(handler);
            logger.setLevel(oldLevel);
            logger.setUseParentHandlers(oldParents);
        }
    }

    @Test
    void shouldAllowValidEventsWithNoObserversAndRejectNullRegistrations() {
        OrderEventPublisher publisher = new OrderEventPublisher();

        assertDoesNotThrow(() -> publisher.publishStatusChanged(orderAt(OrderStatus.CONFIRMED),
                OrderStatus.PENDING, OrderStatus.CONFIRMED));
        assertDoesNotThrow(() -> publisher.publishDriverAssigned(assignedOrder(), driver()));
        assertThrows(IllegalArgumentException.class, () -> publisher.register(null));
        assertThrows(IllegalArgumentException.class, () -> publisher.unregister(null));
    }

    @ParameterizedTest
    @MethodSource("com.smartfooddelivery.observer.NotificationTestFixtures#invalidStatusEvents")
    void shouldRejectInvalidStatusEventsBeforeNotifyingObservers(Order order, OrderStatus before, OrderStatus after) {
        OrderEventPublisher publisher = new OrderEventPublisher();
        OrderObserver observer = mockPort(OrderObserver.class);
        publisher.register(observer);

        assertThrows(IllegalArgumentException.class, () -> publisher.publishStatusChanged(order, before, after));
        verifyNoInteractions(observer);
    }

    @ParameterizedTest
    @MethodSource("com.smartfooddelivery.observer.NotificationTestFixtures#invalidAssignmentEvents")
    void shouldRejectInvalidAssignmentEventsBeforeNotifyingObservers(Order order, Driver driver) {
        OrderEventPublisher publisher = new OrderEventPublisher();
        OrderObserver observer = mockPort(OrderObserver.class);
        publisher.register(observer);

        assertThrows(IllegalArgumentException.class, () -> publisher.publishDriverAssigned(order, driver));
        verifyNoInteractions(observer);
    }
}
