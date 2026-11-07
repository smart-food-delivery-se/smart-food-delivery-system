package com.smartfooddelivery.integration;

import com.smartfooddelivery.domain.enums.OrderStatus;
import com.smartfooddelivery.domain.model.CarDriver;
import com.smartfooddelivery.domain.model.Customer;
import com.smartfooddelivery.domain.model.DeliveryAddress;
import com.smartfooddelivery.domain.model.GeoLocation;
import com.smartfooddelivery.domain.model.Menu;
import com.smartfooddelivery.domain.model.Order;
import com.smartfooddelivery.domain.model.OrderItem;
import com.smartfooddelivery.domain.model.Restaurant;
import com.smartfooddelivery.domain.model.StandardOrder;
import com.smartfooddelivery.observer.CustomerNotificationObserver;
import com.smartfooddelivery.observer.DriverNotificationObserver;
import com.smartfooddelivery.observer.OrderEventPublisher;
import com.smartfooddelivery.observer.RestaurantNotificationObserver;
import com.smartfooddelivery.repository.RestaurantRepository;
import com.smartfooddelivery.repository.UserRepository;
import com.smartfooddelivery.repository.memory.InMemoryDriverRepository;
import com.smartfooddelivery.repository.memory.InMemoryOrderRepository;
import com.smartfooddelivery.service.DeliveryPolicyService;
import com.smartfooddelivery.service.DriverAssignmentService;
import com.smartfooddelivery.service.OrderService;
import com.smartfooddelivery.service.PricingService;
import com.smartfooddelivery.strategy.delivery.DistanceBasedDeliveryFeeStrategy;
import com.smartfooddelivery.strategy.driver.NearestDriverStrategy;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.ResourceLock;
import org.junit.jupiter.api.parallel.Resources;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.InOrder;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.LogRecord;
import java.util.logging.Logger;

import static com.smartfooddelivery.support.PricingPaymentDriverFixtures.mockPort;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

@ResourceLock(Resources.SYSTEM_OUT)
@ResourceLock("email-publisher-logger")
class CustomerEmailIntegrationTest {
    private static final UUID CUSTOMER = new UUID(0, 2611), RESTAURANT = new UUID(0, 2612),
            MANAGER = new UUID(0, 2613), DRIVER = new UUID(0, 2614), ORDER = new UUID(0, 2615);
    private static final String HASH = "pbkdf2-sha256$600000$AAECAwQFBgcICQoLDA0ODw$MqveIaQM7TaSspiZyG3r3aNZhwr6IYV9GJ97Rwo68EM";
    private InMemoryOrderRepository orders;
    private RestaurantRepository restaurants;
    private UserRepository users;
    private EmailService email;
    private OrderEventPublisher events;
    private OrderService service;

    @BeforeEach
    void setUp() {
        orders = spy(new InMemoryOrderRepository());
        restaurants = mockPort(RestaurantRepository.class);
        users = mockPort(UserRepository.class);
        email = mock(EmailService.class);
        events = new OrderEventPublisher();
        var emailObserver = new CustomerNotificationObserver(new EmailNotificationSender(users, email));
        events.register(emailObserver);
        events.register(emailObserver); // One observer registered twice must still deliver once.
        NotificationSender console = new ConsoleNotificationSender();
        events.register(new CustomerNotificationObserver(console));
        events.register(new RestaurantNotificationObserver(console, restaurants));
        events.register(new DriverNotificationObserver(console));
        when(users.findById(CUSTOMER)).thenReturn(Optional.of(new Customer(CUSTOMER, "Customer", "customer@example.test", HASH, "123")));
        when(restaurants.findById(RESTAURANT)).thenReturn(Optional.of(new Restaurant(RESTAURANT, MANAGER,
                "Restaurant", new GeoLocation(0, 0), true, BigDecimal.ZERO, 10, new Menu(RESTAURANT, List.of()))));
        Clock clock = Clock.fixed(Instant.parse("2026-01-01T00:00:00Z"), ZoneOffset.UTC);
        service = new OrderService(users, restaurants, orders, new DeliveryPolicyService(),
                new PricingService(new DistanceBasedDeliveryFeeStrategy(BigDecimal.ZERO, BigDecimal.ZERO), clock), events, clock);
    }

    @ParameterizedTest
    @CsvSource({"PENDING,CONFIRMED", "CONFIRMED,PREPARING", "PREPARING,READY", "READY,OUT_FOR_DELIVERY", "OUT_FOR_DELIVERY,DELIVERED", "PENDING,CANCELLED"})
    void shouldSendOneCorrectCustomerEmailOnlyAfterSuccessfulSaveAndKeepConsoleOperational(OrderStatus before, OrderStatus after) throws Exception {
        Order order = existing(before);
        if (before == OrderStatus.READY) order.assignDriver(DRIVER);
        doAnswer(call -> {
            assertEquals(after, orders.findById(ORDER).orElseThrow().getStatus());
            return null;
        }).when(email).sendEmail(eq("customer@example.test"), anyString(), anyString());

        String output = captureConsole(() -> {
            if (after == OrderStatus.CANCELLED) service.cancelOrder(ORDER);
            else service.changeStatus(ORDER, after);
        });

        InOrder sequence = inOrder(orders, email);
        sequence.verify(orders).save(order);
        sequence.verify(email).sendEmail(eq("customer@example.test"), eq("Smart Food Delivery — Order Update"),
                contains("Order " + ORDER + " status changed from " + before + " to " + after));
        assertEquals(after, orders.findById(ORDER).orElseThrow().getStatus());
        assertTrue(output.contains("Notification to " + CUSTOMER));
        assertTrue(output.contains(after.toString()));
        verify(users).findById(CUSTOMER);
        verifyNoMoreInteractions(users, email);
    }

