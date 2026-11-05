package com.smartfooddelivery.service;

import com.smartfooddelivery.domain.model.DeliveryAddress;
import com.smartfooddelivery.domain.model.GeoLocation;
import com.smartfooddelivery.domain.model.Menu;
import com.smartfooddelivery.domain.model.Order;
import com.smartfooddelivery.domain.model.OrderItem;
import com.smartfooddelivery.domain.model.Restaurant;
import com.smartfooddelivery.domain.model.StandardOrder;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

class DeliveryPolicyServiceTest {
    private static final UUID RESTAURANT_ID = UUID.fromString("00000000-0000-4000-8000-000000001701");
    private static final UUID MANAGER_ID = UUID.fromString("00000000-0000-4000-8000-000000001702");
    private static final UUID CUSTOMER_ID = UUID.fromString("00000000-0000-4000-8000-000000001703");
    private static final UUID ORDER_ID = UUID.fromString("00000000-0000-4000-8000-000000001704");
    private static final UUID ITEM_ID = UUID.fromString("00000000-0000-4000-8000-000000001705");
    private static final GeoLocation RESTAURANT_LOCATION = new GeoLocation(31, 35);
    private static final GeoLocation FAR_LOCATION = new GeoLocation(32, 35);
    private static final Instant CREATED_AT = Instant.parse("2026-01-01T10:00:00Z");

    private DeliveryPolicyService service;

    @BeforeEach
    void setUp() {
        service = new DeliveryPolicyService();
    }

    @Test
    void shouldAcceptOrderThatSatisfiesEveryPolicy() {
        Order order = order(address("Main St", "Amman", RESTAURANT_LOCATION), "10.00", 2);

        assertDoesNotThrow(() -> service.validate(order, restaurant("20.00", 5)));
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   "})
    void shouldRejectBlankStreet(String street) {
        Order order = order(address(street, "Amman", RESTAURANT_LOCATION), "10.00", 1);

        assertThrows(IllegalArgumentException.class, () -> service.validate(order, restaurant("0", 5)));
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   "})
    void shouldRejectBlankCity(String city) {
        Order order = order(address("Main St", city, RESTAURANT_LOCATION), "10.00", 1);

        assertThrows(IllegalArgumentException.class, () -> service.validate(order, restaurant("0", 5)));
    }

    @Test
    void shouldRejectAddressWithoutLocation() {
        Order order = order(address("Main St", "Amman", null), "10.00", 1);

        assertThrows(IllegalArgumentException.class, () -> service.validate(order, restaurant("0", 5)));
    }

    @Test
    void shouldAcceptAddressExactlyOnDeliveryRadiusBoundary() {
        double distanceKm = RESTAURANT_LOCATION.distanceKmTo(FAR_LOCATION);
        Order order = order(address("Main St", "Amman", FAR_LOCATION), "10.00", 1);

        assertDoesNotThrow(() -> service.validate(order, restaurant("0", distanceKm)));
    }

    @Test
    void shouldRejectAddressJustOutsideDeliveryRadius() {
        double distanceKm = RESTAURANT_LOCATION.distanceKmTo(FAR_LOCATION);
        Order order = order(address("Main St", "Amman", FAR_LOCATION), "10.00", 1);

        assertThrows(IllegalArgumentException.class,
                () -> service.validate(order, restaurant("0", Math.nextDown(distanceKm))));
    }

    @Test
    void shouldAcceptSubtotalExactlyEqualToMinimum() {
        Order order = order(address("Main St", "Amman", RESTAURANT_LOCATION), "10.00", 2);

        assertDoesNotThrow(() -> service.validate(order, restaurant("20.00", 5)));
    }

    @Test
    void shouldRejectSubtotalJustBelowMinimum() {
        Order order = order(address("Main St", "Amman", RESTAURANT_LOCATION), "10.00", 2);

        assertThrows(IllegalArgumentException.class,
                () -> service.validate(order, restaurant("20.01", 5)));
    }

    @Test
    void shouldCompareMinimumByValueRegardlessOfScale() {
        Order order = order(address("Main St", "Amman", RESTAURANT_LOCATION), "10", 2);

        assertDoesNotThrow(() -> service.validate(order, restaurant("20.000", 5)));
    }

    @Test
    void shouldRejectInvalidAddressBeforeCheckingZoneOrMinimum() {
        Order order = order(address(" ", "Amman", FAR_LOCATION), "1.00", 1);

        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> service.validate(order, restaurant("100", 0)));

        org.junit.jupiter.api.Assertions.assertEquals("Delivery address is invalid.", exception.getMessage());
    }

    @Test
    void shouldRejectNullOrder() {
        assertThrows(IllegalArgumentException.class, () -> service.validate(null, restaurant("0", 5)));
    }

    @Test
    void shouldRejectNullRestaurant() {
        Order order = order(address("Main St", "Amman", RESTAURANT_LOCATION), "10.00", 1);

        assertThrows(IllegalArgumentException.class, () -> service.validate(order, null));
    }

    private static DeliveryAddress address(String street, String city, GeoLocation location) {
        return new DeliveryAddress(street, city, null, location);
    }

    private static Order order(DeliveryAddress address, String unitPrice, int quantity) {
        OrderItem item = new OrderItem(ITEM_ID, "Sample Item", new BigDecimal(unitPrice), quantity);
        return new StandardOrder(ORDER_ID, CUSTOMER_ID, RESTAURANT_ID, List.of(item), address, CREATED_AT);
    }

    private static Restaurant restaurant(String minimumOrderValue, double radiusKm) {
        return new Restaurant(RESTAURANT_ID, MANAGER_ID, "Sample Restaurant", RESTAURANT_LOCATION, true,
                new BigDecimal(minimumOrderValue), radiusKm, new Menu(RESTAURANT_ID, List.of()));
    }
}
