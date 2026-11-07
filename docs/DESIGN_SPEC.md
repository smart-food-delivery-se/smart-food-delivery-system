# Smart Food Delivery Management System — Design Specification

**Status:** Proposed baseline (v1.0) for team review — not yet a frozen implementation contract  
**Scope:** Phase 1 + Phase 2; all five course sprints  
**Language:** Java 25, Maven  
**Architecture:** Presentation → Application/Service → Domain; repositories are interfaces implemented in Persistence  
**Patterns:** Strategy (driver assignment, delivery fee, dynamic pricing, discounts); Observer (notifications)

This document defines proposed **types, data, public behavior, and relationships**, not implementation code. Method declarations below are *API signatures for design review*. Some choices are explicit team design decisions, because the assignment does not prescribe exact APIs or numerical policy values.

## A. Conventions and invariants

- Use `UUID` for object IDs; `BigDecimal` for money; `Instant` for timestamps; `Clock` for deterministic time-dependent behavior; `Optional<T>` for expected absence.
- Fields are `private`. Expose only necessary accessors; no blanket setters. Return immutable/defensive views of collections.
- `Customer` and `Manager` extend `User`; order types extend `Order`; driver types extend `Driver`.
- Orders belong to **one** restaurant. An `OrderItem` stores its unit-price snapshot at order time, so later menu price changes do not rewrite an old order.
- `Order` owns lifecycle guards; `OrderService` handles persistence and event publication. Pending → Confirmed → Preparing → Ready → Out for Delivery → Delivered, with cancellation from Pending only. An assigned driver is mandatory before Out for Delivery. Delivered orders are immutable.
- `DriverAssignmentService` verifies both availability and type-specific suitability **before** passing candidates to a strategy. A selection strategy only ranks eligible candidates.
- Driver pickup distance = driver → restaurant; delivery distance = restaurant → customer. Bicycle/motorcycle limits use delivery distance; electric range uses both segments.
- Price formula: **total = subtotal + deliveryFee + positiveSurcharge − discount**. Apply *one* dynamic pricing strategy per order; promotional pricing delegates to one discount strategy. Express orders require the express pricing strategy. This rule avoids charging express fees/discounts twice; combinations of simultaneous promotions, peak, and express are outside this baseline until the team explicitly designs them.
- Inject dependencies through constructors. Persist first and publish corresponding notifications only after a successful state change/assignment; never notify for failed transitions.
- Each `*Repository` is a domain-facing interface. In-memory implementations are in `repository.memory`. Domain objects do not depend on repositories, UI, or external services.
- Exceptions may initially use `IllegalArgumentException`, `IllegalStateException`, and `NoSuchElementException`; explicit custom exception types can be approved later if they provide a real benefit.
- No numeric fee, discount, vehicle limit, address format, or peak-hours constant is prescribed by the assignment. See **Unresolved business rules** below.

### Recommended Java package map

```text
com.smartfooddelivery
├── domain.model        # entities, value objects, order/driver subtypes
├── domain.enums         # statuses
├── service              # use cases
├── strategy.driver
├── strategy.delivery
├── strategy.pricing
├── strategy.discount
├── observer
├── integration           # notification + payment adapters
├── repository            # interfaces
├── repository.memory     # in-memory implementations
└── presentation          # console UI and composition root
```

## B. Domain model — 20 types

All listed `get...()` accessors are read-only. Constructors should validate required input, and IDs are provided or generated once.

| Type | Private fields (proposed) | Public API / behavioral methods |
|---|---|---|
| `abstract User` | `UUID id`, `String fullName`, `String email`, `String passwordHash` | `getId(): UUID`, `getFullName(): String`, `getEmail(): String`, `matchesPassword(String candidate): boolean` (verify against the stored hash without exposing it) |
| `Customer extends User` | `String phoneNumber` | `getPhoneNumber(): String` + inherited accessors |
| `Manager extends User` | no additional state required | inherited accessors; class identity separates manager from customer |
| `Restaurant` | `UUID id`, `UUID managerId`, `String name`, `GeoLocation location`, `boolean open`, `BigDecimal minimumOrderValue`, `double deliveryRadiusKm`, `Menu menu` | `isOpen(): boolean`, `setOpen(boolean): void`, `isInDeliveryZone(DeliveryAddress): boolean`, `getMenu(): Menu`, `getId(): UUID`, `getManagerId(): UUID`, `getLocation(): GeoLocation`, `getMinimumOrderValue(): BigDecimal` |
| `Menu` | `UUID restaurantId`, `List<MenuItem> items` | `getAvailableItems(): List<MenuItem>`, `findItem(UUID itemId): Optional<MenuItem>`, `getItems(): List<MenuItem>` (read-only) |
| `MenuItem` | `UUID id`, `String name`, `BigDecimal price`, `boolean available` | `isAvailable(): boolean`, `getPrice(): BigDecimal`, `getId(): UUID`, `getName(): String`, `setAvailability(boolean): void`, `changePrice(BigDecimal): void` |
| `abstract Order` | `UUID id`, `UUID customerId`, `UUID restaurantId`, `List<OrderItem> items`, `DeliveryAddress deliveryAddress`, `OrderStatus status`, `UUID assignedDriverId` (nullable), `PriceBreakdown priceBreakdown` (nullable until placement), `Payment payment` (nullable), `Instant createdAt` | `getId(): UUID`, `getCustomerId(): UUID`, `getRestaurantId(): UUID`, `getItems(): List<OrderItem>`, `getDeliveryAddress(): DeliveryAddress`, `getStatus(): OrderStatus`, `getAssignedDriverId(): Optional<UUID>`, `getPriceBreakdown(): Optional<PriceBreakdown>`, `getPayment(): Optional<Payment>`, `getCreatedAt(): Instant`, `calculateSubtotal(): BigDecimal`, `transitionTo(OrderStatus next): void`, `cancel(): void`, `assignDriver(UUID driverId): void`, `setPriceBreakdown(PriceBreakdown): void`, `attachPayment(Payment): void`, `validateTypeRules(Clock): void` (abstract), `requiresExpressPricing(): boolean` (abstract) |
| `StandardOrder extends Order` | none | `validateTypeRules(Clock): void`, `requiresExpressPricing(): boolean` (false) |
| `ExpressOrder extends Order` | none | `validateTypeRules(Clock): void`, `requiresExpressPricing(): boolean` (true) |
| `ScheduledOrder extends Order` | `Instant scheduledFor` | `getScheduledFor(): Instant`, `validateTypeRules(Clock): void` (must be in future when placed), `requiresExpressPricing(): boolean` (false) |
| `OrderItem` | `UUID menuItemId`, `String itemNameSnapshot`, `BigDecimal unitPriceSnapshot`, `int quantity` | `getMenuItemId(): UUID`, `getQuantity(): int`, `getUnitPriceSnapshot(): BigDecimal`, `getLineTotal(): BigDecimal` |
| `DeliveryAddress` | `String street`, `String city`, `String details`, `GeoLocation location` | `isStructurallyValid(): boolean`, `getLocation(): GeoLocation`, `getStreet(): String`, `getCity(): String` |
| `GeoLocation` | `double latitude`, `double longitude` | `getLatitude(): double`, `getLongitude(): double`, `distanceKmTo(GeoLocation other): double` |
| `abstract Driver` | `UUID id`, `String fullName`, `GeoLocation currentLocation`, `DriverStatus status`, `double averageSpeedKmh` | `getId(): UUID`, `getCurrentLocation(): GeoLocation`, `getStatus(): DriverStatus`, `isAvailable(): boolean`, `getAverageSpeedKmh(): double`, `markBusy(): void`, `markAvailable(): void`, `updateLocation(GeoLocation): void`, `supportsDelivery(Order order, double pickupKm, double deliveryKm): boolean` (abstract) |
| `BicycleDriver extends Driver` | `double maxDeliveryKm` | `supportsDelivery(Order, double pickupKm, double deliveryKm): boolean` |
| `MotorcycleDriver extends Driver` | `double maxDeliveryKm` | `supportsDelivery(Order, double pickupKm, double deliveryKm): boolean` |
| `CarDriver extends Driver` | `int maxItemsPerOrder` | `supportsDelivery(Order, double pickupKm, double deliveryKm): boolean` (total quantities must fit capacity) |
| `ElectricVehicleDriver extends Driver` | `double remainingRangeKm` | `supportsDelivery(Order, double pickupKm, double deliveryKm): boolean` (range must cover both legs), `getRemainingRangeKm(): double` |
| `Payment` | `UUID id`, `UUID orderId`, `BigDecimal amount`, `PaymentStatus status` | `getStatus(): PaymentStatus`, `getAmount(): BigDecimal`, `markPaid(): void`, `markFailed(): void` |
| `PriceBreakdown` | `BigDecimal subtotal`, `BigDecimal deliveryFee`, `BigDecimal surcharge`, `BigDecimal discount`, `BigDecimal total` | `getSubtotal(): BigDecimal`, `getDeliveryFee(): BigDecimal`, `getSurcharge(): BigDecimal`, `getDiscount(): BigDecimal`, `getTotal(): BigDecimal` |

