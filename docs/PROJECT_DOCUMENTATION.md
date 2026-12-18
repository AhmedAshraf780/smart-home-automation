# Smart Home Automation & Energy Management System — Project Documentation

## 1. Deliverables Overview

### 1.1 System with GUI
A full-stack, multi-page web application built with **Java 21**, **Spring Boot 3.5.7**, **Thymeleaf**, **Spring JDBC**, and **PostgreSQL 16 (Docker)** running at `http://localhost:8081`. All smart devices, sensor readings, and energy estimates are simulated in software—no physical IoT hardware is required.

#### Multi-Page Web Interface
| Route | Page | Core Workflows |
|---|---|---|
| `/login` | Sign In & Registration | Session-based authentication with BCrypt password hashing, 5-attempt login lockout, session regeneration, CSRF protection, and first-user `OWNER` / subsequent `GUEST` self-registration. |
| `/` | Overview Dashboard | Clickable KPI cards (Households, Users, Rooms, Devices, Online, Active Alerts), 24-hour energy snapshot, quick device toggle, recent alerts with one-click acknowledge, recent automation history, and the live **Smart Home Hub (Singleton)** telemetry panel. |
| `/households` | Households & Users | Multi-tenant household creation, user creation or assignment of existing unassigned guests by email, dynamic per-household guest room and individual device permission checkboxes, and role overview (`OWNER`, `MEMBER`, `GUEST`). |
| `/devices` | Rooms & Smart Devices | Room creation, room-wide ON (Composite), multi-vendor device creation (`LIGHT`, `THERMOSTAT`, `PLUG`, `SENSOR` across `Vendor A` & `Vendor B`), live wattage display, inline brightness (0–100%) and target temperature (16–30 °C) controls, power toggle, simulated offline fault toggle, and device deletion. |
| `/groups` | Groups & Scenes | Hierarchical nested device groups (recursive Composite tree execution ON/OFF) and multi-device scenes with per-device ON/OFF target states. |
| `/automation` | Automation & Scheduling | Rule builder supporting `ALWAYS`, daily `TIME`, `TEMP_GT`, `TEMP_LT`, and immediate `DEVICE_ON` / `DEVICE_OFF` / `DEVICE_ONLINE` / `DEVICE_OFFLINE` triggers; enable/disable, manual execution, and execution history. |
| `/monitoring` | Monitoring & Alerts | Manual sensor readings for `SENSOR` devices, household-scoped user threshold subscriptions (`WARNING` / `CRITICAL`), severity-routed alerts with acknowledgement, 5-minute unacknowledged warning escalation, and manual alerts. |
| `/energy` | Energy Management | Per-household `COMFORT`, `ECO`, and `AWAY` strategy selection, baseline vs. estimated daily use & savings KPIs, daily energy reports, and a live device power wattage breakdown. |

#### Running the Application (Docker PostgreSQL)
```bash
# 1. Start PostgreSQL 16 container (creates database smart_home_final)
docker run -d --name smart-home-postgres \
  -e POSTGRES_DB=smart_home_final \
  -e POSTGRES_USER=postgres \
  -e POSTGRES_PASSWORD=postgres \
  -p 5432:5432 \
  -v smart-home-pgdata:/var/lib/postgresql/data \
  postgres:16-alpine

# 2. Build & run all 50 automated tests (unit + MockMvc + CSRF + PostgreSQL integration)
DB_PASSWORD=postgres mvn package

# 3. Start the web application at http://localhost:8081
DB_URL=jdbc:postgresql://localhost:5432/smart_home_final \
DB_USERNAME=postgres \
DB_PASSWORD=postgres \
java -jar target/smart-home-simple-1.0.0.jar
```

---

### 1.2 Design Patterns (7 Required + 1 Bonus = 8 GoF Patterns)

