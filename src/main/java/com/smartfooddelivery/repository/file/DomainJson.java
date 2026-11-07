package com.smartfooddelivery.repository.file;

import com.fasterxml.jackson.annotation.JsonAutoDetect;
import com.fasterxml.jackson.annotation.PropertyAccessor;
import com.fasterxml.jackson.core.JsonFactory;
import com.fasterxml.jackson.core.StreamReadFeature;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.cfg.JsonNodeFeature;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.smartfooddelivery.domain.enums.DriverStatus;
import com.smartfooddelivery.domain.enums.OrderStatus;
import com.smartfooddelivery.domain.enums.PaymentStatus;
import com.smartfooddelivery.domain.model.BicycleDriver;
import com.smartfooddelivery.domain.model.CarDriver;
import com.smartfooddelivery.domain.model.Customer;
import com.smartfooddelivery.domain.model.DeliveryAddress;
import com.smartfooddelivery.domain.model.Driver;
import com.smartfooddelivery.domain.model.ElectricVehicleDriver;
import com.smartfooddelivery.domain.model.ExpressOrder;
import com.smartfooddelivery.domain.model.GeoLocation;
import com.smartfooddelivery.domain.model.Manager;
import com.smartfooddelivery.domain.model.Menu;
import com.smartfooddelivery.domain.model.MenuItem;
import com.smartfooddelivery.domain.model.MotorcycleDriver;
import com.smartfooddelivery.domain.model.Order;
import com.smartfooddelivery.domain.model.OrderItem;
import com.smartfooddelivery.domain.model.Payment;
import com.smartfooddelivery.domain.model.PriceBreakdown;
import com.smartfooddelivery.domain.model.Restaurant;
import com.smartfooddelivery.domain.model.ScheduledOrder;
import com.smartfooddelivery.domain.model.StandardOrder;
import com.smartfooddelivery.domain.model.User;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** Private-field access is serialization-only; restoration never sets fields reflectively. */
final class DomainJson {
    private static final Set<Class<?>> TYPES = Set.of(Customer.class, Manager.class, Restaurant.class,
            StandardOrder.class, ExpressOrder.class, ScheduledOrder.class, BicycleDriver.class,
            MotorcycleDriver.class, CarDriver.class, ElectricVehicleDriver.class);

    private DomainJson() { }