**Domain constructors (key signatures; all fields private):**

```text
protected User(UUID id, String fullName, String email, String passwordHash)
Customer(UUID id, String fullName, String email, String passwordHash, String phoneNumber)
Manager(UUID id, String fullName, String email, String passwordHash)
Restaurant(UUID id, UUID managerId, String name, GeoLocation location,
           boolean open, BigDecimal minimumOrderValue, double deliveryRadiusKm, Menu menu)
Menu(UUID restaurantId, List<MenuItem> items)
MenuItem(UUID id, String name, BigDecimal price, boolean available)
protected Order(UUID id, UUID customerId, UUID restaurantId, List<OrderItem> items,
                DeliveryAddress address, Instant createdAt)
StandardOrder(UUID id, UUID customerId, UUID restaurantId, List<OrderItem> items,
              DeliveryAddress address, Instant createdAt)
ExpressOrder(UUID id, UUID customerId, UUID restaurantId, List<OrderItem> items,
             DeliveryAddress address, Instant createdAt)
ScheduledOrder(UUID id, UUID customerId, UUID restaurantId, List<OrderItem> items,
               DeliveryAddress address, Instant createdAt, Instant scheduledFor)
OrderItem(UUID menuItemId, String itemNameSnapshot, BigDecimal unitPriceSnapshot, int quantity)
DeliveryAddress(String street, String city, String details, GeoLocation location)
GeoLocation(double latitude, double longitude)
protected Driver(UUID id, String fullName, GeoLocation currentLocation, double averageSpeedKmh)
BicycleDriver(UUID id, String fullName, GeoLocation location, double speedKmh, double maxDeliveryKm)
MotorcycleDriver(UUID id, String fullName, GeoLocation location, double speedKmh, double maxDeliveryKm)
CarDriver(UUID id, String fullName, GeoLocation location, double speedKmh, int maxItemsPerOrder)
ElectricVehicleDriver(UUID id, String fullName, GeoLocation location, double speedKmh, double remainingRangeKm)
Payment(UUID id, UUID orderId, BigDecimal amount)
PriceBreakdown(BigDecimal subtotal, BigDecimal deliveryFee, BigDecimal surcharge, BigDecimal discount)
```

`Order` starts in `PENDING`; `Driver` starts in `AVAILABLE`; `Payment` starts in `PENDING`; `PriceBreakdown` computes and validates `total`. Validate zero/negative money, invalid coordinates, null IDs, empty lists, and quantities at appropriate boundaries. No public method may mutate a delivered order.

## C. Enums — 3 types

| Enum | Exact constants |
|---|---|
| `OrderStatus` | `PENDING`, `CONFIRMED`, `PREPARING`, `READY`, `OUT_FOR_DELIVERY`, `DELIVERED`, `CANCELLED` |
| `DriverStatus` | `AVAILABLE`, `BUSY` |
| `PaymentStatus` | `PENDING`, `PAID`, `FAILED` |

## D. Application services — 7 types

Dependency columns describe **constructor-injected collaborators**, not extra fields owned by entities.

