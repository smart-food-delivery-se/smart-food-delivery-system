package com.smartfooddelivery.service;

import com.smartfooddelivery.domain.enums.OrderStatus;
import com.smartfooddelivery.domain.model.Customer;
import com.smartfooddelivery.domain.model.DeliveryAddress;
import com.smartfooddelivery.domain.model.ExpressOrder;
import com.smartfooddelivery.domain.model.GeoLocation;
import com.smartfooddelivery.domain.model.Manager;
import com.smartfooddelivery.domain.model.Menu;
import com.smartfooddelivery.domain.model.MenuItem;
import com.smartfooddelivery.domain.model.Order;
import com.smartfooddelivery.domain.model.OrderItem;
import com.smartfooddelivery.domain.model.Payment;
import com.smartfooddelivery.domain.model.PriceBreakdown;
import com.smartfooddelivery.domain.model.Restaurant;
import com.smartfooddelivery.domain.model.ScheduledOrder;
import com.smartfooddelivery.domain.model.StandardOrder;
import com.smartfooddelivery.observer.OrderEventPublisher;
import com.smartfooddelivery.repository.OrderRepository;
import com.smartfooddelivery.repository.RestaurantRepository;
import com.smartfooddelivery.repository.UserRepository;
import com.smartfooddelivery.strategy.delivery.DistanceBasedDeliveryFeeStrategy;
import com.smartfooddelivery.strategy.pricing.DynamicPricingStrategy;
import com.smartfooddelivery.strategy.pricing.ExpressPricingStrategy;
import com.smartfooddelivery.strategy.pricing.NormalPricingStrategy;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InOrder;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.UUID;

import static com.smartfooddelivery.support.PricingPaymentDriverFixtures.mockPort;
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

class OrderServiceTest {
    private static final UUID ORDER = new UUID(0, 1801);
    private static final UUID CUSTOMER = new UUID(0, 1802);
    private static final UUID RESTAURANT = new UUID(0, 1803);
    private static final UUID ITEM = new UUID(0, 1804);
    private static final UUID OTHER = new UUID(0, 1805);
    private static final Instant AT = Instant.parse("2026-01-01T12:00:00Z");
    private static final Clock CLOCK = Clock.fixed(AT, ZoneOffset.UTC);
    private static final String HASH = "pbkdf2-sha256$600000$AAECAwQFBgcICQoLDA0ODw$"
            + "MqveIaQM7TaSspiZyG3r3aNZhwr6IYV9GJ97Rwo68EM";
    private UserRepository users;
    private RestaurantRepository restaurants;
    private OrderRepository orders;
    private DeliveryPolicyService policy;
    private PricingService pricing;
    private OrderEventPublisher events;
    private OrderService service;
    private Restaurant restaurant;
    private DynamicPricingStrategy normal;

    @BeforeEach
    void setUp() {
        users = mockPort(UserRepository.class);
        restaurants = mockPort(RestaurantRepository.class);
        orders = mockPort(OrderRepository.class);
        policy = mock(DeliveryPolicyService.class);
        pricing = mock(PricingService.class);
        events = mock(OrderEventPublisher.class);
        service = new OrderService(users, restaurants, orders, policy, pricing, events, CLOCK);
        restaurant = restaurant(RESTAURANT, BigDecimal.ZERO, 5);
        normal = new NormalPricingStrategy();
    }

    @ParameterizedTest
    @ValueSource(strings = {"standard", "express", "scheduled"})
    void shouldPreserveSubtypePriceAndPersistPendingDraftWithoutPublishingCreationAsAChange(String type) {
        Order draft = draft(type);
        givenPlacement();
        DynamicPricingStrategy strategy = type.equals("express")
                ? new ExpressPricingStrategy(new BigDecimal("3")) : normal;
        PriceBreakdown bill = new PriceBreakdown(new BigDecimal("20"), BigDecimal.ONE, BigDecimal.ZERO, BigDecimal.ZERO);
        when(pricing.calculatePrice(draft, restaurant, strategy)).thenReturn(bill);
        doAnswer(call -> {
            assertSame(bill, draft.getPriceBreakdown().orElseThrow());
            assertEquals(OrderStatus.PENDING, draft.getStatus());
            return null;
        }).when(orders).save(draft);

        assertSame(draft, service.placeOrder(draft, strategy));

        InOrder sequence = inOrder(users, restaurants, policy, pricing, orders);
        sequence.verify(orders).findById(ORDER);
        sequence.verify(users).findById(CUSTOMER);
        sequence.verify(restaurants).findById(RESTAURANT);
        sequence.verify(policy).validate(draft, restaurant);
        sequence.verify(pricing).calculatePrice(draft, restaurant, strategy);
        sequence.verify(orders).save(draft);
        verifyNoMoreInteractions(users, restaurants, policy, pricing, orders);
        verifyNoInteractions(events);
    }

