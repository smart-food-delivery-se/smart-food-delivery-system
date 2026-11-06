package com.smartfooddelivery.presentation;

import com.smartfooddelivery.domain.enums.OrderStatus;
import com.smartfooddelivery.domain.model.CarDriver;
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
import com.smartfooddelivery.domain.model.User;
import com.smartfooddelivery.repository.RestaurantRepository;
import com.smartfooddelivery.service.AuthenticationService;
import com.smartfooddelivery.service.CatalogService;
import com.smartfooddelivery.service.DriverAssignmentService;
import com.smartfooddelivery.service.OrderService;
import com.smartfooddelivery.service.PaymentService;
import com.smartfooddelivery.strategy.pricing.DynamicPricingStrategy;
import com.smartfooddelivery.strategy.pricing.ExpressPricingStrategy;
import com.smartfooddelivery.strategy.pricing.NormalPricingStrategy;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;

import java.io.PrintWriter;
import java.io.StringReader;
import java.io.StringWriter;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.UUID;

import static com.smartfooddelivery.support.PricingPaymentDriverFixtures.mockPort;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@Timeout(10)
class ConsoleApplicationTest {
    private static final UUID CUSTOMER = new UUID(0, 1901);
    private static final UUID MANAGER = new UUID(0, 1902);
    private static final UUID RESTAURANT = new UUID(0, 1903);
    private static final UUID ORDER = new UUID(0, 1904);
    private static final UUID ITEM = new UUID(0, 1905);
    private static final UUID OTHER = new UUID(0, 1906);
    private static final Instant AT = Instant.parse("2026-01-01T12:00:00Z");
    private static final Clock CLOCK = Clock.fixed(AT, ZoneOffset.UTC);
    private static final String PASSWORD = "private console candidate";
    private static final String HASH = "pbkdf2-sha256$600000$AAECAwQFBgcICQoLDA0ODw$"
            + "MqveIaQM7TaSspiZyG3r3aNZhwr6IYV9GJ97Rwo68EM";
    private AuthenticationService authentication;
    private CatalogService catalog;
    private OrderService orders;
    private DriverAssignmentService assignment;
    private PaymentService payments;
    private RestaurantRepository restaurants;
    private StringWriter output;
    private Map<String, DynamicPricingStrategy> strategies;
    private Customer customer;
    private Manager manager;

    @BeforeEach
    void setUp() {
        authentication = mock(AuthenticationService.class);
        catalog = mock(CatalogService.class);
        orders = mock(OrderService.class);
        assignment = mock(DriverAssignmentService.class);
        payments = mock(PaymentService.class);
        restaurants = mockPort(RestaurantRepository.class);
        output = new StringWriter();
        strategies = new LinkedHashMap<>();
        strategies.put("Normal", new NormalPricingStrategy());
        strategies.put("Express", new ExpressPricingStrategy(new BigDecimal("3.00")));
        customer = new Customer(CUSTOMER, "Customer", "customer@example.test", HASH, "123");
        manager = new Manager(MANAGER, "Manager", "manager@example.test", HASH);
    }

    @ParameterizedTest
    @ValueSource(strings = {"0\n", "", "\nunknown\n0\n", "/back\n0\n"})
    void shouldDisplayMenuAndTerminateOnExitOrEofWithoutServices(String input) {
        run(input);
        assertTrue(text().contains("1 Restaurants | 2 Restaurant menu | 0 Exit"));
        assertTrue(text().contains("Goodbye."));
        verifyNoInteractions(authentication, catalog, orders, assignment, payments, restaurants);
    }

    @Test
    void shouldRecoverFromInvalidOptionsAndMalformedUuid() {
        run("invalid\n2\nnot-a-uuid\n0\n");
        assertTrue(text().contains("Invalid option"));
        assertTrue(text().contains("Unable to complete operation"));
        assertTrue(text().endsWith("Goodbye.\r\n") || text().endsWith("Goodbye.\n"));
        verifyNoInteractions(catalog, orders);
    }

    @ParameterizedTest
    @ValueSource(strings = {"2\n/back\n0\n", "3\n/back\n0\n", "3\nemail\n/back\n0\n", "3\nemail\n"})
    void shouldReturnFromCancelledOrIncompletePublicPromptsWithoutLogin(String input) {
        run(input);
        assertTrue(text().contains("Goodbye."));
        verifyNoInteractions(authentication, catalog, orders);
    }