| Class | Constructor dependencies | Public API | Core responsibility |
|---|---|---|---|
| `AuthenticationService` | `UserRepository` | `login(String email, String password): User` | Check customer/manager credentials; reject invalid login without exposing stored credentials. Password verification should use a team-approved secure hash implementation; never compare plaintext passwords or expose stored hashes. |
| `CatalogService` | `RestaurantRepository` | `getOpenRestaurants(): List<Restaurant>`, `getAvailableMenuItems(UUID restaurantId): List<MenuItem>` | Hide closed restaurants and unavailable items. |
| `OrderService` | `UserRepository`, `RestaurantRepository`, `OrderRepository`, `DeliveryPolicyService`, `PricingService`, `OrderEventPublisher`, `Clock` | `placeOrder(Order draft, DynamicPricingStrategy pricingStrategy): Order`, `getOrder(UUID orderId): Order`, `cancelOrder(UUID orderId): void`, `changeStatus(UUID orderId, OrderStatus next): void` | Validate order, catalogue availability, quantities, price snapshots and policy; store order; publish status change only after successful update. |
| `DeliveryPolicyService` | none | `validate(Order order, Restaurant restaurant): void` | Validate address, restaurant delivery zone, and minimum subtotal; throw on violation. |
| `DriverAssignmentService` | `OrderRepository`, `DriverRepository`, `RestaurantRepository`, `DriverSelectionStrategy`, `OrderEventPublisher` | `assignDriver(UUID orderId): Driver` | Collect available/eligible drivers, apply selection, update both driver and order, persist, then publish assignment event. |
| `PricingService` | `DeliveryFeeStrategy`, `Clock` | `calculatePrice(Order order, Restaurant restaurant, DynamicPricingStrategy pricingStrategy): PriceBreakdown` | Compute distance, delivery fee, chosen dynamic pricing adjustment and final bill. Reject a strategy incompatible with an express order. |
| `PaymentService` | `OrderRepository`, `PaymentProcessor` | `processCash(UUID orderId): Payment` | Create one cash payment for the order total, reject invalid/duplicate payments, persist result in order. Must run before delivery completes under baseline policy. |

**Key placement rule:** The UI collects order details, then `OrderService.placeOrder(...)` verifies every `OrderItem.menuItemId` against the restaurant's current menu, checks availability and quantity, and verifies/derives the price from the authoritative `MenuItem`. A client-provided price snapshot is **never trusted** without checking it against the catalog.

**Key lifecycle rule:** `Order.transitionTo(...)` recognizes only the specified adjacent lifecycle transitions, and `Order.cancel()` only permits cancellation while PENDING. Before `OUT_FOR_DELIVERY`, require an assigned driver; only READY orders can be assigned a driver in this baseline.

**Transaction note:** The current sequential in-memory driver assignment follows Assignment Persistence Policy v1.0 below. It is not transactionally atomic: repositories retain shared object references, and save failures can leave partial in-memory changes. Atomic assignment would require a separately approved persistence/concurrency design.

## E. Strategy Pattern — 13 types

The interface methods below are the contracts; implementations provide the algorithms.

| Type | Private configuration (if any) | Public API |
|---|---|---|
| `DriverSelectionStrategy` (interface) | — | `selectDriver(Order order, Restaurant restaurant, List<Driver> eligibleDrivers): Optional<Driver>` |
| `NearestDriverStrategy` | none | `selectDriver(Order, Restaurant, List<Driver>): Optional<Driver>` — smallest driver-to-restaurant distance |
| `FastestDriverStrategy` | none | `selectDriver(Order, Restaurant, List<Driver>): Optional<Driver>` — estimated minutes for pickup + delivery using driver speed |
| `DeliveryFeeStrategy` (interface) | — | `calculateFee(double deliveryDistanceKm): BigDecimal` |
| `DistanceBasedDeliveryFeeStrategy` | `BigDecimal baseFee`, `BigDecimal feePerKm` | `calculateFee(double deliveryDistanceKm): BigDecimal` |
| `DynamicPricingStrategy` (interface) | — | `supports(Order order): boolean`, `calculateAdjustment(Order order, BigDecimal subtotal, Instant atTime): BigDecimal` — **signed adjustment** |
| `NormalPricingStrategy` | none | `supports(Order): boolean`, `calculateAdjustment(Order, BigDecimal, Instant): BigDecimal` — zero |
| `PeakHourPricingStrategy` | `ZoneId zoneId`, `LocalTime peakStart`, `LocalTime peakEnd`, `BigDecimal surchargeRate` | `supports(Order): boolean`, `calculateAdjustment(Order, BigDecimal, Instant): BigDecimal` — applies only inside configured hours |
| `ExpressPricingStrategy` | `BigDecimal expressSurcharge` | `supports(Order): boolean` (express only), `calculateAdjustment(Order, BigDecimal, Instant): BigDecimal` — positive express charge |
| `PromotionalPricingStrategy` | `DiscountStrategy discountStrategy` | `supports(Order): boolean`, `calculateAdjustment(Order, BigDecimal, Instant): BigDecimal` — negative discount, exactly once |
| `DiscountStrategy` (interface) | — | `calculateDiscount(BigDecimal eligibleSubtotal): BigDecimal` — never negative or above subtotal |
| `NoDiscountStrategy` | none | `calculateDiscount(BigDecimal): BigDecimal` — zero |
| `PercentageDiscountStrategy` | `BigDecimal rate` (0–1) | `calculateDiscount(BigDecimal): BigDecimal` |

**Pricing integration contract:** Let `adjustment = dynamicStrategy.calculateAdjustment(...)`. Then `surcharge = max(adjustment, 0)` and `discount = max(-adjustment, 0)`. `PriceBreakdown` computes `subtotal + deliveryFee + surcharge − discount`. Do not add express surcharge in both `ExpressOrder` and `ExpressPricingStrategy`. For this baseline, `supports(order)` on normal/peak/promotional excludes express orders; express requires the express strategy.

### Delivery Pricing Policy v1.0 — team approved

- Delivery fee = `baseFee + (feePerKm × deliveryDistanceKm)`, using restaurant-to-customer distance in kilometres.
- Configure both rates through `DistanceBasedDeliveryFeeStrategy(BigDecimal baseFee, BigDecimal feePerKm)`; no default rates are prescribed.
- Both rates must be non-null and nonnegative; zero rates are valid. Reject invalid rates with `IllegalArgumentException`.
- Distance must be finite and nonnegative. Reject negative values, NaN, and either infinity with `IllegalArgumentException`. No maximum delivery distance is imposed by this fee strategy.
- Zero distance charges the configured base fee, subject to final monetary rounding.
- Use `BigDecimal` for monetary calculations. Convert the validated distance with `BigDecimal.valueOf(double)`.
- Finalized monetary results use **two decimal places** and **`RoundingMode.HALF_UP`**. Preserve configured rates and intermediate calculations without rounding; `calculateFee(double deliveryDistanceKm)` rounds only after multiplying the rate by the distance and adding the base fee.
- Preserve the existing `DeliveryFeeStrategy.calculateFee(double deliveryDistanceKm): BigDecimal` contract. This strategy calculates delivery fees only; dynamic surcharges and promotional discounts remain separate responsibilities.

