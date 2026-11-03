package com.smartfooddelivery.observer;

import com.smartfooddelivery.domain.enums.OrderStatus;
import com.smartfooddelivery.domain.model.Driver;
import com.smartfooddelivery.domain.model.Order;
import com.smartfooddelivery.integration.NotificationSender;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;

import static com.smartfooddelivery.observer.NotificationTestFixtures.CUSTOMER_ID;
import static com.smartfooddelivery.observer.NotificationTestFixtures.assignedOrder;
import static com.smartfooddelivery.observer.NotificationTestFixtures.before;
import static com.smartfooddelivery.observer.NotificationTestFixtures.driver;
import static com.smartfooddelivery.observer.NotificationTestFixtures.mockPort;
import static com.smartfooddelivery.observer.NotificationTestFixtures.orderAt;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;

class CustomerNotificationObserverTest {
    @Test
    void shouldNotifyCorrectCustomerWhenDriverIsAssigned() {
        NotificationSender sender = mockPort(NotificationSender.class);
        OrderObserver observer = new CustomerNotificationObserver(sender);
        Order order = assignedOrder();
        Driver driver = driver();

        observer.onDriverAssigned(order, driver);

        verify(sender).send(CUSTOMER_ID,
                "Driver " + driver.getId() + " assigned to order " + order.getId() + ".");
        verifyNoMoreInteractions(sender);
        assertEquals(OrderStatus.READY, order.getStatus());
    }

    @ParameterizedTest
    @EnumSource(value = OrderStatus.class, names = {"CONFIRMED", "PREPARING", "READY", "OUT_FOR_DELIVERY", "DELIVERED", "CANCELLED"})
    void shouldNotifyOnlyOwningCustomerForEveryCompletedStatusChange(OrderStatus after) {
        NotificationSender sender = mockPort(NotificationSender.class);
        OrderObserver observer = new CustomerNotificationObserver(sender);
        Order order = orderAt(after);

        observer.onStatusChanged(order, before(after), after);

        verify(sender).send(CUSTOMER_ID,
                "Order " + order.getId() + " status changed from " + before(after) + " to " + after + ".");
        verifyNoMoreInteractions(sender);
        assertEquals(after, order.getStatus());
    }

    @Test
    void shouldNotifyCustomerOfAssignedDriverAndPropagateSenderFailureToPublisher() {
        NotificationSender sender = mockPort(NotificationSender.class);
        OrderObserver observer = new CustomerNotificationObserver(sender);
        Order order = assignedOrder();
        Driver driver = driver();
        String message = "Driver " + driver.getId() + " assigned to order " + order.getId() + ".";
        IllegalStateException failure = new IllegalStateException("Sample channel failure");
        doThrow(failure).when(sender).send(CUSTOMER_ID, message);

        assertSame(failure, assertThrows(IllegalStateException.class, () -> observer.onDriverAssigned(order, driver)));
        verify(sender).send(CUSTOMER_ID, message);
        verifyNoMoreInteractions(sender);
        assertEquals(driver.getId(), order.getAssignedDriverId().orElseThrow());
    }

    @ParameterizedTest
    @MethodSource("com.smartfooddelivery.observer.NotificationTestFixtures#invalidStatusEvents")
    void shouldRejectInvalidStatusWithoutSending(Order order, OrderStatus before, OrderStatus after) {
        NotificationSender sender = mockPort(NotificationSender.class);
        OrderObserver observer = new CustomerNotificationObserver(sender);

        assertThrows(IllegalArgumentException.class, () -> observer.onStatusChanged(order, before, after));
        verifyNoInteractions(sender);
    }

    @ParameterizedTest
    @MethodSource("com.smartfooddelivery.observer.NotificationTestFixtures#invalidAssignmentEvents")
    void shouldRejectInvalidAssignmentWithoutSending(Order order, Driver driver) {
        NotificationSender sender = mockPort(NotificationSender.class);
        OrderObserver observer = new CustomerNotificationObserver(sender);

        assertThrows(IllegalArgumentException.class, () -> observer.onDriverAssigned(order, driver));
        verifyNoInteractions(sender);
    }

    @Test
    void shouldRejectMissingSender() {
        assertThrows(IllegalArgumentException.class, () -> new CustomerNotificationObserver(null));
    }
}