    @ParameterizedTest
    @CsvSource({"PENDING,READY", "CONFIRMED,PENDING", "DELIVERED,CONFIRMED", "CANCELLED,CONFIRMED", "READY,OUT_FOR_DELIVERY"})
    void shouldNeverSendEmailOrConsoleNotificationForRejectedTransitions(OrderStatus before, OrderStatus after) throws Exception {
        Order order = existing(before);
        String output = captureConsole(() -> assertThrows(IllegalStateException.class, () -> service.changeStatus(ORDER, after)));
        assertEquals(before, order.getStatus());
        assertTrue(output.isEmpty());
        verify(orders, never()).save(any());
        verifyNoInteractions(email, users);
    }

    @Test
    void shouldNeverNotifyWhenPersistenceFails() throws Exception {
        Order order = existing(OrderStatus.PENDING);
        IllegalStateException failure = new IllegalStateException("Storage unavailable");
        doThrow(failure).when(orders).save(order);
        String output = captureConsole(() -> assertSame(failure,
                assertThrows(IllegalStateException.class, () -> service.changeStatus(ORDER, OrderStatus.CONFIRMED))));
        assertTrue(output.isEmpty());
        verifyNoInteractions(email, users);
    }

    @Test
    void shouldLogEmailFailureWithoutUndoingPersistedChangeAndContinueConsoleObservers() throws Exception {
        Order order = existing(OrderStatus.PENDING);
        doThrow(new IllegalStateException("Sanitized offline SMTP failure")).when(email).sendEmail(anyString(), anyString(), anyString());
        List<LogRecord> records = new ArrayList<>();
        Logger logger = Logger.getLogger(OrderEventPublisher.class.getName());
        boolean originalParentHandlers = logger.getUseParentHandlers();
        Level originalLevel = logger.getLevel();
        Handler handler = new Handler() {
            @Override public void publish(LogRecord record) { records.add(record); }
            @Override public void flush() { }
            @Override public void close() { }
        };
        logger.addHandler(handler);
        logger.setUseParentHandlers(false);
        logger.setLevel(Level.ALL);
        String output;
        try {
            output = captureConsole(() -> assertDoesNotThrow(() -> service.changeStatus(ORDER, OrderStatus.CONFIRMED)));
        } finally {
            logger.removeHandler(handler);
            logger.setUseParentHandlers(originalParentHandlers);
            logger.setLevel(originalLevel);
        }
        assertEquals(OrderStatus.CONFIRMED, orders.findById(ORDER).orElseThrow().getStatus());
        verify(orders).save(order);
        verify(email).sendEmail(eq("customer@example.test"), anyString(), contains(ORDER.toString()));
        verifyNoMoreInteractions(email);
        assertTrue(output.contains("Notification to " + CUSTOMER));
        assertTrue(output.contains("Notification to " + MANAGER));
        assertEquals(1, records.size());
        assertEquals(Level.WARNING, records.getFirst().getLevel());
        assertTrue(records.getFirst().getThrown().getMessage().contains("SMTP failure"));
    }

    @Test
    void shouldNotifyCustomerOfAssignmentOnceAfterOrderAndDriverSaves() throws Exception {
        Order order = existing(OrderStatus.READY);
        var drivers = spy(new InMemoryDriverRepository());
        var driver = new CarDriver(DRIVER, "Driver", new GeoLocation(0, 0), 30, 5);
        drivers.save(driver);
        clearInvocations(drivers);
        var assignment = new DriverAssignmentService(orders, drivers, restaurants, new NearestDriverStrategy(), events);

        String output = captureConsole(() -> assignment.assignDriver(ORDER));

        InOrder sequence = inOrder(orders, drivers, email);
        sequence.verify(orders).save(order);
        sequence.verify(drivers).save(driver);
        sequence.verify(email).sendEmail(eq("customer@example.test"), anyString(), contains("Driver " + DRIVER + " assigned to order " + ORDER));
        verifyNoMoreInteractions(email);
        assertFalse(driver.isAvailable());
        assertTrue(output.contains("Notification to " + CUSTOMER));
        assertTrue(output.contains("Notification to " + DRIVER));
    }

    private Order existing(OrderStatus target) {
        Order order = new StandardOrder(ORDER, CUSTOMER, RESTAURANT,
                List.of(new OrderItem(new UUID(0, 2620), "Meal", BigDecimal.TEN, 1)),
                new DeliveryAddress("Street", "City", null, new GeoLocation(0, 0)), Instant.parse("2026-01-01T00:00:00Z"));
        if (target == OrderStatus.CANCELLED) order.cancel();
        else for (OrderStatus next : List.of(OrderStatus.CONFIRMED, OrderStatus.PREPARING, OrderStatus.READY, OrderStatus.OUT_FOR_DELIVERY, OrderStatus.DELIVERED)) {
            if (order.getStatus() == target) break;
            if (next == OrderStatus.OUT_FOR_DELIVERY) order.assignDriver(DRIVER);
            order.transitionTo(next);
        }
        orders.save(order);
        clearInvocations(orders);
        return order;
    }

    private static String captureConsole(Runnable operation) throws Exception {
        PrintStream original = System.out;
        var output = new ByteArrayOutputStream();
        try (var captured = new PrintStream(output, true, StandardCharsets.UTF_8)) {
            System.setOut(captured);
            operation.run();
        } finally { System.setOut(original); }
        return output.toString(StandardCharsets.UTF_8);
    }
}