**Bill finalization:** `PriceBreakdown` retains exact components and an exact derived total. T15 `PricingService` supplies finalized two-decimal components, so the resulting total has two decimal places without changing the value object's public API or arithmetic.

### T13 Dynamic Pricing and Discount Policy — team approved

- Preserve the Strategy interfaces and public method signatures listed above. Implementations calculate amounts without mutating an order or applying amounts to an existing bill.
- Normal, peak-hour, and promotional pricing support orders for which `requiresExpressPricing()` is false; express pricing supports orders for which it is true. `supports(null)` returns false. Adjustment calculations reject null/incompatible orders, null or negative subtotals, and null pricing instants with `IllegalArgumentException`.
- Normal pricing returns `0.00`. Express pricing returns the configured non-null, nonnegative express surcharge, finalized to two decimal places with `RoundingMode.HALF_UP`.
- Configure peak pricing through `PeakHourPricingStrategy(ZoneId zoneId, LocalTime peakStart, LocalTime peakEnd, BigDecimal surchargeRate)`. All parameters are required. The surcharge rate is nonnegative, may be zero, and has no arbitrary maximum.
- Peak start is inclusive and peak end is exclusive. Intervals crossing midnight are supported; equal start/end times are invalid. Evaluate the supplied `Instant` in the configured `ZoneId`, using local wall time, including during daylight-saving overlaps. Never consult the system's current time.
- Inside the interval, the peak adjustment is `subtotal × surchargeRate`; outside it, the adjustment is `0.00`. Keep multiplication exact and finalize only the resulting adjustment to two decimals with `HALF_UP`.
- Configure percentage discounts through `PercentageDiscountStrategy(BigDecimal rate)`. Reject null rates and rates outside the inclusive range [0, 1].
- Percentage-discount subtotals must be non-null, nonnegative, and exactly representable in cents without discarding nonzero fractional digits. Accept trailing zeros (`10.0000`); reject fractional cents (`0.005`), even when the rate is zero. Do not round invalid input into validity.
- Calculate the percentage discount as `eligibleSubtotal × rate`, then round once to two decimals with `HALF_UP`. Cent-representable subtotals and the rate bound ensure the result never exceeds the eligible subtotal.
- `NoDiscountStrategy` accepts any non-null, nonnegative subtotal and returns `0.00`.
- Configure promotions through `PromotionalPricingStrategy(DiscountStrategy discountStrategy)` with a non-null calculator. Delegate once per calculation, preserve the selected calculator's subtotal restrictions, and negate its finalized discount. Reject null, negative, over-subtotal, or fractional-cent calculator results with `IllegalStateException` rather than silently correcting them.
- No strategy accumulates adjustments or discounts across calls. The caller selects one dynamic strategy per order and includes its signed result exactly once in `total = subtotal + deliveryFee + surcharge − discount`; no automatic stacking or additional express charge is introduced. T15 `PricingService` coordinates this calculation; order placement remains a separate integration task.
- These policies define configurable behavior, not default peak hours, time zones, rates, or surcharges. `Order`, `ExpressOrder`, and `PriceBreakdown` remain unchanged by T13.

### T15 Pricing and Payment Coordination — approved completion policy

- `PricingService(DeliveryFeeStrategy, Clock)` sums recorded item line totals exactly through `Order.calculateSubtotal()`, then finalizes the completed food subtotal once to two decimals with `HALF_UP`. Individual item prices and line totals are not rounded prematurely. The finalized subtotal is passed to the selected dynamic strategy; direct calls to percentage-discount strategies still reject fractional-cent input.
- Require matching order/restaurant identifiers and a delivery location. Check the selected strategy's `supports(order)` contract before calculating. Use restaurant-to-customer distance for the configured delivery fee, and supply the injected clock's instant to exactly one adjustment calculation.
- Reject null/negative monetary results before rounding, null adjustments, and discounts above the eligible subtotal. Finalize bill components to two decimals with `HALF_UP`; split the signed adjustment into surcharge or discount exactly once. Return a new `PriceBreakdown` without modifying or persisting the order.
- `Order.getPriceBreakdown()` and `Order.getPayment()` return empty optionals until attached. `setPriceBreakdown` rejects null, delivered orders, and pricing changes after a payment is attached. `attachPayment` rejects null, delivered orders, duplicate payments, and payments belonging to another order. Existing lifecycle transitions remain unchanged.
- Payment ownership is checked through a package-private helper on `Payment`; its existing public API is preserved.
- `PaymentService(OrderRepository, PaymentProcessor).processCash(UUID)` retrieves an existing order, rejects delivered orders, duplicate requests, missing pricing, nonpositive totals, and totals not already representable in cents. It creates one PENDING payment for the finalized order total.
- Processor acceptance (`true`) leaves the payment PENDING. Rejection (`false`) marks it FAILED. Attach the resulting payment and save the order once. Processor exceptions propagate before attachment or persistence; processors must not change the payment status themselves. No uncollected cash is marked PAID.
- Cash-collection confirmation has no approved `PaymentService` method and remains a later integration concern. No additional public collection method or payment method is introduced. Repository persistence failures propagate; no transactional or concurrent-request guarantees are added by this sequential in-memory baseline.

### T16 Driver Selection — team approved

- Preserve `DriverSelectionStrategy.selectDriver(Order, Restaurant, List<Driver>): Optional<Driver>`. Both strategies validate required inputs and rank only the supplied candidates; they do not filter availability/eligibility, assign drivers, modify domain state, persist, or publish notifications.
- `NearestDriverStrategy` selects the minimum driver-to-restaurant pickup distance using `GeoLocation.distanceKmTo` in one pass without sorting.
- `FastestDriverStrategy` calculates the restaurant-to-customer delivery distance once, then calculates each candidate's `ETA_minutes = ((pickupKm + deliveryKm) / averageSpeedKmh) * 60`. Use the same positive, finite configured speed for both legs; exclude preparation, waiting, and traffic delays. Reject invalid route calculations or non-finite estimated times.
- Both strategies return `Optional.empty()` for an empty candidate list and retain the first candidate in the supplied list on equal distances or equal ETAs. No tolerance or additional tie-breaker is introduced.