All **8 Gang of Four (GoF) patterns** live under `edu.smarthome.patterns` and are actively invoked during live user workflows in `HomeService` and `HomeController` (no unused or toy examples):

- **Creational (2):** Abstract Factory *(required)*, **Singleton *(bonus)***
- **Structural (2):** Adapter *(required)*, Composite *(required)*
- **Behavioral (4):** Command *(required)*, Observer *(required)*, Strategy *(required)*, Chain of Responsibility *(required)*

---

### 1.3 UML Class Diagram

The diagram below shows the major web/service components (`CsrfProtectionFilter`, `HomeController`, `HomeService`, `JdbcTemplate`), their relationships, and every concrete participant across all 8 implemented GoF design patterns.

> Visual interactive Excalidraw diagrams (generated via `https://mcp.excalidraw.com/`) are saved locally in [`docs/diagrams/`](diagrams/) and exported as shareable interactive boards below:

| # | Diagram / Pattern | Local `.excalidraw` File | Interactive Excalidraw Board |
|---|---|---|---|
| 0 | Architecture Overview (All 8 Patterns) | [`00-architecture-overview.excalidraw`](diagrams/00-architecture-overview.excalidraw) | [Open on Excalidraw](https://excalidraw.com/#json=29AYCsOi_rukcWXKEQGFk,HXmhLHSY5o6FHpAL4T8zjA) |
| 1 | Abstract Factory *(Creational)* | [`01-abstract-factory.excalidraw`](diagrams/01-abstract-factory.excalidraw) | [Open on Excalidraw](https://excalidraw.com/#json=YmRtHFJIvAgHf6YvCIpbN,oxj9N8pedtaNfK1uKCJp4Q) |
| 2 | Adapter *(Structural)* | [`02-adapter.excalidraw`](diagrams/02-adapter.excalidraw) | [Open on Excalidraw](https://excalidraw.com/#json=jSFi1YorUFzUubyA-V4oH,6PkXuMRvucPoPhmt6N0zXQ) |
| 3 | Composite *(Structural)* | [`03-composite.excalidraw`](diagrams/03-composite.excalidraw) | [Open on Excalidraw](https://excalidraw.com/#json=qLZaxpQ7yNPBkXGyguETY,DxgnHBDPyefSt4eavZ7Wyw) |
| 4 | Command *(Behavioral)* | [`04-command.excalidraw`](diagrams/04-command.excalidraw) | [Open on Excalidraw](https://excalidraw.com/#json=6tbfyKGIHEn9PBxX7J8MP,kPVLXZae6BrVh89MvUiESg) |
| 5 | Observer *(Behavioral)* | [`05-observer.excalidraw`](diagrams/05-observer.excalidraw) | [Open on Excalidraw](https://excalidraw.com/#json=kWvGUsPDrE7kRxVkCyTxs,EKGcv7A9KA048Nba8UGmWA) |
| 6 | Strategy *(Behavioral)* | [`06-strategy.excalidraw`](diagrams/06-strategy.excalidraw) | [Open on Excalidraw](https://excalidraw.com/#json=wV7pZ0QY2T4XgQPiMmeEK,yV7cxkzHv7c8awS_FqJQDw) |
| 7 | Chain of Responsibility *(Behavioral)* | [`07-chain-of-responsibility.excalidraw`](diagrams/07-chain-of-responsibility.excalidraw) | [Open on Excalidraw](https://excalidraw.com/#json=UUk7dQg3zz0njZ6TLrT4l,QOen7pAtuhIbpG4KRYNLGQ) |
| 8 | Singleton *(Creational — Bonus)* | [`08-singleton.excalidraw`](diagrams/08-singleton.excalidraw) | [Open on Excalidraw](https://excalidraw.com/#json=fZ156NdhOuKunamqjQGjv,-tzL2MFmjBv7rhquULNO3A) |

```mermaid
classDiagram
    %% Web & Service Layer
    CsrfProtectionFilter ..> HomeController : guards POST requests
    HomeController --> HomeService : delegates workflows
    HomeController ..> SmartHomeHub : reads snapshot()
    HomeService --> JdbcTemplate : persists state
    HomeService --> SmartHomeHub : getInstance()

    %% 1. Singleton (Bonus - Creational)
    class SmartHomeHub {
      -instance : SmartHomeHub$
      -invoker : Invoker
      -commandsExecuted : AtomicLong
      -eventsProcessed : AtomicLong
      -lastAppliedPolicy : AtomicReference~String~
      -SmartHomeHub()
      +getInstance() SmartHomeHub$
      +ratedPowerWatts(type) double
      +executeCommand(action) void
      +recordEvent(event) void
      +recordPolicyChange(policy) void
      +snapshot() Map
    }

    %% 2. Abstract Factory (Creational)
    HomeService ..> VendorFactories : selects vendor
    VendorFactories ..> DeviceFactory : returns
    DeviceFactory <|.. VendorAFactory
    DeviceFactory <|.. VendorBFactory
    VendorAFactory ..> DeviceAdapter : creates
    VendorBFactory ..> VendorBAdapter : creates
    class DeviceFactory {
      <<interface>>
      +createLight(name) SimulatedDevice
      +createThermostat(name) SimulatedDevice
      +createPlug(name) SimulatedDevice
      +createSensor(name) SimulatedDevice
      +create(name, type) SimulatedDevice
    }

    %% 3. Adapter (Structural)
    SimulatedDevice <|.. DeviceAdapter
    SimulatedDevice <|.. VendorBAdapter
    DeviceAdapter --> VendorPowerDevice : adapts
    VendorBAdapter --> VendorBDevice : adapts C to F
    class SimulatedDevice {
      <<interface>>
      +name() String
      +type() String
      +vendor() String
      +turnOn() void
      +turnOff() void
      +isOn() boolean
      +setBrightness(int) void
      +brightness() int
      +setTemperature(double) void
      +temperature() double
    }

    %% 4. Composite (Structural)
    HomeComponent <|.. DeviceLeaf
    HomeComponent <|.. RoomGroup
    RoomGroup o-- HomeComponent : children
    DeviceLeaf --> SimulatedDevice : wraps
    HomeService ..> RoomGroup : builds room and nested group trees
    class HomeComponent {
      <<interface>>
      +turnOn() void
      +turnOff() void
    }

    %% 5. Command (Behavioral)
    Action <|.. DevicePowerOnCommand
    Action <|.. DevicePowerOffCommand
    DevicePowerOnCommand --> SimulatedDevice : receiver
    DevicePowerOffCommand --> SimulatedDevice : receiver
    SmartHomeHub --> Invoker : owns shared invoker
    Invoker --> Action : executes
    HomeService ..> DevicePowerOnCommand : creates
    HomeService ..> DevicePowerOffCommand : creates
    class Action {
      <<interface>>
      +execute() void
    }
    class Invoker {
      -command : Action
      +setCommand(command) void
      +executeCommand() void
    }

    %% 6. Observer (Behavioral)
    HomeService --> EventSource : activity and device events
    EventSource o-- Listener : subscribers
    EventSource ..> Listener : notifies
    class EventSource {
      +subscribe(listener) void
      +unsubscribe(listener) void
      +publish(event, householdId) void
    }
    class Listener {
      <<interface>>
      +onEvent(event, householdId) void
    }

    %% 7. Strategy (Behavioral)
    EnergyPolicy <|.. ComfortPolicy
    EnergyPolicy <|.. EcoPolicy
    EnergyPolicy <|.. AwayPolicy
    EnergyPolicies ..> EnergyPolicy : selects
    HomeService ..> EnergyPolicies : resolves policy
    HomeService ..> EnergyContext : creates context
    HomeService ..> EnergyOperations : supplies DB operations
    EnergyContext o-- EnergyPolicy : strategy
    EnergyContext --> EnergyOperations : delegates ops
    class EnergyContext {
      -policy : EnergyPolicy
      -operations : EnergyOperations
      +setPolicy(policy) void
      +applyPolicy() void
    }
    class EnergyPolicy {
      <<interface>>
      +name() String
      +apply(operations) void
    }
    class EnergyOperations {
      <<interface>>
      +setPowerFactor(factor) void
      +turnOffTypes(types) void
    }

    %% 8. Chain of Responsibility (Behavioral)
    Handler <|-- CriticalHandler
    Handler <|-- WarningHandler
    Handler <|-- InfoHandler
    Handler --> Handler : nextHandler
    Handler ..> Alert : handles
    HomeService ..> Handler : builds severity chain
    class Handler {
      <<abstract>>
      -nextHandler : Handler
      +setNextHandler(next) void
      +handle(alert) void
      #process(alert) boolean
    }
```

---

### 1.4 Design Pattern Matrix

| Pattern (Category) | Design Problem | Participating Classes | Usage Scenario in This App | Benefit / Trade-off |
|---|---|---|---|---|
| **Abstract Factory** *(Creational)* | Create families of multi-vendor devices without coupling `HomeService` to vendor-specific adapter constructors. | `DeviceFactory` (abstract factory), `VendorAFactory`, `VendorBFactory` (concrete factories), `SimulatedDevice` (product), `VendorFactories` (selector), `HomeService` (client). | Adding a `Vendor A` light and a `Vendor B` thermostat on `/devices`, and reconstructing vendor adapters from stored PostgreSQL rows on every device operation. | **Benefit:** Centralizes vendor creation behind a uniform contract.<br>**Trade-off:** Adding a new device type requires extending `DeviceFactory` and every concrete factory. |
| **Adapter** *(Structural)* | Different device vendors expose incompatible SDKs and measurement units (e.g., Vendor B thermostats operate in Fahrenheit while the app uses Celsius). | `SimulatedDevice` (target), `DeviceAdapter` & `VendorBAdapter` (adapters), `VendorPowerDevice` & `VendorBDevice` (adaptees). | Toggling devices, adjusting brightness (0–100%), and setting a `Vendor B` thermostat to `23.5 °C` (converted internally to `74.3 °F` and back to `23.5 °C`). | **Benefit:** Uniform controls across heterogeneous hardware APIs with isolated unit conversion.<br>**Trade-off:** Requires maintaining an adapter wrapper class per vendor SDK. |
| **Composite** *(Structural)* | Perform unified ON/OFF operations across a single device, an entire room, or arbitrarily nested device groups using the same tree abstraction. | `HomeComponent` (component), `DeviceLeaf` (leaf), `RoomGroup` (composite), `HomeService` (client). | Clicking **Turn Room ON** on `/devices` or **Turn ON / OFF** on a parent group containing nested child groups on `/groups`; builds a recursive `RoomGroup`/`DeviceLeaf` tree with cycle protection. | **Benefit:** Clients invoke a single `turnOn()`/`turnOff()` call regardless of nesting depth.<br>**Trade-off:** Common `HomeComponent` interface is limited to shared operations; database graph still requires recursive assembly. |
| **Command** *(Behavioral)* | Decouple the request to power a device ON or OFF from the device receiver and centralize command execution. | `Action` (command), `DevicePowerOnCommand`, `DevicePowerOffCommand` (concrete commands), `Invoker` (invoker), `SimulatedDevice` (receiver), `SmartHomeHub` & `HomeService` (clients). | Every power state transition—toggling a device, running a scene, executing a group, or applying `AWAY` policy—instantiates `DevicePowerOnCommand` or `DevicePowerOffCommand` and executes it via `Invoker`. | **Benefit:** Cleanly separates command creation from execution and enables centralized command counting/logging.<br>**Trade-off:** Introduces extra command classes; an undo history stack is not yet persisted across HTTP requests. |
| **Observer** *(Behavioral)* | React to device state changes and user actions (logging activity alerts and firing immediate automation rules) without hardcoding every reaction inside device methods. | `EventSource` (subject), `Listener` (observer), `HomeService` (registers activity-alert listener and device-event rule evaluator). | Setting `Kitchen Sensor` offline immediately publishes `DEVICE_OFFLINE=<id>` to `deviceEvents`, triggering matching enabled automation rules in the same household without waiting for the 30s scheduler. | **Benefit:** Loose coupling between event producers and subscribers; thread-safe listener snapshots.<br>**Trade-off:** Synchronous listeners execute inline and require `ThreadLocal` cycle guards to prevent infinite rule loops. |
| **Strategy** *(Behavioral)* | Dynamically switch between interchangeable energy-saving algorithms (`COMFORT`, `ECO`, `AWAY`) per household without conditional branching in persistence code. | `EnergyContext` (context), `EnergyPolicy` (strategy), `ComfortPolicy`, `EcoPolicy`, `AwayPolicy` (concrete strategies), `EnergyOperations` (operations contract), `EnergyPolicies` (selector). | Applying `COMFORT` (100% power), `ECO` (75% power: 80 W AC → 60 W), or `AWAY` (turns off lights & plugs, keeps remaining devices at 100%) on `/energy`. | **Benefit:** Encapsulates each energy algorithm cleanly; idempotent recalculation from rated power avoids compounding discounts.<br>**Trade-off:** Adding a brand-new policy still requires registering it in `EnergyPolicies` and the UI; estimates are 24h projections rather than metered usage. |
| **Chain of Responsibility** *(Behavioral)* | Route alerts by severity (`CRITICAL`, `WARNING`, `INFO`) to different audiences and escalation paths without a monolithic `if/else` dispatcher. | `Alert` (request), `Handler` (abstract handler), `CriticalHandler`, `WarningHandler`, `InfoHandler` (concrete handlers), `HomeService` (chain builder). | Submitting a temperature reading above a member's `WARNING` vs. `CRITICAL` subscription threshold on `/monitoring`: `WARNING` notifies only the subscriber; `CRITICAL` notifies both subscriber and household owners; `INFO` is household-wide. | **Benefit:** Independent, composable severity handlers that also reuse `CriticalHandler` for 5-minute alert escalation.<br>**Trade-off:** Handler ordering matters (`Critical` → `Warning` → `Info`), and delivery depends on valid household links. |
| **Singleton** *(Creational — **Bonus**)* | Guarantee a single, thread-safe central hub instance across the JVM to hold rated device power specs, execute commands through one shared invoker, and track live hub telemetry. | `SmartHomeHub` (double-checked locking singleton), `HomeService` & `HomeController` (clients). | Every device creation reads rated wattage from `SmartHomeHub.getInstance()`, every power command executes via the hub's invoker, and the Overview Dashboard (`/`) displays the persistent Hub Instance ID and live command/event/policy counters. | **Benefit:** Single source of truth for hub specs and runtime telemetry with thread-safe lazy initialization.<br>**Trade-off:** Global state requires atomic counters (`AtomicLong`/`AtomicReference`) and careful isolation in automated tests. |

---

### 1.5 Runnable Demonstration Scenarios (Covering All 8 Patterns)

#### Prerequisites & Initial Setup
1. Start Docker PostgreSQL (`smart-home-postgres`) and the Spring Boot app (`http://localhost:8081`).
2. Open `http://localhost:8081/login` and register the first account (becomes `OWNER`), then sign in.
3. On **Households & Users (`/households`)**:
   - Create household **`Elm Street Smart Home`** (`42 Elm Street`).
   - Create an `OWNER` or `MEMBER` account (`member@home.local`) assigned to **`Elm Street Smart Home`**. *(Note: Ensure an `OWNER` account is explicitly associated with the household so critical alert owner-routing can be observed.)*
4. On **Rooms & Devices (`/devices`)**:
   - Create two rooms in `Elm Street Smart Home`: **`Living Room`** (`Ground Floor`) and **`Bedroom`** (`First Floor`).

#### Pattern-by-Pattern Runnable Walkthrough

| # | Pattern | Exact UI Steps | Expected Observable Result & Evidence | Automated Test Proof |
|---|---|---|---|---|
| 1 | **Singleton *(Bonus)*** | 1. Open **Overview (`/`)** and scroll to the **Smart Home Hub (`Singleton`)** card.<br>2. Note the **Hub Instance ID** (e.g., `HUB-...`), **Commands Executed**, and **Events Processed**.<br>3. Toggle any device on `/devices` and apply `ECO` on `/energy`, then return to `/`. | The exact same **Hub Instance ID** and **Running Since** timestamp persist across requests, while **Commands Executed**, **Events Processed**, and **Last Energy Policy** (`ECO`) increment live inside the single shared `SmartHomeHub.getInstance()`. | `DesignPatternsTest.singletonReturnsSameInstanceAndCentralizesHubOperations` & `singletonIsThreadSafeAcrossConcurrentCallers` |
| 2 | **Abstract Factory** | 1. Open **Rooms & Devices (`/devices`)**.<br>2. Add `Living Light` (`LIGHT`, **Vendor A**, `Living Room`), `Living Plug` (`PLUG`, **Vendor A**, `Living Room`), `Bedroom AC` (`THERMOSTAT`, **Vendor B**, `Bedroom`), and `Kitchen Sensor` (`SENSOR`, **Vendor A**, `Living Room`). | Devices appear with their respective vendor labels and rated power (`10 W`, `50 W`, `80 W`, `0 W`). `HomeService.addDevice` delegates to `VendorFactories.forVendor(vendor).create(name, type)` without ever calling concrete adapter constructors directly. | `DesignPatternsTest.abstractFactoryCreatesRelatedDevicesForEachVendor` |
| 3 | **Adapter** | 1. On `/devices`, click **Toggle** on `Living Light` (Vendor A) and `Bedroom AC` (Vendor B).<br>2. Set `Living Light` brightness to **`65`** and click **Save**.<br>3. Set `Bedroom AC` target temperature to **`23.5`** °C and click **Save**. | Both Vendor A and Vendor B expose the exact same controls and persist settings. Under the hood, `VendorBAdapter` converts `23.5 °C` → `74.3 °F` for `VendorBDevice` and converts back to `23.5 °C`. | `DesignPatternsTest.adapterMakesDifferentVendorControlsWorkThroughOneInterface` |
| 4 | **Command** | 1. On `/devices`, click **Toggle** on `Living Light` to switch it OFF, then click **Toggle** again to switch it ON. | Each toggle creates a dedicated `DevicePowerOffCommand` or `DevicePowerOnCommand` and runs it through `SmartHomeHub.executeCommand` → `Invoker.setCommand` / `Invoker.executeCommand()`, updating DB state and incrementing the hub's **Commands Executed** counter. | `DesignPatternsTest.commandUsesSeparateClassesForOnAndOff` |
| 5 | **Composite** | 1. On `/devices`, ensure `Living Light` and `Living Plug` are OFF in `Living Room`, then click **Turn Room ON**.<br>2. On **Groups & Scenes (`/groups`)**, create `All Ground Devices` and `Living Lights`, add `Living Light` to `Living Lights`, **Nest Child Group** (`All Ground Devices` → `Living Lights`), and click **Turn OFF** then **Turn ON** on `All Ground Devices`. | All online devices in `Living Room` switch ON together via `RoomGroup` → `DeviceLeaf`. Running `All Ground Devices` recursively traverses the nested child group tree and toggles `Living Light` in one call. | `DesignPatternsTest.compositeRunsNestedGroupsAndAllDevices` & `HomeServiceCompositeTest` |
| 6 | **Observer** | 1. On **Automation (`/automation`)**, create rule `Sensor Offline Backup` in `Elm Street Smart Home`: Trigger = **`Device event`** → `Kitchen Sensor` → **`Device went offline`**, Action = **`Turn group ON: All Ground Devices`**.<br>2. Go to `/devices` and click **Set Offline** on `Kitchen Sensor`.<br>3. Return to `/automation` and check **Execution History**. | `deviceEvents.publish("DEVICE_OFFLINE=<id>", householdId)` notifies `HomeService.evaluateDeviceEvent` **immediately** (no 30s wait): `All Ground Devices` turns ON, `Execution History` records `SUCCESS · Device event: DEVICE_OFFLINE=<id>`, and a `WARNING` alert appears. Setting it offline again does not re-trigger. | `DesignPatternsTest.observerNotifiesAndUnsubscribesListeners` & `HomeServiceDeviceEventTest` |
| 7 | **Strategy** | 1. Ensure `Living Light`, `Living Plug`, and `Bedroom AC` are **ON**.<br>2. Open **Energy (`/energy`)**, select `Elm Street Smart Home`, and observe **Live Device Power Breakdown** (`80.0 W`, `50.0 W`, `10.0 W`).<br>3. Click **Apply COMFORT**, then **Apply ECO** twice, then **Apply AWAY**. | `COMFORT` sets `80.0 W` (`0.00 kWh/day` saved). First and second `ECO` keep `Bedroom AC` at **`60.0 W`** (75%, non-compounding) and immediately increase **Estimated Daily Savings**. `AWAY` switches `Living Light` and `Living Plug` **OFF** while restoring `Bedroom AC` to `80.0 W` and updating today's report row. | `DesignPatternsTest.strategyContextCanSwitchBetweenEnergyPolicies` & `HomeServiceEnergyPolicyTest` |
| 8 | **Chain of Responsibility** | 1. Sign in as `member@home.local` and open **Monitoring & Alerts (`/monitoring`)**.<br>2. Create subscription `Heat Warning` (`TEMPERATURE > 30`, `WARNING`) and `Fire Risk` (`TEMPERATURE > 40`, `CRITICAL`) for `Elm Street Smart Home`.<br>3. Submit reading `Kitchen Sensor`, `TEMPERATURE = 35`, then `TEMPERATURE = 45`.<br>4. Acknowledge the `WARNING` alert, then sign in as the household `OWNER` and open `/monitoring`. | `35` produces a private `WARNING` visible only to `member@home.local` (`WarningHandler`). `45` produces a `CRITICAL` alert delivered to **both** `member@home.local` and household owners (`CriticalHandler`). `INFO` activity alerts are visible household-wide (`InfoHandler`). Unacknowledged warnings older than 5 minutes are automatically escalated to `CRITICAL`. | `DesignPatternsTest.chainRoutesAlertsToTheMatchingSeverityHandler` & `HomeServiceSubscriptionTest` |

#### Bonus Security & Role-Access Walkthrough
- **Guest Least Privilege:** As `OWNER` on `/households`, create a `GUEST` (`guest@home.local`) assigned to `Elm Street Smart Home` with access checked **only** for `Living Room` (or `Living Light`). Sign in as `guest@home.local`: only granted rooms/devices appear on `/devices`, management tabs (`Groups & Scenes`, `Automation`, `Energy`) are hidden and blocked server-side, and direct POST requests to ungranted devices are rejected.
- **CSRF & Login Protection:** Every POST form automatically embeds a per-session `_csrf` token validated by `CsrfProtectionFilter`; forged POST requests without a matching token receive `403 Forbidden`. Five consecutive wrong logins lock the IP+email pair for 5 minutes.

---

## 2. Bonus Opportunities: Additional GoF Pattern Justification

### Bonus Pattern #8 — Singleton (`SmartHomeHub`)

- **Category:** Creational (beyond the 7 required GoF patterns).
- **Design Problem Addressed:**
  In a Smart Home server handling concurrent HTTP requests and background scheduled tasks (`@Scheduled` every 30 seconds), device power rating constants, command invocation, and runtime operational telemetry (total commands executed, total events processed, last applied energy policy) should not be duplicated across ad-hoc local objects or scattered magic numbers inside `HomeService`. A physical smart-home controller has **exactly one central hub** coordinating commands and reporting live hub diagnostics.
- **Implementation & Justification:**
  - Implemented in [`SmartHomeHub.java`](../src/main/java/edu/smarthome/patterns/singleton/SmartHomeHub.java) using **thread-safe double-checked locking** (`private static volatile SmartHomeHub instance`, `private SmartHomeHub()`, `public static SmartHomeHub getInstance()`).
  - **Genuine Integration (Not Unused):**
    1. `HomeService.addDevice(...)` queries `hub.ratedPowerWatts(type)` as the single source of truth for device wattage.
    2. `HomeService.changePower(...)` routes every `DevicePowerOnCommand` and `DevicePowerOffCommand` through `hub.executeCommand(...)` (synchronized around the hub's shared `Invoker`), atomically incrementing `commandsExecuted`.
    3. `HomeService`'s Observer listener calls `hub.recordEvent(...)`, and `HomeService.applyPolicy(...)` calls `hub.recordPolicyChange(...)`.
    4. `HomeController.home(...)` passes `SmartHomeHub.getInstance().snapshot()` to the Overview Dashboard (`/`), rendering the live **Smart Home Hub (Singleton)** panel with its JVM identity hash (`HUB-...`), startup time, and live counters.
- **Participating Classes in UML:** `SmartHomeHub` (Singleton), `Invoker` (owned command invoker), `HomeService` (service client), `HomeController` (UI client) — all explicitly modeled in Section 1.3.
- **Verification:**
  - **Automated:** `DesignPatternsTest` verifies strict instance identity (`assertSame`), private constructor enforcement via Java reflection, command/telemetry updates shared across references, and **8-thread concurrent access** via `CyclicBarrier` returning a single identity hash (`assertEquals(1, identities.size())`).
  - **Live UI:** See Scenario #1 in Section 1.5.

---

## 3. Automated Verification Summary

All **50 automated tests** pass (`mvn package` with PostgreSQL Docker container):

| Test Suite | Tests | Coverage |
|---|---|---|
| `DesignPatternsTest` | 9 | All 8 GoF patterns (including Singleton identity & 8-thread concurrency test) |
| `HomeControllerTest` | 19 | Auth redirects, role enforcement, household isolation, login lockout, all 7 multi-page routes, open-redirect guard |
| `HomeServiceDeviceEventTest` | 6 | Immediate Observer device-event automation, household-scoped temperature rules, cycle/repeat guards |
| `HomeServiceSubscriptionTest` | 5 | Household-scoped threshold subscriptions, Chain of Responsibility severity routing & owner notification |
| `HomeServiceEnergyPolicyTest` | 3 | Strategy switching (`COMFORT`/`ECO`/`AWAY`), idempotent power scaling, daily reporting |
| `HomeServiceRegistrationTest` | 2 | Public self-registration role assignment and existing-guest household onboarding |
| `HomeServiceCompositeTest` | 1 | Recursive Composite tree execution for nested persisted device groups |
| `CsrfProtectionFilterTest` | 2 | Rejects missing/invalid `_csrf` tokens with `403`; allows valid session token |
| `PostgresIntegrationTest` | 3 | Full end-to-end PostgreSQL schema, persistence, household isolation, and workflow verification |
| **Total** | **50** | **0 failures, 0 errors, 0 skipped** |
