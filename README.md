# Smart Home Automation & Energy Management System

Course project using Java 21, Spring Boot, Thymeleaf, JDBC and PostgreSQL. All devices and energy readings are simulated; no physical hardware is required.

## Run

1. Install JDK 21 and PostgreSQL, and make Java available through JAVA_HOME or PATH.
2. Start PostgreSQL and create a database named smart_home_final.
3. On Windows, double-click **Run Smart Home.bat** and enter the PostgreSQL password when prompted. Alternatively run the Maven wrapper with DB_URL, DB_USERNAME and DB_PASSWORD set in your terminal.
4. The default database URL is jdbc:postgresql://localhost:5432/smart_home_final, the default username is postgres, and the application runs at http://localhost:8081. Set DB_URL and DB_USERNAME to override the connection settings.
5. Open http://localhost:8081. The first registration becomes OWNER; subsequent self-registrations become GUEST. A guest must be assigned to a household by its owner before household data is visible.

The PostgreSQL server must be started separately. No credentials or machine-specific database files are included in the repository.

The SQL schema uses additive changes and does not delete existing data.

## Features

- Household-scoped users, rooms, devices, groups, scenes, automation rules, history, alerts and energy records. OWNER / MEMBER / GUEST roles use household membership checks. Owners can grant guests access to selected rooms (all devices in those rooms) and/or individual devices.
- Two simulated vendor APIs for lights, thermostats, plugs and sensors. Device power, online/offline status, brightness (0–100%) and target temperature (16–30°C) are supported.
- Rooms, nested device groups and scenes; group and scene actions.
- Rules for time, temperature and device ON/OFF/ONLINE/OFFLINE events; enable/disable controls and execution history. A TIME rule repeats daily; time and temperature checks run approximately every 30 seconds, while device events are handled immediately.
- Manual sensor readings, user-specific threshold subscriptions, private and public alerts, urgency routing and acknowledgement. Unacknowledged warnings older than five minutes are escalated.
- COMFORT, ECO and AWAY energy strategies; household-scoped 24-hour estimates and daily totals/savings. When an owner manages multiple households, the daily report sums each household's latest estimate for that day.

## Eight GoF patterns (7 required + 1 bonus)

| Pattern | Category | Key participants |
|---|---|---|
| Singleton *(Bonus)* | Creational | SmartHomeHub (thread-safe double-checked locking) |
| Abstract Factory | Creational | DeviceFactory, VendorAFactory, VendorBFactory, VendorFactories |
| Adapter | Structural | SimulatedDevice, DeviceAdapter, VendorPowerDevice, VendorBAdapter, VendorBDevice |
| Composite | Structural | HomeComponent, DeviceLeaf, RoomGroup |
| Command | Behavioral | Action, DevicePowerOnCommand, DevicePowerOffCommand, Invoker, SimulatedDevice |
| Observer | Behavioral | EventSource, Listener, HomeService |
| Strategy | Behavioral | EnergyPolicy, EnergyContext, ComfortPolicy, EcoPolicy, AwayPolicy, EnergyPolicies |
| Chain of Responsibility | Behavioral | Handler, Alert, CriticalHandler, WarningHandler, InfoHandler |

See [full project documentation](docs/PROJECT_DOCUMENTATION.md), [UML and pattern matrix](docs/class-diagram.md), [runnable scenarios](docs/demo-scenarios.md), and [Excalidraw pattern diagrams](docs/diagrams/).

## Verification

With Java 21 configured, run the focused tests (no PostgreSQL needed):

```powershell
.\mvnw.cmd '-Dtest=HomeControllerTest,DesignPatternsTest,HomeServiceDeviceEventTest,HomeServiceSubscriptionTest,HomeServiceEnergyPolicyTest,CsrfProtectionFilterTest,HomeServiceRegistrationTest' test
```

Latest verified focused non-PostgreSQL run after pattern alignment: 42 tests, 0 failures, 0 errors (including CSRF and public-registration assignment tests). PostgreSQL integration tests require DB_PASSWORD and must be run against the smart_home_final test database. The browser walkthrough has not yet been rerun after the household-access changes.

## Scope and limitations

- Guests see and control only devices explicitly granted to them or devices in rooms granted by the household owner. Self-registered guests with no household assignment remain unassigned until an owner adds them.
- Monitoring subscriptions are user-specific and household-scoped; readings from SENSOR devices in the selected household can trigger them. Public system alerts are visible only within their household. Critical private alerts additionally reach owner accounts assigned to the subscriber's household.
- Room-wide ON uses Composite; nested database groups are traversed with recursive SQL. Fault details are stored and reported through alerts rather than a dedicated device-table column.
- Sensor readings remain manually entered; automatic live generation and browser polling are not implemented. Daily energy reports are estimates, not measured consumption; they project current power over 24 hours. Existing historical records are not recalculated. Scheduling supports daily recurring time conditions and temperature conditions.