### T24 Assignment Persistence Policy v1.0 — team approved

- `DriverAssignmentService(OrderRepository, DriverRepository, RestaurantRepository, DriverSelectionStrategy, OrderEventPublisher)` exposes only `assignDriver(UUID orderId): Driver` under the approved public contract.
- Require an existing READY order with no assigned driver, its matching restaurant, and valid pickup/delivery locations. Missing order/restaurant lookups raise `NoSuchElementException`; null identifiers or invalid geography raise `IllegalArgumentException`. Invalid lifecycle state, duplicate assignment, and repository/strategy contract violations raise `IllegalStateException`.
- Retrieve drivers through `DriverRepository.findAll()`, preserve repository iteration order, exclude unavailable drivers, and evaluate each available driver's polymorphic `supportsDelivery(order, pickupKm, deliveryKm)`. Calculate pickup from driver to restaurant and delivery from restaurant to customer with the existing geographic API. Do not duplicate vehicle formulas.
- Pass an unmodifiable eligible-candidate list to the injected strategy. If no available/eligible driver exists, or the strategy returns `Optional.empty()`, throw `IllegalStateException` before service-owned state changes. A null result or a returned object outside the eligible list is a strategy contract violation; a replacement object sharing a candidate's ID is not accepted as that candidate.
- Recheck order assignment preconditions and selected-driver availability before mutation. Retain the selection strategy's approved first-candidate tie policy; add no fallback algorithm or concurrency infrastructure.
- Successful sequence: associate the selected driver through `Order.assignDriver`, mark that driver BUSY, save the updated order, save the updated driver, then publish `OrderEventPublisher.publishDriverAssigned`. Do not transition order status or change other drivers.
- If either save throws, propagate the exception. Do not publish the event, retry, or automatically roll back. Shared object references mean that the order can remain assigned and the driver BUSY even if a save fails; a later duplicate-assignment check may therefore reject a retry. Transactional atomicity is not guaranteed, and no unassign API is introduced.
- Publish only after both saves succeed. The existing publisher logs observer failures and continues delivery according to Notification Policy v1.0; these delivery failures do not undo a successful assignment. Customer and selected-driver notifications are handled by their existing observers; restaurant assignment notifications remain excluded.

## F. Observer Pattern — 5 types

| Type | Private fields / dependencies | Public API |
|---|---|---|
| `OrderObserver` (interface) | — | `onStatusChanged(Order order, OrderStatus before, OrderStatus after): void`, `onDriverAssigned(Order order, Driver driver): void` |
| `OrderEventPublisher` | `List<OrderObserver> observers` | `register(OrderObserver): void`, `unregister(OrderObserver): void`, `publishStatusChanged(Order, OrderStatus before, OrderStatus after): void`, `publishDriverAssigned(Order, Driver): void` |
| `CustomerNotificationObserver` | `NotificationSender sender` | implements both `OrderObserver` callbacks; sends status and assignment notifications to customer ID |
| `RestaurantNotificationObserver` | `NotificationSender sender`, `RestaurantRepository restaurants` | implements both callbacks; sends relevant order status notifications to restaurant manager ID |
| `DriverNotificationObserver` | `NotificationSender sender` | implements both callbacks; sends relevant assignment/status notifications to assigned driver ID |

Observers choose whether a specific event applies to their recipient; the publisher never embeds text formatting or delivery-specific messages. Tests mock `NotificationSender`. Notification failures must not roll back an otherwise valid order transition in this baseline; record/report the failure as appropriate.

### Notification Policy v1.0 — team approved

- Notify the customer identified by `order.getCustomerId()` on every successful status change (including OUT_FOR_DELIVERY, DELIVERED, and CANCELLED), and on driver assignment.
- Notify the restaurant manager when the order becomes CONFIRMED, PREPARING, READY, or CANCELLED. Resolve the restaurant through `RestaurantRepository.findById(order.getRestaurantId())`, then use its manager ID; never substitute the restaurant ID for the manager ID.
- Notify only the assigned driver on assignment, OUT_FOR_DELIVERY, and DELIVERED. Resolve status-event recipients from the order's assigned driver ID. Assignment callbacks must receive the driver whose ID is stored on the order.
- Services publish only after the corresponding business update and persistence succeed. The publisher does not modify domain state, persist changes, or reproduce the order lifecycle transition table.
- Reject null event arguments, unchanged status pairs, a new status that differs from the order's current status, and assignment events whose driver differs from the order's stored assignment, with `IllegalArgumentException`. Concrete callbacks reuse this validation.
- Register observers without duplicates (using equality); unregistering an absent observer is a no-op. Reject null registration/removal arguments. Keep the observer collection private.
- Publish synchronously in registration order using an observer snapshot. Registration changes during a callback affect subsequent publications; the current publication retains its initial snapshot. No concurrency framework is introduced.
- Catch each observer's `RuntimeException`, report it with `java.util.logging.Logger` at WARNING level, and continue notifying the remaining observers. Do not rethrow notification failures to undo or report failure of an already-successful business operation.
- Messages use order/status/driver identifiers and necessary event text, without customer contact details or credentials. Notification output is delegated to `NotificationSender`.
- **T14 dependency completion authorized:** `Restaurant`, `RestaurantRepository`, and `RestaurantNotificationObserver` are implemented together with the required `Menu` domain dependency, using the existing `MenuItem`. No in-memory restaurant repository or catalog service is introduced. Restaurant identity, manager, name, location, and menu are required; minimum order value is nonnegative and the configurable radius is finite and nonnegative. The zone check delegates to the existing `GeoLocation.distanceKmTo` and includes the configured radius boundary; it does not validate address text or enforce order minimums. Menu defensively copies its item list and exposes unmodifiable collections through its approved API.
- For relevant manager notifications, a missing restaurant or a repository result with the wrong restaurant ID raises `IllegalStateException`. Sender and repository failures propagate to the publisher, which logs them and continues with other observers. Irrelevant status events and validated assignment events do not trigger a restaurant lookup or manager notification.

## G. External integration ports/adapters — 4 types

