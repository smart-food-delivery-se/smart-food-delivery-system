package com.smartfooddelivery.observer;

import com.smartfooddelivery.domain.enums.OrderStatus;
import com.smartfooddelivery.domain.model.Driver;
import com.smartfooddelivery.domain.model.Order;
import com.smartfooddelivery.domain.model.Restaurant;
import com.smartfooddelivery.integration.NotificationSender;
import com.smartfooddelivery.repository.RestaurantRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.Optional;

import static com.smartfooddelivery.observer.NotificationTestFixtures.MANAGER_ID;
import static com.smartfooddelivery.observer.NotificationTestFixtures.RESTAURANT_ID;
import static com.smartfooddelivery.observer.NotificationTestFixtures.assignedOrder;
import static com.smartfooddelivery.observer.NotificationTestFixtures.before;
import static com.smartfooddelivery.observer.NotificationTestFixtures.driver;
import static com.smartfooddelivery.observer.NotificationTestFixtures.mockPort;
import static com.smartfooddelivery.observer.NotificationTestFixtures.orderAt;
import static com.smartfooddelivery.observer.NotificationTestFixtures.restaurant;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

class RestaurantNotificationObserverTest {
    @ParameterizedTest
    @EnumSource(value = OrderStatus.class, names = {"CONFIRMED", "PREPARING", "READY", "CANCELLED"})
    void shouldResolveRestaurantAndNotifyOnlyItsManagerForRelevantStatus(OrderStatus after) {
        NotificationSender sender = mockPort(NotificationSender.class);
        RestaurantRepository restaurants = mockPort(RestaurantRepository.class);
        Restaurant restaurant = restaurant();
        when(restaurants.findById(RESTAURANT_ID)).thenReturn(Optional.of(restaurant));
        OrderObserver observer = new RestaurantNotificationObserver(sender, restaurants);
        Order order = orderAt(after);

        observer.onStatusChanged(order, before(after), after);

        verify(restaurants).findById(RESTAURANT_ID);
        verify(sender).send(MANAGER_ID, "Order " + order.getId() + " status changed from " + before(after) + " to " + after + ".");
        verifyNoMoreInteractions(restaurants, sender);
        assertEquals(after, order.getStatus());
        assertEquals(true, restaurant.isOpen());
    }

    @ParameterizedTest
    @EnumSource(value = OrderStatus.class, names = {"OUT_FOR_DELIVERY", "DELIVERED"})
    void shouldIgnoreIrrelevantStatusesWithoutLookupOrDelivery(OrderStatus after) {
        NotificationSender sender = mockPort(NotificationSender.class);
        RestaurantRepository restaurants = mockPort(RestaurantRepository.class);
        OrderObserver observer = new RestaurantNotificationObserver(sender, restaurants);

        observer.onStatusChanged(orderAt(after), before(after), after);

        verifyNoInteractions(sender, restaurants);
    }

    @Test
    void shouldIgnoreValidatedAssignmentWithoutLookupOrDelivery() {
        NotificationSender sender = mockPort(NotificationSender.class);
        RestaurantRepository restaurants = mockPort(RestaurantRepository.class);
        OrderObserver observer = new RestaurantNotificationObserver(sender, restaurants);

        observer.onDriverAssigned(assignedOrder(), driver());

        verifyNoInteractions(sender, restaurants);
    }

    @Test
    void shouldReportMissingRestaurantWithoutSendingToRestaurantIdOrAnyManager() {
        NotificationSender sender = mockPort(NotificationSender.class);
        RestaurantRepository restaurants = mockPort(RestaurantRepository.class);
        when(restaurants.findById(RESTAURANT_ID)).thenReturn(Optional.empty());
        OrderObserver observer = new RestaurantNotificationObserver(sender, restaurants);

        assertThrows(IllegalStateException.class, () -> observer.onStatusChanged(orderAt(OrderStatus.CONFIRMED),
                OrderStatus.PENDING, OrderStatus.CONFIRMED));
        verify(restaurants).findById(RESTAURANT_ID);
        verifyNoMoreInteractions(restaurants);
        verifyNoInteractions(sender);
    }

    @Test
    void shouldRejectWrongRestaurantReturnedByRepositoryWithoutNotifyingUnrelatedManager() {
        NotificationSender sender = mockPort(NotificationSender.class);
        RestaurantRepository restaurants = mockPort(RestaurantRepository.class);
        Restaurant wrong = new Restaurant(MANAGER_ID, RESTAURANT_ID, "Other Restaurant", restaurant().getLocation(),
                true, restaurant().getMinimumOrderValue(), 10, restaurant().getMenu());
        when(restaurants.findById(RESTAURANT_ID)).thenReturn(Optional.of(wrong));
        OrderObserver observer = new RestaurantNotificationObserver(sender, restaurants);

        assertThrows(IllegalStateException.class, () -> observer.onStatusChanged(orderAt(OrderStatus.READY),
                OrderStatus.PREPARING, OrderStatus.READY));
        verify(restaurants).findById(RESTAURANT_ID);
        verifyNoInteractions(sender);
    }

    @Test
    void shouldPropagateSenderFailureForPublisherToReportWithoutChangingOrder() {
        NotificationSender sender = mockPort(NotificationSender.class);
        RestaurantRepository restaurants = mockPort(RestaurantRepository.class);
        when(restaurants.findById(RESTAURANT_ID)).thenReturn(Optional.of(restaurant()));
        Order order = orderAt(OrderStatus.READY);
        String message = "Order " + order.getId() + " status changed from PREPARING to READY.";
        IllegalStateException failure = new IllegalStateException("Sample channel failure");
        doThrow(failure).when(sender).send(MANAGER_ID, message);
        OrderObserver observer = new RestaurantNotificationObserver(sender, restaurants);

        assertSame(failure, assertThrows(IllegalStateException.class,
                () -> observer.onStatusChanged(order, OrderStatus.PREPARING, OrderStatus.READY)));
        assertEquals(OrderStatus.READY, order.getStatus());
    }

    @ParameterizedTest
    @MethodSource("com.smartfooddelivery.observer.NotificationTestFixtures#invalidStatusEvents")
    void shouldRejectInvalidStatusBeforeLookupOrDelivery(Order order, OrderStatus before, OrderStatus after) {
        NotificationSender sender = mockPort(NotificationSender.class);
        RestaurantRepository restaurants = mockPort(RestaurantRepository.class);
        OrderObserver observer = new RestaurantNotificationObserver(sender, restaurants);

        assertThrows(IllegalArgumentException.class, () -> observer.onStatusChanged(order, before, after));
        verifyNoInteractions(sender, restaurants);
    }

    @ParameterizedTest
    @MethodSource("com.smartfooddelivery.observer.NotificationTestFixtures#invalidAssignmentEvents")
    void shouldRejectInvalidAssignmentBeforeLookupOrDelivery(Order order, Driver driver) {
        NotificationSender sender = mockPort(NotificationSender.class);
        RestaurantRepository restaurants = mockPort(RestaurantRepository.class);
        OrderObserver observer = new RestaurantNotificationObserver(sender, restaurants);

        assertThrows(IllegalArgumentException.class, () -> observer.onDriverAssigned(order, driver));
        verifyNoInteractions(sender, restaurants);
    }

    @Test
    void shouldRejectMissingDependencies() {
        assertThrows(IllegalArgumentException.class,
                () -> new RestaurantNotificationObserver(null, mockPort(RestaurantRepository.class)));
        assertThrows(IllegalArgumentException.class,
                () -> new RestaurantNotificationObserver(mockPort(NotificationSender.class), null));
    }
}
