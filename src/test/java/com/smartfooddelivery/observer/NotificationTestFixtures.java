package com.smartfooddelivery.observer;

import com.smartfooddelivery.domain.enums.OrderStatus;
import com.smartfooddelivery.domain.model.BicycleDriver;
import com.smartfooddelivery.domain.model.DeliveryAddress;
import com.smartfooddelivery.domain.model.Driver;
import com.smartfooddelivery.domain.model.GeoLocation;
import com.smartfooddelivery.domain.model.Menu;
import com.smartfooddelivery.domain.model.Order;
import com.smartfooddelivery.domain.model.OrderItem;
import com.smartfooddelivery.domain.model.Restaurant;
import com.smartfooddelivery.domain.model.StandardOrder;
import org.junit.jupiter.params.provider.Arguments;
import org.mockito.MockMakers;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.withSettings;

final class NotificationTestFixtures {
    static final UUID ORDER_ID = UUID.fromString("00000000-0000-4000-8000-000000000801");
    static final UUID CUSTOMER_ID = UUID.fromString("00000000-0000-4000-8000-000000000802");
    static final UUID RESTAURANT_ID = UUID.fromString("00000000-0000-4000-8000-000000000803");
    static final UUID DRIVER_ID = UUID.fromString("00000000-0000-4000-8000-000000000804");
    static final UUID MANAGER_ID = UUID.fromString("00000000-0000-4000-8000-000000000805");
    private NotificationTestFixtures() { }

    static <T> T mockPort(Class<T> type) {
        return mock(type, withSettings().mockMaker(MockMakers.PROXY));
    }

    static Driver driver() {
        return new BicycleDriver(DRIVER_ID, "Sample Driver", new GeoLocation(31, 35), 15, 10);
    }

    static Order orderAt(OrderStatus status) {
        Order order = new StandardOrder(ORDER_ID, CUSTOMER_ID, RESTAURANT_ID,
                List.of(new OrderItem(ORDER_ID, "Sample meal", BigDecimal.TEN, 1)),
                new DeliveryAddress("12 Main St", "Sample City", null, new GeoLocation(31, 35)),
                Instant.parse("2026-01-01T10:00:00Z"));
        if (status == OrderStatus.CANCELLED) {
            order.cancel();
            return order;
        }
        for (OrderStatus step : List.of(OrderStatus.CONFIRMED, OrderStatus.PREPARING, OrderStatus.READY,
                OrderStatus.OUT_FOR_DELIVERY, OrderStatus.DELIVERED)) {
            if (order.getStatus() == status) {
                break;
            }
            if (step == OrderStatus.OUT_FOR_DELIVERY) {
                order.assignDriver(DRIVER_ID);
            }
            order.transitionTo(step);
        }
        return order;
    }

    static Order assignedOrder() {
        Order order = orderAt(OrderStatus.READY);
        order.assignDriver(DRIVER_ID);
        return order;
    }

    static OrderStatus before(OrderStatus after) {
        return switch (after) {
            case CONFIRMED, CANCELLED -> OrderStatus.PENDING;
            case PREPARING -> OrderStatus.CONFIRMED;
            case READY -> OrderStatus.PREPARING;
            case OUT_FOR_DELIVERY -> OrderStatus.READY;
            case DELIVERED -> OrderStatus.OUT_FOR_DELIVERY;
            case PENDING -> throw new IllegalArgumentException("No status change enters PENDING");
        };
    }

    static Restaurant restaurant() {
        return new Restaurant(RESTAURANT_ID, MANAGER_ID, "Sample Restaurant", new GeoLocation(31, 35),
                true, BigDecimal.ZERO, 10, new Menu(RESTAURANT_ID, List.of()));
    }

    static Stream<Arguments> invalidStatusEvents() {
        Order confirmed = orderAt(OrderStatus.CONFIRMED);
        return Stream.of(
                Arguments.of(null, OrderStatus.PENDING, OrderStatus.CONFIRMED),
                Arguments.of(confirmed, null, OrderStatus.CONFIRMED),
                Arguments.of(confirmed, OrderStatus.PENDING, null),
                Arguments.of(confirmed, OrderStatus.CONFIRMED, OrderStatus.CONFIRMED),
                Arguments.of(confirmed, OrderStatus.PENDING, OrderStatus.READY));
    }

    static Stream<Arguments> invalidAssignmentEvents() {
        Driver unrelated = new BicycleDriver(MANAGER_ID, "Unrelated Driver", new GeoLocation(31, 35), 15, 10);
        return Stream.of(Arguments.of(null, driver()), Arguments.of(assignedOrder(), null),
                Arguments.of(orderAt(OrderStatus.READY), driver()), Arguments.of(assignedOrder(), unrelated));
    }
}