| Type | Private fields | Public API |
|---|---|---|
| `NotificationSender` (interface) | — | `send(UUID recipientId, String message): void` |
| `ConsoleNotificationSender` | none | `send(UUID recipientId, String message): void` |
| `PaymentProcessor` (interface) | — | `process(Payment payment): boolean` |
| `CashPaymentProcessor` | none | `process(Payment payment): boolean` |

Only **cash** is required. The `PaymentService` owns decisions about valid amounts and state changes; the processor is an interchangeable/mocked integration boundary. No card gateway or real-money integration is implied.

### T26 Gmail Email Notifications — implemented policy

- `integration.EmailService(String username, String password)` provides `sendEmail(String to, String subject, String body): void`. It follows the instructor's Jakarta Mail flow: `Properties`, `Session.getInstance` with an `Authenticator` returning `PasswordAuthentication`, `MimeMessage`, sender/TO recipient/subject/plain-text body, then one `Transport.send(message)` invocation. Eclipse Angus supplies the Jakarta Mail implementation; Dotenv supplies configuration loading. No Spring Mail or external email API is introduced.
- Gmail SMTP uses `smtp.gmail.com:587`, authentication, STARTTLS enabled **and required**, hostname verification, and TLS 1.2/1.3. Connection, read, and write socket timeouts are each 10 seconds. Debug/authentication tracing is disabled. EmailService validates nonblank credentials and a single valid sender address at configuration time; message validation requires one valid destination, a nonblank single-line subject, and a nonblank body. Recipient lists, groups, and CR/LF in address/subject fields are rejected. UTF-8 is used for the subject and plain-text body.
- `integration.EmailNotificationSender(UserRepository users, EmailService emailService)` implements the unchanged `NotificationSender.send(UUID recipientId, String message): void` contract. It resolves the UUID through the shared UserRepository, verifies identity and Customer subtype, and delivers only to that customer's registered `getEmail()`. Missing, mismatched, or non-customer accounts are rejected rather than routing email to an unrelated user. Subject: `Smart Food Delivery — Order Update`; body contains a greeting, the existing observer's actual order/status or assignment text, and a closing. SMTP is not duplicated in observers or services.
- Main always registers the three existing console observers. When SMTP credentials are configured, it additionally registers exactly one CustomerNotificationObserver with EmailNotificationSender. The two customer observers serve distinct channels: one console delivery and one email attempt for each published customer event. Restaurant and driver observers retain console delivery only. There is no extra publisher, duplicate event publication, or additional email observer.
- OrderService and DriverAssignmentService retain their existing save-before-publication behavior. Customer email covers every successful status change, approved cancellation, and driver assignment under Notification Policy v1.0. Rejected changes and failed saves publish no success event. Persistence restoration and startup publish no events and send no emails.
- MessagingException is converted to a meaningful sanitized IllegalStateException, without the original exception chain or SMTP account/recipient contents. The existing publisher logs this failure at WARNING, continues other observer callbacks, and never rolls back an already-persisted business change. No automatic retries are attempted. Startup only validates local configuration; it does not verify SMTP credentials with Gmail or claim successful delivery.
- Main loads `Dotenv.configure().ignoreIfMissing().load()` and reads `EMAIL_USERNAME` and `EMAIL_PASSWORD` through `dotenv.get`. Process environment variables take precedence over `.env`. Missing/blank credentials leave email disabled with a clear startup message and preserve console operation. Malformed dotenv configuration or locally invalid SMTP settings also report email disabled without exposing values or blocking unrelated features. The local `.env` and its variants are ignored by Git; `.env.example` contains placeholders only. SMTP credentials remain outside repository data and are never persisted.

**Running with email:** copy `.env.example` to a local `.env` in the application's working directory, replace placeholders with your Gmail address and a Google-generated App Password (not your regular Google password), or set the same two environment variables. Retain Main's required pricing/driver JVM properties and its existing `smartfood.data.directory` configuration. In IntelliJ, run `com.smartfooddelivery.presentation.Main` with those VM options. For a command-line launch, run Maven `compile dependency:build-classpath -Dmdep.includeScope=runtime -Dmdep.outputFile=target/runtime-classpath.txt`, then use `target/classes` plus the generated runtime classpath with `java` and the existing JVM options. No email is sent by startup; a successful order event triggers delivery. During tests, inject/mock EmailService and never call the real Transport against Gmail.

## H. Persistence — 8 types

| Type | Private fields | Public API |
|---|---|---|
| `UserRepository` (interface) | — | `findById(UUID): Optional<User>`, `findByEmail(String): Optional<User>`, `save(User): void` |
| `InMemoryUserRepository` | `Map<UUID, User> users` | implements `UserRepository` |
| `RestaurantRepository` (interface) | — | `findById(UUID): Optional<Restaurant>`, `findAll(): List<Restaurant>`, `save(Restaurant): void` |
| `InMemoryRestaurantRepository` | `Map<UUID, Restaurant> restaurants` | implements `RestaurantRepository` |
| `OrderRepository` (interface) | — | `findById(UUID): Optional<Order>`, `findAll(): List<Order>`, `save(Order): void` |
| `InMemoryOrderRepository` | `Map<UUID, Order> orders` | implements `OrderRepository` |
| `DriverRepository` (interface) | — | `findById(UUID): Optional<Driver>`, `findAll(): List<Driver>`, `save(Driver): void` |
| `InMemoryDriverRepository` | `Map<UUID, Driver> drivers` | implements `DriverRepository` |

Repository methods may be extended if an acceptance test demonstrates a real need. These in-memory implementations do not promise durable storage after the application terminates.

### T25 File Persistence — implemented policy