    @Test
    void shouldBrowsePublicCatalogWithExactPricesAndHandleEmptyCatalog() {
        Restaurant restaurant = restaurant(MANAGER);
        MenuItem item = new MenuItem(ITEM, "Meal", new BigDecimal("12.3450"), true);
        when(catalog.getOpenRestaurants()).thenReturn(List.of(restaurant)).thenReturn(List.of());
        when(catalog.getAvailableMenuItems(RESTAURANT)).thenReturn(List.of(item));
        run("1\n2\n" + RESTAURANT + "\n1\n0\n");
        assertTrue(text().contains("Restaurant " + RESTAURANT));
        assertTrue(text().contains("Meal | 12.3450"));
        assertTrue(text().contains("No open restaurants."));
        verify(catalog).getAvailableMenuItems(RESTAURANT);
        verifyNoInteractions(authentication, orders, assignment, payments);
    }

    @Test
    void shouldHandleEmptyMenuAndMissingRestaurantWithoutCrashing() {
        when(catalog.getAvailableMenuItems(RESTAURANT)).thenReturn(List.of());
        when(catalog.getAvailableMenuItems(OTHER)).thenThrow(new NoSuchElementException("Restaurant missing"));
        run("2\n" + RESTAURANT + "\n2\n" + OTHER + "\n0\n");
        assertTrue(text().contains("No available menu items."));
        assertTrue(text().contains("Restaurant missing"));
        assertTrue(text().contains("Goodbye."));
    }

    @ParameterizedTest
    @ValueSource(strings = {"customer", "manager"})
    void shouldLoginWithExactCredentialsAndLogoutWithoutExposingSecrets(String role) {
        User user = role.equals("customer") ? customer : manager;
        givenLogin(user);
        run(login(user) + "3\n4\n0\n");
        assertTrue(text().contains("Logged in as " + user.getFullName()));
        assertTrue(text().contains(role.equals("customer") ? "Place order" : "Change status"));
        assertTrue(text().contains("Logged out."));
        assertTrue(text().contains("Login is required"));
        assertFalse(text().contains(PASSWORD));
        assertFalse(text().contains(HASH));
        verify(authentication).login(user.getEmail(), PASSWORD);
        verifyNoInteractions(orders, assignment, payments);
    }

    @Test
    void shouldKeepFailedLoginUnauthenticatedAndNeverPrintPassword() {
        when(authentication.login(customer.getEmail(), PASSWORD)).thenThrow(new IllegalArgumentException("Invalid email or password."));
        run(login(customer) + "4\n6\n7\n0\n");
        assertTrue(text().contains("Invalid email or password."));
        assertFalse(text().contains("Logged in as"));
        assertFalse(text().contains(PASSWORD));
        verifyNoInteractions(orders, payments, assignment);
    }

    @ParameterizedTest
    @ValueSource(strings = {"4", "5", "6", "7"})
    void shouldRejectUnauthenticatedOrderActions(String action) {
        run(action + "\n0\n");
        assertTrue(text().contains("Login is required"));
        verifyNoInteractions(orders, payments, assignment, restaurants);
    }

    @ParameterizedTest
    @ValueSource(strings = {"5", "6", "7"})
    void shouldRouteOnlyOwnedCustomerOrderActions(String action) {
        givenLogin(customer);
        Order order = order(CUSTOMER);
        order.setPriceBreakdown(new PriceBreakdown(BigDecimal.TEN, BigDecimal.ONE, BigDecimal.ZERO, BigDecimal.ZERO));
        order.attachPayment(new Payment(OTHER, ORDER, new BigDecimal("11.00")));
        when(orders.getOrder(ORDER)).thenReturn(order);
        when(payments.processCash(ORDER)).thenReturn(new Payment(OTHER, ORDER, new BigDecimal("11.00")));
        run(login(customer) + action + "\n" + ORDER + "\n0\n");
        verify(orders).getOrder(ORDER);
        if (action.equals("5")) {
            assertTrue(text().contains("Order " + ORDER));
            assertTrue(text().contains("Total 11"));
            assertTrue(text().contains("Payment PENDING"));
        } else if (action.equals("6")) {
            verify(orders).cancelOrder(ORDER);
            assertTrue(text().contains("Order cancelled."));
        } else {
            verify(payments).processCash(ORDER);
            assertTrue(text().contains("Cash payment request: PENDING"));
        }
        verifyNoInteractions(assignment, restaurants);
        assertEquals(OrderStatus.PENDING, order.getStatus(), "Console must not mutate the domain order");
    }

