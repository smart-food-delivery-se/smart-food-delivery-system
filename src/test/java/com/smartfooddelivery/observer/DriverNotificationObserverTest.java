package com.smartfooddelivery.observer;

import com.smartfooddelivery.domain.enums.OrderStatus;
import com.smartfooddelivery.domain.model.Driver;
import com.smartfooddelivery.domain.model.Order;
import com.smartfooddelivery.integration.NotificationSender;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;

import static com.smartfooddelivery.observer.NotificationTestFixtures.DRIVER_ID;
import static com.smartfooddelivery.observer.NotificationTestFixtures.assignedOrder;
import static com.smartfooddelivery.observer.NotificationTestFixtures.before;
import static com.smartfooddelivery.observer.NotificationTestFixtures.driver;
import static com.smartfooddelivery.observer.NotificationTestFixtures.mockPort;
import static com.smartfooddelivery.observer.NotificationTestFixtures.orderAt;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;

class DriverNotificationObserverTest {
    @ParameterizedTest
    @EnumSource(value = OrderStatus.class, names = {"OUT_FOR_DELIVERY", "DELIVERED"})
    void shouldNotifyOnlyStoredAssignedDriverForDispatchAndDelivery(OrderStatus after) {
        NotificationSender sender = mockPort(NotificationSender.class);
        OrderObserver observer = new DriverNotificationObserver(sender);
        Order order = orderAt(after);

        observer.onStatusChanged(order, before(after), after);

        verify(sender).send(DRIVER_ID, "Order " + order.getId() + " status changed to " + after + ".");
        verifyNoMoreInteractions(sender);
        assertEquals(after, order.getStatus());
    }

    @ParameterizedTest
    @EnumSource(value = OrderStatus.class, names = {"CONFIRMED", "PREPARING", "READY", "CANCELLED"})
    void shouldIgnoreIrrelevantStatusesWithoutNotifyingAnyDriver(OrderStatus after) {
        NotificationSender sender = mockPort(NotificationSender.class);
        OrderObserver observer = new DriverNotificationObserver(sender);

        observer.onStatusChanged(orderAt(after), before(after), after);

        verifyNoInteractions(sender);
    }

    @Test
    void shouldNotifyAssignedDriverWithoutChangingAvailabilityOrOrderState() {
        NotificationSender sender = mockPort(NotificationSender.class);
        OrderObserver observer = new DriverNotificationObserver(sender);
        Order order = assignedOrder();
        Driver driver = driver();
        var priorAvailability = driver.getStatus();

        observer.onDriverAssigned(order, driver);

        verify(sender).send(DRIVER_ID, "You are assigned to order " + order.getId() + ".");
        verifyNoMoreInteractions(sender);
        assertEquals(priorAvailability, driver.getStatus());
        assertEquals(OrderStatus.READY, order.getStatus());
    }

    @ParameterizedTest
    @MethodSource("com.smartfooddelivery.observer.NotificationTestFixtures#invalidStatusEvents")
    void shouldRejectInvalidStatusWithoutSending(Order order, OrderStatus before, OrderStatus after) {
        NotificationSender sender = mockPort(NotificationSender.class);
        OrderObserver observer = new DriverNotificationObserver(sender);

        assertThrows(IllegalArgumentException.class, () -> observer.onStatusChanged(order, before, after));
        verifyNoInteractions(sender);
    }

    @ParameterizedTest
    @MethodSource("com.smartfooddelivery.observer.NotificationTestFixtures#invalidAssignmentEvents")
    void shouldRejectMissingOrUnrelatedAssignedDriverWithoutSending(Order order, Driver driver) {
        NotificationSender sender = mockPort(NotificationSender.class);
        OrderObserver observer = new DriverNotificationObserver(sender);

        assertThrows(IllegalArgumentException.class, () -> observer.onDriverAssigned(order, driver));
        verifyNoInteractions(sender);
    }

    @Test
    void shouldRejectMissingSender() {
        assertThrows(IllegalArgumentException.class, () -> new DriverNotificationObserver(null));
    }
}