- Normal execution uses `repository.file.FileUserRepository`, `FileRestaurantRepository`, `FileDriverRepository`, and `FileOrderRepository`, behind the unchanged repository interfaces. All in-memory implementations remain available. Main loads users and drivers before restaurants and orders, shares these instances, and retains its existing services, strategies, console, and notification wiring.
- Data directory: JVM property `smartfood.data.directory`, default relative directory `data`. Files are `users.json`, `restaurants.json`, `orders.json`, and `drivers.json`. Missing files represent empty stores and are created on the first successful save; startup never seeds or overwrites records. The default runtime directory is ignored by Git; any custom directory inside the checkout must also be ignored locally.
- Constructor contracts: `FileUserRepository(Path directory)`; `FileDriverRepository(Path directory)`; `FileRestaurantRepository(Path directory, UserRepository users)`; `FileOrderRepository(Path directory, UserRepository users, RestaurantRepository restaurants, DriverRepository drivers)`. Each loads once, returns shared object references, replaces records by UUID on save, and preserves first-saved order and immutable list snapshots. User email lookup remains exact and case-sensitive.
- JSON schema v1 is an object with `schemaVersion: 1` and a `records` array. Top-level records have an allowlisted `type` discriminator. Unknown types, duplicate UUID records, duplicate JSON keys, trailing content, missing/unknown fields, invalid schemas, invalid domain values, and dangling customer/manager/restaurant/driver references fail clearly without rewriting the file. Duplicate UUIDs in an input file are rejected as ambiguous; saving an existing UUID replaces that record, consistent with the existing repository contract.
- Jackson Databind and its Java-time module provide JSON/Instant support. Field visibility is enabled **only for serialization** in the private persistence mapper, including fields without getters. No plaintext passwords are written: User's existing PBKDF2 hash string carries its salt and algorithm/iteration metadata unchanged. Parser and constructor error contents are suppressed at the file-loading boundary to avoid exposing stored account data. No generic polymorphic deserialization or reflective mutation of domain fields is used.
- Loading explicitly calls the existing domain constructors. Payment status is restored through `markPaid`/`markFailed`; pricing and payments are attached before order lifecycle replay. Order history is replayed through existing transition/cancellation/assignment guards without calling services or publishing events. A historical scheduled timestamp is retained even when it is now in the past; placement-time scheduling checks are not rerun on historical data. Re-encoding each reconstructed record must match the input structure and numeric values, preventing silent field loss. Decimal values and scales are retained; Instant uses ISO-8601 text.
- Identity and relationships remain UUID-based as in the existing model. Each repository retains one current object per UUID; order restoration does not construct duplicate Customer, Restaurant, or Driver instances. Payment remains owned by its containing order. Snapshot price/item values do not depend on today's menu values.
- Mutating a returned object alone does not update JSON. Call the owning repository's `save(entity)` after approved mutations (including nested menu changes and payment collection). Existing services already save their order/driver updates. A save writes the entire current repository snapshot, including changes to other cached references; this is explicit repository-level flushing, not automatic persistence on reads or shutdown.
- Saves serialize and validate before replacement, write a temporary sibling file, force file content to storage, and request atomic replacement. If atomic replacement is unsupported, save fails and preserves the existing file; no silent non-atomic fallback is used. Sibling `.lock` files coordinate writers, and comparison with the originally loaded file revision rejects stale writers or externally changed/deleted files. Reload after a stale-writer error; repositories do not merge independent snapshots. Repositories are intended for sequential service use, not concurrent operations on one repository instance.
- I/O failures propagate as understandable `IllegalStateException`s. No cross-file transaction or complete power-loss durability guarantee is made. Existing shared-reference mutation semantics remain: an unsuccessful save can leave an in-memory object changed, while the previous file remains intact. Driver assignment still saves the order first and driver second; failure between files may leave a partial assignment on disk and requires explicit recovery, not an invented rollback policy.

## I. Presentation — 2 types

| Type | Fields/dependencies | Public API |
|---|---|---|
| `Main` | none (composition root) | `public static void main(String[] args)` — constructs dependencies, loads seed data, registers observers, launches app |
| `ConsoleApplication` | `AuthenticationService`, `CatalogService`, `OrderService`, `DriverAssignmentService`, `PaymentService`, `RestaurantRepository`, `Clock`, labeled configured pricing strategies, injectable input/output | `run(): void` — manages console interactions without implementing business rules |

Console UI is a proposed approach: the course document does not mandate a website or GUI.

### T19 Console Policy — team approved

The console implementation uses this constructor (all arguments required):

```java
ConsoleApplication(AuthenticationService authentication, CatalogService catalog,
                   OrderService orders, DriverAssignmentService driverAssignment,
                   PaymentService payments, RestaurantRepository restaurants,
                   Clock clock, Map<String, DynamicPricingStrategy> pricingStrategies,
                   Readable input, PrintWriter output)
```

- Main (T20) supplies shared dependencies, the creation clock, and a nonempty map of labeled pricing strategies with approved deployment configuration. ConsoleApplication copies the map, preserves choice order, and offers only strategies whose `supports(order)` accepts the draft. It selects exactly one strategy and creates no services, repositories, or strategies. Standard, Express, and Scheduled creation uses the existing constructors; OrderService validates the completed draft.
- Input/output are borrowed and are not closed by the console. Input is read one line at a time. `run()` returns on Exit or EOF, clears the session, and flushes output. `/back` cancels the current interaction and returns to the main menu. Invalid choices, numbers, IDs, timestamps, and expected service/domain rejections produce messages and return to the menu. Password text is passed unchanged to AuthenticationService and is never printed by the application; terminal input echo depends on the caller-supplied input environment.
- Public navigation: `1` open restaurants, `2` available restaurant menu and prices, `3` login, `0` exit. Empty catalogs are reported. Current Restaurant has no name accessor, so restaurant display uses its UUID. Catalog access uses the documented CatalogService methods.
- Customer navigation: `3` logout, `4` place Standard/Express/Scheduled order, `5` view own order by ID, `6` cancel own order, `7` initiate own cash-payment request, plus public catalog and Exit. Customer identity is always taken from the authenticated Customer. Cancellation and payment eligibility are delegated to existing services.
- Manager navigation: `3` logout, `5` view restaurant order by ID, `6` request status change, `7` request driver assignment, plus public catalog and Exit. Before any order display or mutation, resolve the order's restaurant through the injected RestaurantRepository and require its manager ID to equal the authenticated Manager ID. This lookup also supports currently closed restaurants. Managers cannot place customer orders, cancel customer orders, or initiate customer payments through this menu. Status validation and assignment eligibility remain in the existing services/domain.
- Unauthenticated users cannot invoke order operations. Only Customer and Manager logins establish console sessions; no driver authentication/menu is introduced. Ownership or manager association is verified before exposing order data or calling mutation services. The approved OrderService methods have no actor parameter: console-level authorization does **not** guarantee authorization for direct callers of OrderService, PaymentService, or DriverAssignmentService.
- OrderService has no collection/query API: order display is by UUID, not an automatic list of all customer/restaurant orders. A future listing feature needs an approved application-service query contract; the console does not query OrderRepository directly or maintain a duplicate order store.
- Notifications remain entirely in the existing publisher/observers; the console neither registers observers nor publishes events. Cash-payment acceptance remains PENDING, not confirmed collection; no collection-confirmation service API exists.
- CatalogService is a T11 dependency. An existing implementation was found on local remote-tracking refs `origin/feature/restaurant-catalog` and `origin/feature/restaurant-menu` (identical CatalogService.java). Integrating teammate code requires explicit direction; T19 must not create a competing implementation or switch/merge branches automatically.