    @ParameterizedTest
    @ValueSource(strings = {"5", "6", "7"})
    void shouldDenyOtherCustomerOrderWithoutDisplayingOrMutatingIt(String action) {
        givenLogin(customer);
        when(orders.getOrder(ORDER)).thenReturn(order(OTHER));
        run(login(customer) + action + "\n" + ORDER + "\n0\n");
        assertTrue(text().contains("You do not have access"));
        assertFalse(text().contains("Order " + ORDER + " |"));
        verify(orders, never()).cancelOrder(any());
        verifyNoInteractions(payments, assignment, restaurants);
    }

    @ParameterizedTest
    @ValueSource(strings = {"5", "6", "7"})
    void shouldRouteManagerActionsOnlyAfterRestaurantOwnershipCheck(String action) {
        givenLogin(manager);
        Order order = order(CUSTOMER);
        when(orders.getOrder(ORDER)).thenReturn(order);
        when(restaurants.findById(RESTAURANT)).thenReturn(Optional.of(restaurant(MANAGER)));
        when(assignment.assignDriver(ORDER)).thenReturn(new CarDriver(OTHER, "Driver", new GeoLocation(0, 0), 30, 5));
        run(login(manager) + action + "\n" + ORDER + "\n" + (action.equals("6") ? "CONFIRMED\n" : "") + "0\n");
        verify(restaurants).findById(RESTAURANT);
        if (action.equals("5")) assertTrue(text().contains("Order " + ORDER));
        if (action.equals("6")) { verify(orders).changeStatus(ORDER, OrderStatus.CONFIRMED); assertTrue(text().contains("Order status updated.")); }
        if (action.equals("7")) { verify(assignment).assignDriver(ORDER); assertTrue(text().contains("Assigned driver " + OTHER)); }
        verifyNoInteractions(payments);
        assertEquals(OrderStatus.PENDING, order.getStatus());
    }

    @ParameterizedTest
    @ValueSource(strings = {"5", "6", "7"})
    void shouldRejectManagerAccessToUnrelatedRestaurantForEveryAction(String action) {
        givenLogin(manager);
        when(orders.getOrder(ORDER)).thenReturn(order(CUSTOMER));
        when(restaurants.findById(RESTAURANT)).thenReturn(Optional.of(restaurant(OTHER)));
        run(login(manager) + action + "\n" + ORDER + "\n0\n");
        assertTrue(text().contains("You do not have access"));
        assertFalse(text().contains("Order " + ORDER + " |"));
        verify(orders, never()).changeStatus(any(), any());
        verifyNoInteractions(assignment, payments);
    }

    @Test
    void shouldDenyManagerAccessWhenRestaurantIsMissingOrMismatched() {
        givenLogin(manager);
        when(orders.getOrder(ORDER)).thenReturn(order(CUSTOMER));
        Restaurant wrong = new Restaurant(OTHER, MANAGER, "Other", new GeoLocation(0, 0), true,
                BigDecimal.ZERO, 5, new Menu(OTHER, List.of()));
        when(restaurants.findById(RESTAURANT)).thenReturn(Optional.empty()).thenReturn(Optional.of(wrong));
        run(login(manager) + "5\n" + ORDER + "\n7\n" + ORDER + "\n0\n");
        assertTrue(text().contains("You do not have access"));
        verifyNoInteractions(assignment, payments);
    }

    @Test
    void shouldHideAndRejectOperationsOutsideEachRole() {
        givenLogin(manager);
        run(login(manager) + "4\n0\n");
        assertFalse(text().contains("Place order"));
        verify(orders, never()).placeOrder(any(), any());
        assertTrue(text().contains("Invalid option."));
    }

    @ParameterizedTest
    @ValueSource(strings = {"1", "2", "3"})
    void shouldCreateSelectedOrderSubtypeWithAuthenticatedCustomerAndConfiguredStrategy(String type) {
        givenPlacement();
        run(login(customer) + placement(type, "2", "1"));
        ArgumentCaptor<Order> captured = ArgumentCaptor.forClass(Order.class);
        DynamicPricingStrategy expectedStrategy = strategies.get(type.equals("2") ? "Express" : "Normal");
        verify(orders).placeOrder(captured.capture(), eq(expectedStrategy));
        Order draft = captured.getValue();
        Class<? extends Order> expectedType = type.equals("1") ? StandardOrder.class
                : type.equals("2") ? ExpressOrder.class : ScheduledOrder.class;
        assertInstanceOf(expectedType, draft);
        assertNotNull(draft.getId());
        assertEquals(CUSTOMER, draft.getCustomerId());
        assertEquals(RESTAURANT, draft.getRestaurantId());
        assertEquals(AT, draft.getCreatedAt());
        assertEquals(OrderStatus.PENDING, draft.getStatus());
        assertEquals(2, draft.getItems().getFirst().getQuantity());
        assertEquals(new BigDecimal("10.000"), draft.getItems().getFirst().getUnitPriceSnapshot());
        assertEquals("Street", draft.getDeliveryAddress().getStreet());
        if (draft instanceof ScheduledOrder scheduled) assertEquals(AT.plusSeconds(60), scheduled.getScheduledFor());
        assertTrue(text().contains("Total 21.00"));
        verifyNoInteractions(assignment, payments);
    }

