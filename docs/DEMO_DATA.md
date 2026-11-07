# Optional demo initialization

Run `com.smartfooddelivery.presentation.Main` with JDK 25. Seeding is disabled
unless the JVM property `smartfood.demo.seed` is `true`.

In IntelliJ, open **Run > Edit Configurations > Main**, choose **Modify options >
Add VM options**, and use the following local demo settings (pricing amounts here
are example deployment values, not prescribed production rates):

```text
-Dsmartfood.delivery.baseFee=5.00 -Dsmartfood.delivery.feePerKm=1.50 -Dsmartfood.pricing.expressSurcharge=3.00 -Dsmartfood.driver.selection=nearest -Dsmartfood.data.directory=data -Dsmartfood.demo.seed=true
```

Relative paths resolve from the run configuration's working directory. For an
isolated demo, replace `data` with an absolute path to a separate directory;
quote the whole `-Dsmartfood.data.directory=...` option if it contains spaces.
Keep your existing pricing options if already configured.

Configure these variables locally, with independently chosen strong passwords,
in the ignored `.env` file in the application's working directory, in the Main
run configuration's **Environment variables** field, or in the environment
inherited by IntelliJ:

| Variable | Login identifier |
|---|---|
| `SMARTFOOD_DEMO_CUSTOMER_PASSWORD` | `customer@demo.example` |
| `SMARTFOOD_DEMO_MANAGER_PASSWORD` | `manager@demo.example` |

Main loads `.env` through the existing Dotenv library. Process environment
variables take precedence over `.env`, including blank values (remove a blank
override to use the file). `.env.example` contains placeholders only; `.env`
holds local values and is ignored by Git. Open `.env` locally in your editor to
retrieve demo login passwords; do not print it into logs or share it.
Do not put passwords in VM options, production source,
shared run configurations, Git, or documentation. Keep the run configuration
local (do not enable “Store as project file”). No default password exists.
Passwords are passed unchanged to the existing `User.hashPassword` PBKDF2
implementation, and login uses the existing authentication service.

Remove `-Dsmartfood.demo.seed=true` (or change it to `false`) after initialization.
You may then remove the two demo password environment variables. JSON data and
account passwords remain saved; changing the variables does not reset passwords.

## Fixtures

All names and contact details are fictional. The manager owns both restaurants.
Both start OPEN, with a minimum subtotal of 10.00 and an 8 km delivery radius.
Every item starts available. Prices and vehicle settings are demo choices only.

| Restaurant | Location (latitude, longitude) | Menu items and prices |
|---|---|---|
| Olive Courtyard Kitchen | 31.5326, 35.0998 | Falafel Plate 18.00; Grilled Chicken Bowl 32.00; Garden Salad 16.00 |
| Stone Oven Table | 31.5350, 35.1030 | Margherita Pizza 28.00; Roasted Vegetable Flatbread 24.00; Lentil Soup 14.00 |

Four drivers start AVAILABLE near the restaurants at (31.5330, 35.1000):

| Type | Speed | Limit |
|---|---|---|
| BicycleDriver | 15 km/h | 5 km delivery distance |
| MotorcycleDriver | 35 km/h | 15 km delivery distance |
| CarDriver | 30 km/h | 20 total item quantities |
| ElectricVehicleDriver | 30 km/h | 80 km remaining range |

For example, order one Falafel Plate to `12 Demo Street`, `Hebron`, at
(31.5340, 35.1010). This meets the minimum and delivery zone, and all four demo
drivers are eligible initially. Console restaurant selection displays UUIDs;
select Restaurants, then copy an ID into Restaurant menu to view its items.

## Persistence and failure behavior

Initialization uses the exact file-backed repositories passed to application
services. It creates `users.json`, `restaurants.json` (including menus), and
`drivers.json` in the configured directory. It creates no orders or payments;
`orders.json` is created only when an actual order is saved. Existing order and
payment data is untouched. Repository lock files may also appear.

IDs derive from the fixed `smartfood/demo/v1/` namespace. Existing restaurant and
driver IDs are skipped, including changed opening states, prices, locations, and
BUSY statuses. Existing accounts are preserved, including hashes. Account ID/type/
email conflicts stop initialization instead of taking over another account.
Missing or blank credentials stop initialization before any demo saves.
Credentials are required only for accounts that do not exist yet.

Repeated successful initialization performs no saves. If only some fixtures
exist, it creates the missing ones. The existing repository writes a complete
JSON snapshot when adding an entity, retaining existing records; no persistence
implementation is changed. Files are never deleted or reset by the initializer.
There is no transaction across files: an I/O failure may leave partial additions;
the failure propagates and a later run resumes safely. Corrupt files and stale
repository revisions retain their existing fail-fast behavior.

Initialization saves directly through repositories, has no event publisher or
notification sender, and sends no emails. SMTP configuration and normal order
notification behavior are unchanged.

Verification: run `mvn clean verify` with Java 25. `DemoDataInitializerTest` uses
JUnit temporary directories and generated test passwords, reloads real JSON
repositories, launches Main in separate JVMs for opt-in/startup/restart checks,
guards Jakarta Mail transport with Mockito, checks repeat-run bytes, and checks
existing edited entities and persisted orders remain unchanged.