## J. Relationships for UML class diagram

- **Inheritance:** `User` ⇢ `Customer`, `Manager`; `Order` ⇢ `StandardOrder`, `ExpressOrder`, `ScheduledOrder`; `Driver` ⇢ four driver subclasses.
- **Composition/ownership:** `Restaurant` (1) contains `Menu` (1); `Menu` (1) contains `MenuItem` (0..*); `Order` (1) contains `OrderItem` (1..*); `Order` (1) contains `DeliveryAddress` (1) and `PriceBreakdown` (0..1); `Order` (1) links to `Payment` (0..1).
- **Associations by ID:** `Customer` (1) places `Order` (0..*); `Restaurant` (1) receives `Order` (0..*); `Manager` (1) manages `Restaurant` (0..*); `Order` (0..1) references assigned `Driver` (1). These links are stored by `UUID`, not necessarily direct object fields.
- **Strategies:** `DriverAssignmentService` depends on `DriverSelectionStrategy`; `PricingService` depends on `DeliveryFeeStrategy` and receives a `DynamicPricingStrategy` for each pricing request; `PromotionalPricingStrategy` depends on `DiscountStrategy`.
- **Observers:** `OrderEventPublisher` holds `OrderObserver` subscribers; 3 notification observers implement it and depend on `NotificationSender`.
- **Repositories:** application services depend on repository interfaces; the in-memory classes implement those interfaces.
- **No domain-to-presentation or domain-to-persistence dependencies.**

## K. User-story coverage and primary owners

| Stories | Responsible types | High-value tests |
|---|---|---|
| US1.1 | `AuthenticationService`, `UserRepository`, `User` | valid/invalid credentials; customer/manager |
| US1.2–1.3 | `CatalogService`, `Restaurant`, `Menu`, `MenuItem` | closed restaurant excluded; unavailable item excluded; price correct |
| US2.1–2.2 | `OrderService`, `Order`, `OrderItem` | PENDING on creation; subtotal; reject empty, invalid quantity, unavailable item |
| US2.3 | `DeliveryPolicyService`, `Restaurant`, `DeliveryAddress`, `GeoLocation` | outside radius, below minimum, invalid address |
| US2.4 | `Order`, `OrderService` | PENDING cancellation allowed; PREPARING denied; CANCELLED persisted |
| US3.1–3.2 | `DriverAssignmentService`, `DriverSelectionStrategy`, driver subtypes | available/eligible only; Busy on assign; no candidate; nearest/fastest |
| US3.3–3.4 | `OrderEventPublisher`, observers, `NotificationSender` | notify on success, not on failure; assigned/out/delivered messages verified with Mockito |
| US4.1 | `Order`, `OrderService`, `OrderStatus` | each allowed step; skipped/backward forbidden; Delivered immutable |
| US4.2–4.3 | `PricingService`, fee/dynamic/discount strategies, `PriceBreakdown` | distance fee, normal/peak/express/promo, rounding, no double adjustment |
| US4.4 | `PaymentService`, `Payment`, `CashPaymentProcessor` | valid/invalid amount, paid/failed status, duplicate rejected |
| US5.1–5.2 | order subclasses; `Clock` | standard/express/scheduled behavior; scheduled future time |
| US5.3–5.4 | driver subclasses | bicycle/motorcycle range, car capacity, EV remaining range |

**Testing baseline:** JUnit 5, Mockito for notification/payment/time dependencies (inject `Clock`), JaCoCo in Maven, GitHub Actions, and SonarQube. Proposed internal target: ≥80% line coverage for core domain/services with meaningful assertions; not stated as a professor-defined threshold. Coverage does not replace negative-path tests.

## L. Unresolved business rules — team must approve before freezing

1. Currency identity remains open. Bill finalization is defined by the approved T15 policy above; finalized monetary results use two decimal places and `RoundingMode.HALF_UP`.
2. Minimum order value and whether restaurant minimum is checked on **food subtotal** (recommend yes).
3. Delivery radius by restaurant; coordinate validity and distance formula (straight-line vs road distance; recommend clearly documented straight-line approximation for the course project).
4. Deployment values for the configurable base fee and price per kilometre remain open; the delivery-fee formula and validation are approved in Delivery Pricing Policy v1.0 above. Actual peak-hour window/timezone, surcharge rate, express surcharge, and promotional discount rate remain configurable deployment choices; their validation, calculation, and interval semantics are approved in the T13 policy above.
5. Vehicle speeds, bicycle/motorcycle distance limits, car max quantity, electric vehicle range consumption.
6. Whether selected strategies may stack (baseline says **no**, one dynamic pricing strategy per order).
7. Driver assignment uses the READY baseline and T24 Assignment Persistence Policy v1.0 above. Notification targeting and failure reporting follow Notification Policy v1.0; the assignment service integrates the existing publisher. Application wiring, OrderService integration, and the concrete restaurant repository remain separate tasks.
8. Credentials/password hashing approach and sample-data management; never commit real credentials.
9. UI choice (baseline: console), and whether an actual SQL database or persistent storage is needed.
10. Whether the professor has separately specified acceptance-test percentages or SonarQube quality gate parameters (assignment PDF gives none).

## M. Definition of done for each implemented class

- Proposed signature and dependency relationships have been reviewed by the team before coding.
- All relevant acceptance criteria have passing JUnit 5 tests, including invalid inputs and state boundaries.
- No duplicated business rules, unexpected public setters, circular package dependencies, or unexplained magic numbers.
- New code goes through a feature branch and Pull Request; a second teammate reviews it; tests and CI pass before merge.
- One complete class (including all its fields/methods) is documented with Javadoc; UML reflects the **final** code rather than an outdated plan.

**Total:** 20 domain + 3 enums + 7 services + 13 strategy + 5 observer + 4 integration + 8 persistence + 2 presentation = **62 proposed Java types**. No extra Java types are required for this baseline, although the team may approve justified changes.