    @ParameterizedTest
    @ValueSource(strings = {"abc", "0", "-1"})
    void shouldRejectInvalidQuantityWithoutPlacingOrder(String quantity) {
        givenPlacement();
        run(login(customer) + "4\n" + RESTAURANT + "\n" + ITEM + "\n" + quantity + "\n0\n");
        verify(orders, never()).placeOrder(any(), any());
        assertTrue(text().contains("Unable to complete operation"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "99", "abc"})
    void shouldRejectInvalidPricingChoiceWithoutPlacingOrder(String choice) {
        givenPlacement();
        run(login(customer) + placement("1", "2", choice));
        verify(orders, never()).placeOrder(any(), any());
        assertTrue(text().contains(choice.equals("abc") ? "Unable to complete operation" : "Invalid pricing choice."));
    }

    @Test
    void shouldReportMissingCompatiblePricingConfiguration() {
        givenPlacement();
        strategies.remove("Express");
        run(login(customer) + placement("2", "2", "1"));
        assertTrue(text().contains("No pricing strategy is configured"));
        verify(orders, never()).placeOrder(any(), any());
    }

    @ParameterizedTest
    @ValueSource(strings = {"4\n/back\n0\n", "4\n", "4\nRESTAURANT\n/back\n0\n",
            "4\nRESTAURANT\ndone\n0\n", "4\nRESTAURANT\nITEM\n/back\n0\n",
            "4\nRESTAURANT\nITEM\n1\ndone\n/back\n0\n",
            "4\nRESTAURANT\nITEM\n1\ndone\n1\n/back\n0\n"})
    void shouldCancelIncompletePlacementWithoutPersistence(String sequence) {
        givenPlacement();
        run(login(customer) + sequence.replace("RESTAURANT", RESTAURANT.toString()).replace("ITEM", ITEM.toString()));
        verify(orders, never()).placeOrder(any(), any());
        assertTrue(text().contains("Goodbye."));
    }

    @Test
    void shouldHandleEmptyPlacementMenuAndForeignItemSelection() {
        givenPlacement();
        when(catalog.getAvailableMenuItems(RESTAURANT)).thenReturn(List.of());
        run(login(customer) + "4\n" + RESTAURANT + "\n0\n");
        assertTrue(text().contains("No available menu items."));
        verify(orders, never()).placeOrder(any(), any());
    }

    @Test
    void shouldHandleUnknownOrderAndRejectedCancellationAndPayment() {
        givenLogin(customer);
        when(orders.getOrder(OTHER)).thenThrow(new NoSuchElementException("Order missing"));
        when(orders.getOrder(ORDER)).thenReturn(order(CUSTOMER));
        doThrow(new IllegalStateException("Only PENDING can cancel")).when(orders).cancelOrder(ORDER);
        when(payments.processCash(ORDER)).thenThrow(new IllegalStateException("Duplicate payment"));
        run(login(customer) + "5\n" + OTHER + "\n6\n" + ORDER + "\n7\n" + ORDER + "\n0\n");
        assertTrue(text().contains("Order missing"));
        assertTrue(text().contains("Only PENDING can cancel"));
        assertTrue(text().contains("Duplicate payment"));
        assertFalse(text().contains("Order cancelled."));
        assertTrue(text().contains("Goodbye."));
    }

    @Test
    void shouldHandleRejectedManagerStatusAndAssignment() {
        givenLogin(manager);
        when(orders.getOrder(ORDER)).thenReturn(order(CUSTOMER));
        when(restaurants.findById(RESTAURANT)).thenReturn(Optional.of(restaurant(MANAGER)));
        doThrow(new IllegalStateException("Cannot skip status")).when(orders).changeStatus(ORDER, OrderStatus.READY);
        when(assignment.assignDriver(ORDER)).thenThrow(new IllegalStateException("No eligible driver"));
        run(login(manager) + "6\n" + ORDER + "\nREADY\n7\n" + ORDER + "\n0\n");
        assertTrue(text().contains("Cannot skip status"));
        assertTrue(text().contains("No eligible driver"));
        assertFalse(text().contains("Order status updated."));
    }

    @Test
    void shouldRejectAnUnsupportedAuthenticatedAccountWithoutCreatingSession() {
        User unsupported = mock(User.class);
        when(authentication.login("unsupported@example.test", PASSWORD)).thenReturn(unsupported);
        run("3\nunsupported@example.test\n" + PASSWORD + "\n4\n0\n");
        assertTrue(text().contains("This account type has no console menu."));
        assertTrue(text().contains("Login is required"));
        verifyNoInteractions(orders, payments, assignment);
    }

    @Test
    void shouldRejectInvalidCustomerMenuOptionWithoutLookingUpOrders() {
        givenLogin(customer);
        run(login(customer) + "99\n0\n");
        assertTrue(text().contains("Invalid option."));
        verifyNoInteractions(orders, payments, assignment);
    }

    @ParameterizedTest
    @ValueSource(strings = {"5\n/back\n0\n", "6\n/back\n0\n", "7\n/back\n0\n"})
    void shouldCancelCustomerOrderPromptsWithoutServiceCalls(String actions) {
        givenLogin(customer);
        run(login(customer) + actions);
        verifyNoInteractions(orders, payments, assignment);
        assertTrue(text().contains("Goodbye."));
    }

    @Test
    void shouldCancelManagerStatusPromptAfterOwnershipCheckWithoutMutation() {
        givenLogin(manager);
        when(orders.getOrder(ORDER)).thenReturn(order(CUSTOMER));
        when(restaurants.findById(RESTAURANT)).thenReturn(Optional.of(restaurant(MANAGER)));
        run(login(manager) + "6\n" + ORDER + "\n/back\n0\n");
        verify(restaurants).findById(RESTAURANT);
        verify(orders, never()).changeStatus(any(), any());
        assertFalse(text().contains("Order status updated."));
    }

    @Test
    void shouldRejectForeignMenuItemBeforeCollectingOrSavingOrder() {
        givenPlacement();
        run(login(customer) + "4\n" + RESTAURANT + "\n" + OTHER + "\n0\n");
        assertTrue(text().contains("Choose an item from the displayed menu."));
        verify(orders, never()).placeOrder(any(), any());
    }

    @Test
    void shouldHandleInvalidScheduledTimestampWithoutSavingOrder() {
        givenPlacement();
        run(login(customer) + placement("3", "1", "1").replace(AT.plusSeconds(60).toString(), "not-a-time"));
        assertTrue(text().contains("Enter a valid instant"));
        verify(orders, never()).placeOrder(any(), any());
    }

    @Test
    void shouldRejectUnsupportedOrderTypeWithoutSaving() {
        givenPlacement();
        run(login(customer) + placement("99", "1", "1"));
        assertTrue(text().contains("Invalid order type."));
        verify(orders, never()).placeOrder(any(), any());
    }

    @ParameterizedTest
    @ValueSource(strings = {"schedule", "pricing"})
    void shouldAllowReturningFromSchedulingAndPricingPrompts(String stage) {
        givenPlacement();
        String input = stage.equals("schedule")
                ? placement("3", "1", "1").replace(AT.plusSeconds(60).toString(), "/back")
                : placement("1", "1", "/back");
        run(login(customer) + input);
        verify(orders, never()).placeOrder(any(), any());
        assertTrue(text().contains("Goodbye."));
    }

    @Test
    void shouldDisplayAssignedDriverAndPreserveBorrowedStreams() {
        givenLogin(customer);
        Order order = order(CUSTOMER);
        order.transitionTo(OrderStatus.CONFIRMED);
        order.transitionTo(OrderStatus.PREPARING);
        order.transitionTo(OrderStatus.READY);
        order.assignDriver(OTHER);
        when(orders.getOrder(ORDER)).thenReturn(order);
        StringReader reader = new StringReader(login(customer) + "5\n" + ORDER + "\n0\nremaining");
        ConsoleApplication app = new ConsoleApplication(authentication, catalog, orders, assignment, payments,
                restaurants, CLOCK, strategies, reader, new PrintWriter(output));
        app.run();
        assertTrue(text().contains("Driver " + OTHER));
        output.write("still open");
        assertTrue(text().endsWith("still open"));
        // Closing StringReader would make read throw IOException even when already at EOF.
        org.junit.jupiter.api.Assertions.assertDoesNotThrow(() -> reader.read());
    }

    @Test
    void shouldRetainInjectedPricingChoicesAfterCallerChangesOriginalMap() {
        givenPlacement();
        DynamicPricingStrategy expected = strategies.get("Normal");
        ConsoleApplication app = app(login(customer) + placement("1", "2", "1"), strategies);
        strategies.clear();
        app.run();
        verify(orders).placeOrder(any(StandardOrder.class), eq(expected));
        assertTrue(text().contains("Total 21.00"));
    }

    @Test
    void shouldPropagateUnexpectedProgrammingFailureAndStillFlushExitMessage() {
        when(catalog.getOpenRestaurants()).thenThrow(new NullPointerException("Unexpected defect"));
        assertThrows(NullPointerException.class, () -> run("1\n0\n"));
        assertTrue(text().contains("Goodbye."));
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 1, 2, 3, 4, 5, 6, 7, 8, 9})
    void shouldRejectEveryMissingDependency(int missing) {
        assertThrows(IllegalArgumentException.class, () -> new ConsoleApplication(missing == 0 ? null : authentication,
                missing == 1 ? null : catalog, missing == 2 ? null : orders, missing == 3 ? null : assignment,
                missing == 4 ? null : payments, missing == 5 ? null : restaurants, missing == 6 ? null : CLOCK,
                missing == 7 ? null : strategies, missing == 8 ? null : new StringReader("0\n"),
                missing == 9 ? null : new PrintWriter(output)));
    }

