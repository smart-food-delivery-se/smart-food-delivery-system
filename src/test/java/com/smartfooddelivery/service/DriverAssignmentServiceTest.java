package com.smartfooddelivery.service;

import com.smartfooddelivery.domain.enums.DriverStatus;
import com.smartfooddelivery.domain.enums.OrderStatus;
import com.smartfooddelivery.domain.model.BicycleDriver;
import com.smartfooddelivery.domain.model.CarDriver;
import com.smartfooddelivery.domain.model.Driver;
import com.smartfooddelivery.domain.model.ElectricVehicleDriver;
import com.smartfooddelivery.domain.model.GeoLocation;
import com.smartfooddelivery.domain.model.MotorcycleDriver;
import com.smartfooddelivery.domain.model.Order;
import com.smartfooddelivery.domain.model.Restaurant;
import com.smartfooddelivery.integration.NotificationSender;
import com.smartfooddelivery.observer.CustomerNotificationObserver;
import com.smartfooddelivery.observer.DriverNotificationObserver;
import com.smartfooddelivery.observer.OrderEventPublisher;
import com.smartfooddelivery.observer.OrderObserver;
import com.smartfooddelivery.observer.RestaurantNotificationObserver;
import com.smartfooddelivery.repository.DriverRepository;
import com.smartfooddelivery.repository.OrderRepository;
import com.smartfooddelivery.repository.RestaurantRepository;
import com.smartfooddelivery.strategy.driver.DriverSelectionStrategy;
import com.smartfooddelivery.strategy.driver.FastestDriverStrategy;
import com.smartfooddelivery.strategy.driver.NearestDriverStrategy;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.ResourceLock;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InOrder;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.UUID;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.LogRecord;
import java.util.logging.Logger;
import java.util.stream.Stream;

import static com.smartfooddelivery.support.PricingPaymentDriverFixtures.ORDER_ID;
import static com.smartfooddelivery.support.PricingPaymentDriverFixtures.OTHER_ID;
import static com.smartfooddelivery.support.PricingPaymentDriverFixtures.RESTAURANT_ID;
import static com.smartfooddelivery.support.PricingPaymentDriverFixtures.mockPort;
import static com.smartfooddelivery.support.PricingPaymentDriverFixtures.order;
import static com.smartfooddelivery.support.PricingPaymentDriverFixtures.restaurant;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

class DriverAssignmentServiceTest {
    private static final UUID DRIVER_ID = new UUID(0, 2401);
    private static final UUID SECOND_DRIVER_ID = new UUID(0, 2402);
    private static final GeoLocation PICKUP = new GeoLocation(0, 0);
    private static final GeoLocation DESTINATION = new GeoLocation(0, 0.02);
    private static final GeoLocation DRIVER_LOCATION = new GeoLocation(0, 0.01);

    private OrderRepository orders;
    private DriverRepository drivers;
    private RestaurantRepository restaurants;
    private DriverSelectionStrategy selection;
    private OrderEventPublisher events;
    private DriverAssignmentService service;

    @BeforeEach
    void setUp() {
        orders = mockPort(OrderRepository.class);
        drivers = mockPort(DriverRepository.class);
        restaurants = mockPort(RestaurantRepository.class);
        selection = mockPort(DriverSelectionStrategy.class);
        events = mock(OrderEventPublisher.class);
        service = new DriverAssignmentService(orders, drivers, restaurants, selection, events);
    }