    static ObjectMapper mapper() {
        return new ObjectMapper(JsonFactory.builder().enable(StreamReadFeature.STRICT_DUPLICATE_DETECTION).build())
                .registerModule(new JavaTimeModule())
                .setVisibility(PropertyAccessor.ALL, JsonAutoDetect.Visibility.NONE)
                .setVisibility(PropertyAccessor.FIELD, JsonAutoDetect.Visibility.ANY)
                .enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS)
                .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
                .configure(JsonNodeFeature.STRIP_TRAILING_BIGDECIMAL_ZEROES, false)
                .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
    }

    static ObjectNode write(ObjectMapper mapper, Object entity) {
        if (entity == null || !TYPES.contains(entity.getClass())) {
            throw new IllegalArgumentException("Unsupported persistence entity type.");
        }
        ObjectNode node = mapper.valueToTree(entity);
        node.put("type", entity.getClass().getSimpleName());
        return node;
    }

    static User user(JsonNode n) {
        UUID id = id(n, "id");
        String name = text(n, "fullName"), email = text(n, "email"), hash = text(n, "passwordHash");
        return switch (text(n, "type")) {
            case "Customer" -> new Customer(id, name, email, hash, text(n, "phoneNumber"));
            case "Manager" -> new Manager(id, name, email, hash);
            default -> throw invalid();
        };
    }

    static Restaurant restaurant(JsonNode n) {
        if (!text(n, "type").equals("Restaurant")) throw invalid();
        JsonNode menu = field(n, "menu");
        List<MenuItem> items = new ArrayList<>();
        for (JsonNode item : array(menu, "items")) {
            items.add(new MenuItem(id(item, "id"), text(item, "name"), money(item, "price"), flag(item, "available")));
        }
        UUID restaurantId = id(n, "id");
        if (!restaurantId.equals(id(menu, "restaurantId"))) throw invalid();
        return new Restaurant(restaurantId, id(n, "managerId"), text(n, "name"), location(field(n, "location")),
                flag(n, "open"), money(n, "minimumOrderValue"), number(n, "deliveryRadiusKm"),
                new Menu(restaurantId, items));
    }

    static Driver driver(JsonNode n) {
        UUID id = id(n, "id");
        String name = text(n, "fullName");
        GeoLocation location = location(field(n, "currentLocation"));
        double speed = number(n, "averageSpeedKmh");
        Driver driver = switch (text(n, "type")) {
            case "BicycleDriver" -> new BicycleDriver(id, name, location, speed, number(n, "maxDeliveryKm"));
            case "MotorcycleDriver" -> new MotorcycleDriver(id, name, location, speed, number(n, "maxDeliveryKm"));
            case "CarDriver" -> new CarDriver(id, name, location, speed, integer(n, "maxItemsPerOrder"));
            case "ElectricVehicleDriver" -> new ElectricVehicleDriver(id, name, location, speed, number(n, "remainingRangeKm"));
            default -> throw invalid();
        };
        if (DriverStatus.valueOf(text(n, "status")) == DriverStatus.BUSY) driver.markBusy();
        return driver;
    }

    static Order order(JsonNode n) {
        List<OrderItem> items = new ArrayList<>();
        for (JsonNode item : array(n, "items")) {
            items.add(new OrderItem(id(item, "menuItemId"), text(item, "itemNameSnapshot"),
                    money(item, "unitPriceSnapshot"), integer(item, "quantity")));
        }
        JsonNode addressNode = field(n, "deliveryAddress");
        DeliveryAddress address = new DeliveryAddress(nullableText(addressNode, "street"), nullableText(addressNode, "city"),
                nullableText(addressNode, "details"), optionalLocation(field(addressNode, "location")));
        UUID id = id(n, "id"), customer = id(n, "customerId"), restaurant = id(n, "restaurantId");
        Instant created = Instant.parse(text(n, "createdAt"));
        Order order = switch (text(n, "type")) {
            case "StandardOrder" -> new StandardOrder(id, customer, restaurant, items, address, created);
            case "ExpressOrder" -> new ExpressOrder(id, customer, restaurant, items, address, created);
            case "ScheduledOrder" -> new ScheduledOrder(id, customer, restaurant, items, address, created,
                    Instant.parse(text(n, "scheduledFor")));
            default -> throw invalid();
        };
        // Historical scheduled orders may now be in the past: placement-time checks are not rerun.
        JsonNode price = field(n, "priceBreakdown");
        if (!price.isNull()) {
            PriceBreakdown breakdown = new PriceBreakdown(money(price, "subtotal"), money(price, "deliveryFee"),
                    money(price, "surcharge"), money(price, "discount"));
            if (breakdown.getTotal().compareTo(money(price, "total")) != 0) throw invalid();
            order.setPriceBreakdown(breakdown);
        }
        JsonNode paymentNode = field(n, "payment");
        if (!paymentNode.isNull()) {
            Payment payment = new Payment(id(paymentNode, "id"), id(paymentNode, "orderId"), money(paymentNode, "amount"));
            switch (PaymentStatus.valueOf(text(paymentNode, "status"))) {
                case PAID -> payment.markPaid();
                case FAILED -> payment.markFailed();
                case PENDING -> { }
            }
            order.attachPayment(payment);
        }
        restoreLifecycle(order, OrderStatus.valueOf(text(n, "status")), nullableText(n, "assignedDriverId"));
        return order;
    }

    private static void restoreLifecycle(Order order, OrderStatus target, String driverId) {
        if (target == OrderStatus.CANCELLED) {
            order.cancel();
        } else {
            for (OrderStatus next : List.of(OrderStatus.CONFIRMED, OrderStatus.PREPARING, OrderStatus.READY,
                    OrderStatus.OUT_FOR_DELIVERY, OrderStatus.DELIVERED)) {
                if (order.getStatus() == OrderStatus.READY && driverId != null) order.assignDriver(UUID.fromString(driverId));
                if (order.getStatus() == target) break;
                order.transitionTo(next);
            }
        }
        if (driverId != null && order.getAssignedDriverId().isEmpty()) throw invalid();
    }

    /** Reject unknown/missing fields or lossy restoration, without exposing record contents. */
    static boolean equivalent(JsonNode left, JsonNode right) {
        if (left.isNumber() && right.isNumber()) return left.decimalValue().compareTo(right.decimalValue()) == 0;
        if (left.isObject() && right.isObject()) {
            if (left.size() != right.size()) return false;
            for (var entry : left.properties()) {
                if (!right.has(entry.getKey()) || !equivalent(entry.getValue(), right.get(entry.getKey()))) return false;
            }
            return true;
        }
        if (left.isArray() && right.isArray()) {
            if (left.size() != right.size()) return false;
            for (int i = 0; i < left.size(); i++) if (!equivalent(left.get(i), right.get(i))) return false;
            return true;
        }
        return left.equals(right);
    }

    private static GeoLocation optionalLocation(JsonNode n) { return n.isNull() ? null : location(n); }
    private static GeoLocation location(JsonNode n) { return new GeoLocation(number(n, "latitude"), number(n, "longitude")); }
    static UUID id(JsonNode n, String name) { return UUID.fromString(text(n, name)); }
    static JsonNode field(JsonNode n, String name) {
        if (!n.isObject() || !n.has(name)) throw invalid();
        return n.get(name);
    }
    static JsonNode array(JsonNode n, String name) {
        JsonNode value = field(n, name);
        if (!value.isArray()) throw invalid();
        return value;
    }
    static int integer(JsonNode n, String name) {
        JsonNode value = field(n, name);
        if (!value.isIntegralNumber() || !value.canConvertToInt()) throw invalid();
        return value.intValue();
    }
    private static String text(JsonNode n, String name) {
        JsonNode value = field(n, name);
        if (!value.isTextual()) throw invalid();
        return value.textValue();
    }
    private static String nullableText(JsonNode n, String name) { return field(n, name).isNull() ? null : text(n, name); }
    private static BigDecimal money(JsonNode n, String name) {
        JsonNode value = field(n, name);
        if (!value.isNumber()) throw invalid();
        return value.decimalValue();
    }
    private static double number(JsonNode n, String name) {
        double value = money(n, name).doubleValue();
        if (!Double.isFinite(value)) throw invalid();
        return value;
    }
    private static boolean flag(JsonNode n, String name) {
        JsonNode value = field(n, name);
        if (!value.isBoolean()) throw invalid();
        return value.booleanValue();
    }
    private static IllegalArgumentException invalid() { return new IllegalArgumentException("Invalid persistence record."); }
}