    @Test
    void shouldRejectEmptyOrMalformedStrategyConfiguration() {
        assertThrows(IllegalArgumentException.class, () -> app("0\n", Map.of()));
        for (String label : new String[] {null, "", "  "}) {
            Map<String, DynamicPricingStrategy> invalid = new LinkedHashMap<>();
            invalid.put(label, strategies.get("Normal"));
            assertThrows(IllegalArgumentException.class, () -> app("0\n", invalid));
        }
        Map<String, DynamicPricingStrategy> invalid = new LinkedHashMap<>();
        invalid.put("Missing", null);
        assertThrows(IllegalArgumentException.class, () -> app("0\n", invalid));
    }

    private void givenLogin(User user) { when(authentication.login(user.getEmail(), PASSWORD)).thenReturn(user); }
    private void givenPlacement() {
        givenLogin(customer);
        when(catalog.getOpenRestaurants()).thenReturn(List.of(restaurant(MANAGER)));
        when(catalog.getAvailableMenuItems(RESTAURANT)).thenReturn(List.of(new MenuItem(ITEM, "Meal", new BigDecimal("10.000"), true)));
        when(orders.placeOrder(any(), any())).thenAnswer(call -> {
            Order draft = call.getArgument(0);
            draft.setPriceBreakdown(new PriceBreakdown(new BigDecimal("20.00"), new BigDecimal("1.00"), BigDecimal.ZERO, BigDecimal.ZERO));
            return draft;
        });
    }
    private static String login(User user) { return "3\n" + user.getEmail() + "\n" + PASSWORD + "\n"; }
    private static String placement(String type, String quantity, String priceChoice) {
        return "4\n" + RESTAURANT + "\n" + ITEM + "\n" + quantity + "\ndone\n" + type
                + "\nStreet\nCity\n\n0\n0\n" + (type.equals("3") ? AT.plusSeconds(60) + "\n" : "") + priceChoice + "\n0\n";
    }
    private ConsoleApplication app(String input, Map<String, DynamicPricingStrategy> choices) {
        return new ConsoleApplication(authentication, catalog, orders, assignment, payments, restaurants, CLOCK,
                choices, new StringReader(input), new PrintWriter(output));
    }
    private void run(String input) { app(input, strategies).run(); }
    private String text() { return output.toString(); }
    private static Restaurant restaurant(UUID manager) {
        return new Restaurant(RESTAURANT, manager, "Sample", new GeoLocation(0, 0), false,
                BigDecimal.ZERO, 5, new Menu(RESTAURANT, List.of()));
    }
    private static Order order(UUID customer) {
        return new StandardOrder(ORDER, customer, RESTAURANT, List.of(new OrderItem(ITEM, "Meal", BigDecimal.TEN, 1)),
                new DeliveryAddress("Street", "City", null, new GeoLocation(0, 0)), AT);
    }
}