    @ParameterizedTest
    @ValueSource(strings = {"standard", "express", "scheduled"})
    void shouldIntegrateRealPolicyAndPricingExactlyOnce(String type) {
        givenPlacement();
        Order draft = draft(type);
        OrderService realCalculations = new OrderService(users, restaurants, orders, new DeliveryPolicyService(),
                new PricingService(new DistanceBasedDeliveryFeeStrategy(BigDecimal.ONE, BigDecimal.ZERO), CLOCK), events, CLOCK);
        DynamicPricingStrategy strategy = type.equals("express") ? new ExpressPricingStrategy(new BigDecimal("3")) : normal;

        Order result = realCalculations.placeOrder(draft, strategy);

        assertSame(draft, result);
        assertEquals(new BigDecimal(type.equals("express") ? "24.00" : "21.00"),
                result.getPriceBreakdown().orElseThrow().getTotal());
        verify(orders).save(draft);
        verifyNoInteractions(events);
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 1, 2, 3, 4, 5, 6})
    void shouldRejectEachMissingConstructorDependency(int missing) {
        assertThrows(IllegalArgumentException.class, () -> new OrderService(missing == 0 ? null : users,
                missing == 1 ? null : restaurants, missing == 2 ? null : orders, missing == 3 ? null : policy,
                missing == 4 ? null : pricing, missing == 5 ? null : events, missing == 6 ? null : CLOCK));
    }

    @Test
    void shouldRejectNullDraftOrStrategyWithoutInteractions() {
        assertThrows(IllegalArgumentException.class, () -> service.placeOrder(null, normal));
        assertThrows(IllegalArgumentException.class, () -> service.placeOrder(draft("standard"), null));
        verifyNoInteractions(users, restaurants, orders, policy, pricing, events);
    }

    @ParameterizedTest
    @ValueSource(strings = {"unknownCustomer", "wrongCustomer", "manager", "unknownRestaurant", "wrongRestaurant", "closed",
            "unavailable", "foreignItem", "wrongPrice", "duplicate"})
    void shouldRejectInvalidIdentityCatalogAndDuplicateOrdersBeforePricingOrPersistence(String invalid) {
        givenPlacement();
        Order draft = draft("standard");
        switch (invalid) {
            case "unknownCustomer" -> when(users.findById(CUSTOMER)).thenReturn(Optional.empty());
            case "wrongCustomer" -> when(users.findById(CUSTOMER)).thenReturn(Optional.of(customer(OTHER)));
            case "manager" -> when(users.findById(CUSTOMER)).thenReturn(Optional.of(new Manager(CUSTOMER, "Manager", "m@example.test", HASH)));
            case "unknownRestaurant" -> when(restaurants.findById(RESTAURANT)).thenReturn(Optional.empty());
            case "wrongRestaurant" -> when(restaurants.findById(RESTAURANT)).thenReturn(Optional.of(restaurant(OTHER, BigDecimal.ZERO, 5)));
            case "closed" -> restaurant.setOpen(false);
            case "unavailable" -> restaurant.getMenu().getItems().getFirst().setAvailability(false);
            case "foreignItem" -> draft = order(List.of(new OrderItem(OTHER, "Other restaurant item", BigDecimal.TEN, 2)), address());
            case "wrongPrice" -> draft = order(List.of(new OrderItem(ITEM, "Meal", BigDecimal.ONE, 2)), address());
            case "duplicate" -> when(orders.findById(ORDER)).thenReturn(Optional.of(draft));
            default -> throw new AssertionError(invalid);
        }
        Order rejected = draft;
        Class<? extends RuntimeException> expected = switch (invalid) {
            case "unknownCustomer", "unknownRestaurant" -> NoSuchElementException.class;
            case "wrongCustomer", "wrongRestaurant", "duplicate" -> IllegalStateException.class;
            default -> IllegalArgumentException.class;
        };
        assertThrows(expected, () -> service.placeOrder(rejected, normal));
        verify(orders, never()).save(any());
        verifyNoInteractions(policy, pricing, events);
        assertTrue(draft.getPriceBreakdown().isEmpty());
    }

    @ParameterizedTest
    @ValueSource(strings = {"empty", "zero", "negative"})
    void shouldRejectInvalidItemConstructionBeforeAnyOrderCanReachService(String invalid) {
        assertThrows(IllegalArgumentException.class, () -> {
            List<OrderItem> items = invalid.equals("empty") ? List.of()
                    : List.of(new OrderItem(ITEM, "Meal", BigDecimal.TEN, invalid.equals("zero") ? 0 : -1));
            service.placeOrder(order(items, address()), normal);
        });
        verifyNoInteractions(users, restaurants, orders, policy, pricing, events);
    }

    @ParameterizedTest
    @ValueSource(strings = {"address", "zone", "minimum", "past", "now", "incompatible"})
    void shouldRejectRealPolicySchedulingAndPricingViolationsWithoutSaveOrEvent(String invalid) {
        givenPlacement();
        DeliveryAddress address = invalid.equals("address") ? new DeliveryAddress("", "City", null, new GeoLocation(0, 0))
                : invalid.equals("zone") ? new DeliveryAddress("Street", "City", null, new GeoLocation(1, 1)) : address();
        if (invalid.equals("minimum")) {
            when(restaurants.findById(RESTAURANT)).thenReturn(Optional.of(restaurant(RESTAURANT, new BigDecimal("20.01"), 5)));
        }
        Order draft = invalid.equals("past") || invalid.equals("now")
                ? new ScheduledOrder(ORDER, CUSTOMER, RESTAURANT, items(), address, AT,
                    invalid.equals("now") ? AT : AT.minusSeconds(1)) : order(items(), address);
        OrderService real = new OrderService(users, restaurants, orders, new DeliveryPolicyService(),
                new PricingService(new DistanceBasedDeliveryFeeStrategy(BigDecimal.ONE, BigDecimal.ZERO), CLOCK), events, CLOCK);
        DynamicPricingStrategy strategy = invalid.equals("incompatible") ? new ExpressPricingStrategy(BigDecimal.ONE) : normal;

        Class<? extends RuntimeException> expected = invalid.equals("past") || invalid.equals("now")
                ? IllegalStateException.class : IllegalArgumentException.class;
        assertThrows(expected, () -> real.placeOrder(draft, strategy));
        verify(orders, never()).save(any());
        verifyNoInteractions(events);
        assertTrue(draft.getPriceBreakdown().isEmpty());
    }

    @ParameterizedTest
    @ValueSource(strings = {"confirmed", "priced", "paid", "assigned"})
    void shouldRejectPreviouslyUsedDrafts(String used) {
        Order draft = draft("standard");
        switch (used) {
            case "confirmed" -> draft.transitionTo(OrderStatus.CONFIRMED);
            case "priced" -> draft.setPriceBreakdown(new PriceBreakdown(BigDecimal.TEN, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO));
            case "paid" -> draft.attachPayment(new Payment(OTHER, ORDER, BigDecimal.TEN));
            case "assigned" -> { advance(draft, OrderStatus.READY); draft.assignDriver(OTHER); }
            default -> throw new AssertionError(used);
        }
        assertThrows(IllegalStateException.class, () -> service.placeOrder(draft, normal));
        verifyNoInteractions(users, restaurants, orders, policy, pricing, events);
    }

    @Test
    void shouldPropagatePolicyAndPricingFailuresWithoutSavingOrAnnouncing() {
        givenPlacement();
        Order draft = draft("standard");
        doThrow(new IllegalArgumentException("Policy rejection")).when(policy).validate(draft, restaurant);
        assertThrows(IllegalArgumentException.class, () -> service.placeOrder(draft, normal));
        verifyNoInteractions(pricing, events);
        verify(orders, never()).save(any());
    }

    @Test
    void shouldRejectNullPricingResultWithoutSave() {
        givenPlacement();
        assertThrows(IllegalArgumentException.class, () -> service.placeOrder(draft("standard"), normal));
        verify(orders, never()).save(any());
        verifyNoInteractions(events);
    }

    @Test
    void shouldPropagatePricingFailureBeforeAttachingOrSavingPrice() {
        givenPlacement();
        Order draft = draft("standard");
        IllegalStateException failure = new IllegalStateException("Pricing failed");
        when(pricing.calculatePrice(draft, restaurant, normal)).thenThrow(failure);
        assertSame(failure, assertThrows(IllegalStateException.class, () -> service.placeOrder(draft, normal)));
        assertTrue(draft.getPriceBreakdown().isEmpty());
        verify(orders, never()).save(any());
        verifyNoInteractions(events);
    }

    @Test
    void shouldAcceptExactMinimumAndDeliveryZoneBoundaries() {
        givenPlacement();
        GeoLocation destination = new GeoLocation(0, 0.01);
        double radius = new GeoLocation(0, 0).distanceKmTo(destination);
        when(restaurants.findById(RESTAURANT)).thenReturn(Optional.of(restaurant(RESTAURANT, new BigDecimal("20.000"), radius)));
        Order draft = order(items(), new DeliveryAddress("Street", "City", null, destination));
        OrderService real = new OrderService(users, restaurants, orders, new DeliveryPolicyService(),
                new PricingService(new DistanceBasedDeliveryFeeStrategy(BigDecimal.ZERO, BigDecimal.ZERO), CLOCK), events, CLOCK);
        assertSame(draft, real.placeOrder(draft, normal));
        assertEquals(new BigDecimal("20.00"), draft.getPriceBreakdown().orElseThrow().getTotal());
        verify(orders).save(draft);
        verifyNoInteractions(events);
    }

    @Test
    void shouldRejectRepeatedCancellationAndPreserveExistingPayment() {
        Order order = existing(OrderStatus.PENDING);
        Payment payment = new Payment(OTHER, ORDER, BigDecimal.TEN);
        order.attachPayment(payment);
        service.cancelOrder(ORDER);
        assertThrows(IllegalStateException.class, () -> service.cancelOrder(ORDER));
        assertSame(payment, order.getPayment().orElseThrow());
        assertEquals(com.smartfooddelivery.domain.enums.PaymentStatus.PENDING, payment.getStatus());
        verify(orders).save(order);
        verify(events).publishStatusChanged(order, OrderStatus.PENDING, OrderStatus.CANCELLED);
        verifyNoMoreInteractions(events);
    }

    @Test
    void shouldCancelPendingOrderAndPublishExactlyOnceAfterSave() {
        Order order = existing(OrderStatus.PENDING);
        doAnswer(call -> { assertEquals(OrderStatus.CANCELLED, order.getStatus()); return null; }).when(orders).save(order);
        service.cancelOrder(ORDER);
        assertEquals(OrderStatus.CANCELLED, order.getStatus());
        InOrder sequence = inOrder(orders, events);
        sequence.verify(orders).findById(ORDER);
        sequence.verify(orders).save(order);
        sequence.verify(events).publishStatusChanged(order, OrderStatus.PENDING, OrderStatus.CANCELLED);
        verifyNoMoreInteractions(orders, events);
    }

    @ParameterizedTest
    @EnumSource(value = OrderStatus.class, names = {"PENDING"}, mode = EnumSource.Mode.EXCLUDE)
    void shouldRejectCancellationOutsidePendingWithoutSaveOrNotification(OrderStatus status) {
        Order order = existing(status);
        assertThrows(IllegalStateException.class, () -> service.cancelOrder(ORDER));
        assertEquals(status, order.getStatus());
        verify(orders, never()).save(any());
        verifyNoInteractions(events);
    }

    @ParameterizedTest
    @CsvSource({"PENDING,CONFIRMED", "CONFIRMED,PREPARING", "PREPARING,READY", "READY,OUT_FOR_DELIVERY", "OUT_FOR_DELIVERY,DELIVERED"})
    void shouldPersistEachAdjacentTransitionAndPublishOnceAfterSave(OrderStatus before, OrderStatus after) {
        Order order = existing(before);
        if (before == OrderStatus.READY) order.assignDriver(OTHER);
        doAnswer(call -> { assertEquals(after, order.getStatus()); return null; }).when(orders).save(order);
        service.changeStatus(ORDER, after);
        assertEquals(after, order.getStatus());
        InOrder sequence = inOrder(orders, events);
        sequence.verify(orders).findById(ORDER);
        sequence.verify(orders).save(order);
        sequence.verify(events).publishStatusChanged(order, before, after);
        verifyNoMoreInteractions(orders, events);
    }

    @ParameterizedTest
    @CsvSource({"PENDING,READY", "CONFIRMED,PENDING", "READY,OUT_FOR_DELIVERY", "DELIVERED,CONFIRMED", "CANCELLED,CONFIRMED", "PENDING,PENDING", "PENDING,CANCELLED"})
    void shouldRejectInvalidTransitionsWithoutPersistenceOrEvents(OrderStatus before, OrderStatus after) {
        Order order = existing(before);
        assertThrows(IllegalStateException.class, () -> service.changeStatus(ORDER, after));
        assertEquals(before, order.getStatus());
        verify(orders, never()).save(any());
        verifyNoInteractions(events);
    }

    @Test
    void shouldRejectNullStatusWithoutPersistenceOrEvents() {
        existing(OrderStatus.PENDING);
        assertThrows(IllegalArgumentException.class, () -> service.changeStatus(ORDER, null));
        verify(orders, never()).save(any());
        verifyNoInteractions(events);
    }

    @ParameterizedTest
    @ValueSource(strings = {"get", "cancel", "change"})
    void shouldRejectNullUnknownAndMismatchedOrderLookups(String operation) {
        assertThrows(IllegalArgumentException.class, () -> lookup(operation, null));
        when(orders.findById(ORDER)).thenReturn(Optional.empty());
        assertThrows(NoSuchElementException.class, () -> lookup(operation, ORDER));
        Order wrong = new StandardOrder(OTHER, CUSTOMER, RESTAURANT, items(), address(), AT);
        when(orders.findById(ORDER)).thenReturn(Optional.of(wrong));
        assertThrows(IllegalStateException.class, () -> lookup(operation, ORDER));
        verify(orders, never()).save(any());
        verifyNoInteractions(events);
    }

    @ParameterizedTest
    @ValueSource(strings = {"cancel", "change", "place"})
    void shouldPropagateSaveFailureWithoutPublishing(String operation) {
        Order order = draft("standard");
        if (operation.equals("place")) {
            givenPlacement();
            when(pricing.calculatePrice(order, restaurant, normal)).thenReturn(
                    new PriceBreakdown(BigDecimal.TEN, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO));
        } else when(orders.findById(ORDER)).thenReturn(Optional.of(order));
        IllegalStateException failure = new IllegalStateException("Save failed");
        doThrow(failure).when(orders).save(order);
        assertSame(failure, assertThrows(IllegalStateException.class, () -> {
            if (operation.equals("place")) service.placeOrder(order, normal);
            else lookup(operation, ORDER);
        }));
        verifyNoInteractions(events);
    }

    private void lookup(String operation, UUID id) {
        switch (operation) {
            case "get" -> service.getOrder(id);
            case "cancel" -> service.cancelOrder(id);
            case "change" -> service.changeStatus(id, OrderStatus.CONFIRMED);
            default -> throw new AssertionError(operation);
        }
    }

    private void givenPlacement() {
        when(orders.findById(ORDER)).thenReturn(Optional.empty());
        when(users.findById(CUSTOMER)).thenReturn(Optional.of(customer(CUSTOMER)));
        when(restaurants.findById(RESTAURANT)).thenReturn(Optional.of(restaurant));
    }

    private Order existing(OrderStatus status) {
        Order order = draft("standard");
        if (status == OrderStatus.CANCELLED) order.cancel(); else advance(order, status);
        when(orders.findById(ORDER)).thenReturn(Optional.of(order));
        return order;
    }

    private static void advance(Order order, OrderStatus target) {
        for (OrderStatus next : List.of(OrderStatus.CONFIRMED, OrderStatus.PREPARING, OrderStatus.READY,
                OrderStatus.OUT_FOR_DELIVERY, OrderStatus.DELIVERED)) {
            if (order.getStatus() == target) break;
            if (next == OrderStatus.OUT_FOR_DELIVERY) order.assignDriver(OTHER);
            order.transitionTo(next);
        }
    }

    private static Customer customer(UUID id) { return new Customer(id, "Customer", "c@example.test", HASH, "123"); }
    private static DeliveryAddress address() { return new DeliveryAddress("Street", "City", null, new GeoLocation(0, 0)); }
    private static List<OrderItem> items() { return List.of(new OrderItem(ITEM, "Meal", new BigDecimal("10.000"), 2)); }
    private static Order order(List<OrderItem> items, DeliveryAddress address) {
        return new StandardOrder(ORDER, CUSTOMER, RESTAURANT, items, address, AT);
    }
    private static Order draft(String type) {
        return switch (type) {
            case "express" -> new ExpressOrder(ORDER, CUSTOMER, RESTAURANT, items(), address(), AT);
            case "scheduled" -> new ScheduledOrder(ORDER, CUSTOMER, RESTAURANT, items(), address(), AT, AT.plusSeconds(1));
            default -> order(items(), address());
        };
    }
    private static Restaurant restaurant(UUID id, BigDecimal minimum, double radius) {
        return new Restaurant(id, OTHER, "Sample", new GeoLocation(0, 0), true, minimum, radius,
                new Menu(id, List.of(new MenuItem(ITEM, "Meal", new BigDecimal("10.00"), true))));
    }
}