    @Test
    void shouldAssignOnlySelectedEligibleDriverAndPublishAfterBothSaves() {
        Order order = readyOrder();
        Restaurant restaurant = restaurant();
        givenOrder(order, restaurant);
        Driver first = car(DRIVER_ID, 3);
        Driver second = car(SECOND_DRIVER_ID, 3);
        Driver busy = car(OTHER_ID, 3);
        busy.markBusy();
        Driver insufficientCapacity = car(RESTAURANT_ID, 2);
        List<Driver> repositoryDrivers = new ArrayList<>(List.of(busy, first, insufficientCapacity, second));
        when(drivers.findAll()).thenReturn(repositoryDrivers);
        when(selection.selectDriver(order, restaurant, List.of(first, second))).thenReturn(Optional.of(second));
        doAnswer(call -> {
            assertEquals(second.getId(), order.getAssignedDriverId().orElseThrow());
            assertEquals(DriverStatus.BUSY, second.getStatus());
            verifyNoInteractions(events);
            return null;
        }).when(orders).save(order);
        doAnswer(call -> {
            verifyNoInteractions(events);
            return null;
        }).when(drivers).save(second);

        Driver result = service.assignDriver(ORDER_ID);

        assertSame(second, result);
        assertEquals(OrderStatus.READY, order.getStatus());
        assertEquals(DriverStatus.AVAILABLE, first.getStatus());
        assertEquals(DriverStatus.AVAILABLE, insufficientCapacity.getStatus());
        assertEquals(DriverStatus.BUSY, busy.getStatus());
        assertSame(DRIVER_LOCATION, second.getCurrentLocation());
        assertEquals(List.of(busy, first, insufficientCapacity, second), repositoryDrivers);
        InOrder calls = inOrder(orders, restaurants, drivers, selection, events);
        calls.verify(orders).findById(ORDER_ID);
        calls.verify(restaurants).findById(RESTAURANT_ID);
        calls.verify(drivers).findAll();
        calls.verify(selection).selectDriver(order, restaurant, List.of(first, second));
        calls.verify(orders).save(order);
        calls.verify(drivers).save(second);
        calls.verify(events).publishDriverAssigned(order, second);
        verifyNoMoreInteractions(orders, restaurants, drivers, selection, events);
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("vehicleCases")
    void shouldUseRealVehicleRulesForEligibilityAndExactBoundaries(String scenario, Driver candidate, boolean eligible) {
        Order order = readyOrder();
        Restaurant restaurant = restaurant();
        givenOrder(order, restaurant);
        when(drivers.findAll()).thenReturn(List.of(candidate));
        if (eligible) {
            when(selection.selectDriver(order, restaurant, List.of(candidate))).thenReturn(Optional.of(candidate));
        }

        if (eligible) {
            assertSame(candidate, service.assignDriver(ORDER_ID));
            assertEquals(candidate.getId(), order.getAssignedDriverId().orElseThrow());
            assertEquals(DriverStatus.BUSY, candidate.getStatus());
            verify(selection).selectDriver(order, restaurant, List.of(candidate));
            verify(orders).save(order);
            verify(drivers).save(candidate);
            verify(events).publishDriverAssigned(order, candidate);
        } else {
            assertThrows(IllegalStateException.class, () -> service.assignDriver(ORDER_ID));
            assertTrue(order.getAssignedDriverId().isEmpty());
            assertEquals(DriverStatus.AVAILABLE, candidate.getStatus());
            verifyNoInteractions(selection);
            assertNoWritesOrNotifications();
        }
        assertEquals(OrderStatus.READY, order.getStatus());
    }

    @Test
    void shouldPassOnlyAvailableEligibleMixedVehicleTypesInRepositoryOrder() {
        Order order = readyOrder();
        Restaurant restaurant = restaurant();
        givenOrder(order, restaurant);
        Driver busy = car(new UUID(0, 2410), 3);
        busy.markBusy();
        Driver bicycle = new BicycleDriver(new UUID(0, 2411), "Bicycle", DRIVER_LOCATION, 15, 0);
        Driver car = car(new UUID(0, 2412), 3);
        Driver smallCar = car(new UUID(0, 2413), 2);
        Driver motorcycle = new MotorcycleDriver(new UUID(0, 2414), "Motorcycle", DRIVER_LOCATION, 40, 10);
        Driver lowEv = new ElectricVehicleDriver(new UUID(0, 2415), "EV", DRIVER_LOCATION, 50, 0);
        Driver ev = new ElectricVehicleDriver(new UUID(0, 2416), "EV", DRIVER_LOCATION, 50, 10);
        List<Driver> all = List.of(busy, bicycle, car, smallCar, motorcycle, lowEv, ev);
        List<Driver> expected = List.of(car, motorcycle, ev);
        when(drivers.findAll()).thenReturn(all);
        when(selection.selectDriver(order, restaurant, expected)).thenReturn(Optional.of(motorcycle));

        assertSame(motorcycle, service.assignDriver(ORDER_ID));

        verify(selection).selectDriver(order, restaurant, expected);
        for (Driver candidate : all) {
            assertEquals(candidate == motorcycle || candidate == busy ? DriverStatus.BUSY : DriverStatus.AVAILABLE,
                    candidate.getStatus());
        }
        assertEquals(10, ((ElectricVehicleDriver) ev).getRemainingRangeKm());
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void shouldRejectEmptyRepositoryOrAllBusyDriversBeforeSelection(boolean allBusy) {
        Order order = readyOrder();
        givenOrder(order, restaurant());
        Driver first = car(DRIVER_ID, 3);
        Driver second = car(SECOND_DRIVER_ID, 3);
        first.markBusy();
        second.markBusy();
        when(drivers.findAll()).thenReturn(allBusy ? List.of(first, second) : List.of());

        assertThrows(IllegalStateException.class, () -> service.assignDriver(ORDER_ID));

        assertTrue(order.getAssignedDriverId().isEmpty());
        assertEquals(DriverStatus.BUSY, first.getStatus());
        assertEquals(DriverStatus.BUSY, second.getStatus());
        verifyNoInteractions(selection);
        assertNoWritesOrNotifications();
    }

    @ParameterizedTest
    @ValueSource(strings = {"empty", "null", "outside", "ineligible", "busy", "replacement"})
    void shouldRejectInvalidSelectionWithoutChangingOrderOrDrivers(String outcome) {
        Order order = readyOrder();
        Restaurant restaurant = restaurant();
        givenOrder(order, restaurant);
        Driver eligible = car(DRIVER_ID, 3);
        Driver ineligible = car(SECOND_DRIVER_ID, 2);
        Driver busy = car(OTHER_ID, 3);
        busy.markBusy();
        when(drivers.findAll()).thenReturn(List.of(eligible, ineligible, busy));
        Optional<Driver> result = switch (outcome) {
            case "empty" -> Optional.empty();
            case "null" -> null;
            case "outside" -> Optional.of(car(new UUID(0, 2499), 3));
            case "ineligible" -> Optional.of(ineligible);
            case "busy" -> Optional.of(busy);
            case "replacement" -> Optional.of(car(DRIVER_ID, 3));
            default -> throw new IllegalArgumentException("Unknown test case");
        };
        when(selection.selectDriver(order, restaurant, List.of(eligible))).thenReturn(result);

        assertThrows(IllegalStateException.class, () -> service.assignDriver(ORDER_ID));

        assertTrue(order.getAssignedDriverId().isEmpty());
        assertEquals(DriverStatus.AVAILABLE, eligible.getStatus());
        assertEquals(DriverStatus.AVAILABLE, ineligible.getStatus());
        assertEquals(DriverStatus.BUSY, busy.getStatus());
        verify(selection).selectDriver(order, restaurant, List.of(eligible));
        assertNoWritesOrNotifications();
    }

    @Test
    void shouldPropagateSelectionExceptionBeforeChangingState() {
        Order order = readyOrder();
        Restaurant restaurant = restaurant();
        givenOrder(order, restaurant);
        Driver candidate = car(DRIVER_ID, 3);
        when(drivers.findAll()).thenReturn(List.of(candidate));
        IllegalStateException failure = new IllegalStateException("Sample selection failure");
        when(selection.selectDriver(order, restaurant, List.of(candidate))).thenThrow(failure);

        assertSame(failure, assertThrows(IllegalStateException.class, () -> service.assignDriver(ORDER_ID)));

        assertEquals(DriverStatus.AVAILABLE, candidate.getStatus());
        assertTrue(order.getAssignedDriverId().isEmpty());
        assertNoWritesOrNotifications();
    }

    @Test
    void shouldRecheckAvailabilityIfItChangesDuringSelection() {
        Order order = readyOrder();
        Restaurant restaurant = restaurant();
        givenOrder(order, restaurant);
        Driver candidate = car(DRIVER_ID, 3);
        when(drivers.findAll()).thenReturn(List.of(candidate));
        when(selection.selectDriver(order, restaurant, List.of(candidate))).thenAnswer(call -> {
            candidate.markBusy(); // Simulates an availability change outside this service.
            return Optional.of(candidate);
        });

        assertThrows(IllegalStateException.class, () -> service.assignDriver(ORDER_ID));

        assertTrue(order.getAssignedDriverId().isEmpty());
        assertEquals(DriverStatus.BUSY, candidate.getStatus());
        assertNoWritesOrNotifications();
    }

    @ParameterizedTest
    @EnumSource(value = OrderStatus.class, names = {"PENDING", "CONFIRMED", "PREPARING", "OUT_FOR_DELIVERY", "DELIVERED", "CANCELLED"})
    void shouldRejectEveryIneligibleLifecycleStateBeforeInspectingCandidates(OrderStatus status) {
        Order order = orderAt(status);
        Optional<UUID> originalAssignment = order.getAssignedDriverId();
        when(orders.findById(ORDER_ID)).thenReturn(Optional.of(order));

        assertThrows(IllegalStateException.class, () -> service.assignDriver(ORDER_ID));

        assertEquals(status, order.getStatus());
        assertEquals(originalAssignment, order.getAssignedDriverId());
        verify(orders).findById(ORDER_ID);
        verifyNoMoreInteractions(orders);
        verifyNoInteractions(restaurants, drivers, selection, events);
    }

    @Test
    void shouldRejectAlreadyAssignedReadyOrderWithoutReplacingDriver() {
        Order order = readyOrder();
        order.assignDriver(SECOND_DRIVER_ID);
        when(orders.findById(ORDER_ID)).thenReturn(Optional.of(order));

        assertThrows(IllegalStateException.class, () -> service.assignDriver(ORDER_ID));

        assertEquals(SECOND_DRIVER_ID, order.getAssignedDriverId().orElseThrow());
        verifyNoInteractions(restaurants, drivers, selection, events);
        verify(orders, never()).save(any(Order.class));
    }

    @Test
    void shouldRejectNullOrderIdWithoutCallingCollaborators() {
        assertThrows(IllegalArgumentException.class, () -> service.assignDriver(null));
        verifyNoInteractions(orders, restaurants, drivers, selection, events);
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void shouldRejectMissingOrderOrRestaurantBeforeCandidateLookup(boolean missingRestaurant) {
        Order order = readyOrder();
        when(orders.findById(ORDER_ID)).thenReturn(missingRestaurant ? Optional.of(order) : Optional.empty());
        if (missingRestaurant) {
            when(restaurants.findById(RESTAURANT_ID)).thenReturn(Optional.empty());
        }

        assertThrows(NoSuchElementException.class, () -> service.assignDriver(ORDER_ID));

        assertTrue(order.getAssignedDriverId().isEmpty());
        verify(orders).findById(ORDER_ID);
        verifyNoMoreInteractions(orders);
        if (missingRestaurant) {
            verify(restaurants).findById(RESTAURANT_ID);
            verifyNoMoreInteractions(restaurants);
        } else {
            verifyNoInteractions(restaurants);
        }
        verifyNoInteractions(drivers, selection, events);
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void shouldRejectRepositoryReturningOrderOrRestaurantWithWrongIdentity(boolean wrongRestaurant) {
        Order order = readyOrder();
        if (wrongRestaurant) {
            givenOrder(order, restaurant(OTHER_ID, PICKUP));
        } else {
            when(orders.findById(OTHER_ID)).thenReturn(Optional.of(order));
        }

        assertThrows(IllegalStateException.class, () -> service.assignDriver(wrongRestaurant ? ORDER_ID : OTHER_ID));

        assertTrue(order.getAssignedDriverId().isEmpty());
        verifyNoInteractions(drivers, selection, events);
        verify(orders, never()).save(any(Order.class));
    }

    @Test
    void shouldRejectMissingDeliveryLocationBeforeDriverLookup() {
        Order order = order(false, null, "10", 3);
        order.transitionTo(OrderStatus.CONFIRMED);
        order.transitionTo(OrderStatus.PREPARING);
        order.transitionTo(OrderStatus.READY);
        givenOrder(order, restaurant());

        assertThrows(IllegalArgumentException.class, () -> service.assignDriver(ORDER_ID));

        assertTrue(order.getAssignedDriverId().isEmpty());
        verifyNoInteractions(drivers, selection, events);
        verify(orders, never()).save(any(Order.class));
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void shouldRejectNullCandidateListOrNullRepositoryEntryWithoutWrites(boolean nullEntry) {
        Order order = readyOrder();
        givenOrder(order, restaurant());
        when(drivers.findAll()).thenReturn(nullEntry ? Arrays.asList((Driver) null) : null);

        assertThrows(IllegalStateException.class, () -> service.assignDriver(ORDER_ID));

        assertTrue(order.getAssignedDriverId().isEmpty());
        verifyNoInteractions(selection);
        assertNoWritesOrNotifications();
    }

    @ParameterizedTest
    @ValueSource(strings = {"order", "restaurant", "drivers"})
    void shouldPropagateLookupFailuresWithoutMutatingOrPersisting(String failingRepository) {
        Order order = readyOrder();
        givenOrder(order, restaurant());
        IllegalStateException failure = new IllegalStateException("Sample lookup failure");
        switch (failingRepository) {
            case "order" -> when(orders.findById(ORDER_ID)).thenThrow(failure);
            case "restaurant" -> when(restaurants.findById(RESTAURANT_ID)).thenThrow(failure);
            case "drivers" -> when(drivers.findAll()).thenThrow(failure);
            default -> throw new IllegalArgumentException("Unknown test case");
        }

        assertSame(failure, assertThrows(IllegalStateException.class, () -> service.assignDriver(ORDER_ID)));

        assertTrue(order.getAssignedDriverId().isEmpty());
        verifyNoInteractions(selection);
        assertNoWritesOrNotifications();
        verify(orders).findById(ORDER_ID);
        if (!failingRepository.equals("order")) {
            verify(restaurants).findById(RESTAURANT_ID);
        }
        if (failingRepository.equals("drivers")) {
            verify(drivers).findAll();
        }
        verifyNoMoreInteractions(orders, restaurants, drivers);
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void shouldPropagateEitherSaveFailureWithoutEventRetryOrRollback(boolean driverSaveFails) {
        Order order = readyOrder();
        Restaurant restaurant = restaurant();
        givenOrder(order, restaurant);
        Driver candidate = car(DRIVER_ID, 3);
        when(drivers.findAll()).thenReturn(List.of(candidate));
        when(selection.selectDriver(order, restaurant, List.of(candidate))).thenReturn(Optional.of(candidate));
        IllegalStateException failure = new IllegalStateException("Sample save failure");
        if (driverSaveFails) {
            doThrow(failure).when(drivers).save(candidate);
        } else {
            doThrow(failure).when(orders).save(order);
        }

        assertSame(failure, assertThrows(IllegalStateException.class, () -> service.assignDriver(ORDER_ID)));

        // The approved policy retains shared-object mutations even when saving fails.
        assertEquals(DRIVER_ID, order.getAssignedDriverId().orElseThrow());
        assertEquals(DriverStatus.BUSY, candidate.getStatus());
        assertEquals(OrderStatus.READY, order.getStatus());
        InOrder calls = inOrder(orders, drivers);
        calls.verify(orders).findById(ORDER_ID);
        calls.verify(drivers).findAll();
        calls.verify(orders).save(order);
        if (driverSaveFails) {
            calls.verify(drivers).save(candidate);
        }
        verifyNoMoreInteractions(orders, drivers);
        verifyNoInteractions(events);
    }

    @ParameterizedTest
    @MethodSource("realSelections")
    void shouldIntegrateBothRealSelectionStrategiesWithoutDuplicatingTheirRanking(DriverSelectionStrategy strategy, boolean chooseFarther) {
        Order order = order(false, new GeoLocation(0, 1), "10", 3);
        order.transitionTo(OrderStatus.CONFIRMED);
        order.transitionTo(OrderStatus.PREPARING);
        order.transitionTo(OrderStatus.READY);
        givenOrder(order, restaurant());
        Driver nearSlow = new CarDriver(DRIVER_ID, "Near", new GeoLocation(0, 0.01), 10, 3);
        Driver farFast = new CarDriver(SECOND_DRIVER_ID, "Far", new GeoLocation(0, 0.1), 20, 3);
        when(drivers.findAll()).thenReturn(List.of(nearSlow, farFast));
        DriverAssignmentService realSelectionService = new DriverAssignmentService(orders, drivers, restaurants, strategy, events);

        Driver result = realSelectionService.assignDriver(ORDER_ID);

        Driver expected = chooseFarther ? farFast : nearSlow;
        Driver other = chooseFarther ? nearSlow : farFast;
        assertSame(expected, result);
        assertEquals(expected.getId(), order.getAssignedDriverId().orElseThrow());
        assertEquals(DriverStatus.BUSY, expected.getStatus());
        assertEquals(DriverStatus.AVAILABLE, other.getStatus());
        verify(events).publishDriverAssigned(order, expected);
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 1, 2, 3, 4})
    void shouldRejectEachMissingConstructorDependency(int missing) {
        assertThrows(IllegalArgumentException.class, () -> new DriverAssignmentService(
                missing == 0 ? null : orders, missing == 1 ? null : drivers,
                missing == 2 ? null : restaurants, missing == 3 ? null : selection,
                missing == 4 ? null : events));
        verifyNoInteractions(orders, drivers, restaurants, selection, events);
    }

    static Stream<Arguments> realSelections() {
        return Stream.of(Arguments.of(new NearestDriverStrategy(), false), Arguments.of(new FastestDriverStrategy(), true));
    }

    @Test
    @ResourceLock("order-notification-logger")
    void shouldKeepPersistedAssignmentAndNotifyCorrectRecipientsWhenAnotherObserverFails() {
        Order order = readyOrder();
        Restaurant restaurant = restaurant();
        givenOrder(order, restaurant);
        Driver candidate = car(DRIVER_ID, 3);
        when(drivers.findAll()).thenReturn(List.of(candidate));
        when(selection.selectDriver(order, restaurant, List.of(candidate))).thenReturn(Optional.of(candidate));
        NotificationSender sender = mockPort(NotificationSender.class);
        OrderObserver failing = mockPort(OrderObserver.class);
        IllegalStateException deliveryFailure = new IllegalStateException("Sample observer failure");
        doAnswer(call -> {
            // Verify persistence already happened before the first observer is invoked.
            verify(orders).save(order);
            verify(drivers).save(candidate);
            throw deliveryFailure;
        }).when(failing).onDriverAssigned(order, candidate);
        OrderEventPublisher publisher = new OrderEventPublisher();
        publisher.register(failing);
        publisher.register(new CustomerNotificationObserver(sender));
        publisher.register(new DriverNotificationObserver(sender));
        publisher.register(new RestaurantNotificationObserver(sender, restaurants));
        DriverAssignmentService notifyingService = new DriverAssignmentService(orders, drivers, restaurants, selection, publisher);
        Logger logger = Logger.getLogger(OrderEventPublisher.class.getName());
        List<LogRecord> records = new ArrayList<>();
        Handler handler = new Handler() {
            @Override public void publish(LogRecord record) { records.add(record); }
            @Override public void flush() { }
            @Override public void close() { }
        };
        Level previousLevel = logger.getLevel();
        boolean previousParents = logger.getUseParentHandlers();
        logger.addHandler(handler);
        logger.setLevel(Level.ALL);
        logger.setUseParentHandlers(false);
        try {
            Driver assigned = assertDoesNotThrow(() -> notifyingService.assignDriver(ORDER_ID));

            assertSame(candidate, assigned);
            assertEquals(DRIVER_ID, order.getAssignedDriverId().orElseThrow());
            assertEquals(DriverStatus.BUSY, assigned.getStatus());
            assertEquals(1, records.size());
            assertEquals(Level.WARNING, records.getFirst().getLevel());
            assertSame(deliveryFailure, records.getFirst().getThrown());
            verify(failing).onDriverAssigned(order, candidate);
            verify(sender).send(order.getCustomerId(), "Driver " + DRIVER_ID + " assigned to order " + ORDER_ID + ".");
            verify(sender).send(DRIVER_ID, "You are assigned to order " + ORDER_ID + ".");
            verifyNoMoreInteractions(sender, failing);
            verify(restaurants).findById(RESTAURANT_ID);
            verifyNoMoreInteractions(restaurants); // Restaurant observer must ignore assignment events.
            verifyNoInteractions(events);
        } finally {
            logger.removeHandler(handler);
            logger.setLevel(previousLevel);
            logger.setUseParentHandlers(previousParents);
        }
    }

    private void givenOrder(Order order, Restaurant restaurant) {
        when(orders.findById(ORDER_ID)).thenReturn(Optional.of(order));
        when(restaurants.findById(RESTAURANT_ID)).thenReturn(Optional.of(restaurant));
    }

    private void assertNoWritesOrNotifications() {
        verify(orders, never()).save(any(Order.class));
        verify(drivers, never()).save(any(Driver.class));
        verifyNoInteractions(events);
    }

    private static Driver car(UUID id, int capacity) {
        return new CarDriver(id, "Sample Car Driver", DRIVER_LOCATION, 30, capacity);
    }

    private static Order readyOrder() {
        return orderAt(OrderStatus.READY);
    }

    private static Order orderAt(OrderStatus target) {
        Order order = order(false, DESTINATION, "10", 3);
        if (target == OrderStatus.CANCELLED) {
            order.cancel();
            return order;
        }
        for (OrderStatus next : List.of(OrderStatus.CONFIRMED, OrderStatus.PREPARING, OrderStatus.READY,
                OrderStatus.OUT_FOR_DELIVERY, OrderStatus.DELIVERED)) {
            if (order.getStatus() == target) {
                break;
            }
            if (next == OrderStatus.OUT_FOR_DELIVERY) {
                order.assignDriver(DRIVER_ID);
            }
            order.transitionTo(next);
        }
        return order;
    }

    static Stream<Arguments> vehicleCases() {
        double deliveryKm = PICKUP.distanceKmTo(DESTINATION);
        double fullRouteKm = DRIVER_LOCATION.distanceKmTo(PICKUP) + deliveryKm;
        return Stream.of(
                Arguments.of("bicycle exact distance boundary", new BicycleDriver(DRIVER_ID, "Bicycle", DRIVER_LOCATION, 15, deliveryKm), true),
                Arguments.of("bicycle below distance boundary", new BicycleDriver(DRIVER_ID, "Bicycle", DRIVER_LOCATION, 15, Math.nextDown(deliveryKm)), false),
                Arguments.of("motorcycle exact distance boundary", new MotorcycleDriver(DRIVER_ID, "Motorcycle", DRIVER_LOCATION, 40, deliveryKm), true),
                Arguments.of("motorcycle below distance boundary", new MotorcycleDriver(DRIVER_ID, "Motorcycle", DRIVER_LOCATION, 40, Math.nextDown(deliveryKm)), false),
                Arguments.of("car exact quantity capacity", car(DRIVER_ID, 3), true),
                Arguments.of("car insufficient quantity capacity", car(DRIVER_ID, 2), false),
                Arguments.of("EV exact full-route range", new ElectricVehicleDriver(DRIVER_ID, "EV", DRIVER_LOCATION, 50, fullRouteKm), true),
                Arguments.of("EV insufficient full-route range", new ElectricVehicleDriver(DRIVER_ID, "EV", DRIVER_LOCATION, 50, Math.nextDown(fullRouteKm)), false));
    }
}
