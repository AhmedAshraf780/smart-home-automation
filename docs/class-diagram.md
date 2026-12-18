# UML class diagram and design pattern matrix

The application uses Java classes in `edu.smarthome.patterns` from `HomeService`. PostgreSQL stores the persistent simulation state. The following UML describes the active pattern participants, not every field or database table.

```mermaid
classDiagram
    HomeController --> HomeService
    HomeController ..> SmartHomeHub : snapshot()
    CsrfProtectionFilter ..> HomeController : CSRF guard
    HomeService --> JdbcTemplate
    HomeService --> SmartHomeHub : getInstance()
    SmartHomeHub --> Invoker : executes commands
    class SmartHomeHub {
      -instance : SmartHomeHub$
      -SmartHomeHub()
      +getInstance() SmartHomeHub$
      +ratedPowerWatts(type)
      +executeCommand(action)
      +recordEvent(event)
      +recordPolicyChange(policy)
      +snapshot()
    }
    HomeService ..> VendorFactories
    VendorFactories ..> DeviceFactory : selects
    DeviceFactory <|.. VendorAFactory
    DeviceFactory <|.. VendorBFactory
    VendorAFactory ..> DeviceAdapter : creates
    VendorBFactory ..> VendorBAdapter : creates
    SimulatedDevice <|.. DeviceAdapter
    SimulatedDevice <|.. VendorBAdapter
    DeviceAdapter --> VendorPowerDevice : adapts
    VendorBAdapter --> VendorBDevice : adapts
    class SimulatedDevice {
      <<interface>>
      +turnOn()
      +turnOff()
      +isOn()
      +setBrightness(int)
      +brightness()
      +setTemperature(double)
      +temperature()
    }
    class DeviceFactory {
      <<interface>>
      +createLight(name)
      +createThermostat(name)
      +createPlug(name)
      +createSensor(name)
      +create(name, type)
    }
    HomeComponent <|.. DeviceLeaf
    HomeComponent <|.. RoomGroup
    RoomGroup o-- HomeComponent : children
    DeviceLeaf --> SimulatedDevice
    HomeService ..> RoomGroup : room action
    Action <|.. DevicePowerOnCommand
    Action <|.. DevicePowerOffCommand
    DevicePowerOnCommand --> SimulatedDevice : receiver
    DevicePowerOffCommand --> SimulatedDevice : receiver
    Invoker --> Action : executes
    HomeService --> EventSource : activity and device events
    EventSource o-- Listener
    EventSource ..> Listener : notifies
    class Listener {
      <<interface>>
      +onEvent(event, householdId)
    }
    EnergyPolicy <|.. ComfortPolicy
    EnergyPolicy <|.. EcoPolicy
    EnergyPolicy <|.. AwayPolicy
    EnergyPolicies ..> EnergyPolicy : selects
    HomeService ..> EnergyPolicies
    HomeService ..> EnergyContext : creates context
    EnergyContext o-- EnergyPolicy
    EnergyContext --> EnergyOperations
    HomeService ..> EnergyOperations : creates database-backed implementation
    class EnergyOperations {
      <<interface>>
      +setPowerFactor(factor)
      +turnOffTypes(types)
    }
    class EnergyPolicy {
      <<interface>>
      +name()
      +apply(operations)
    }
    class EnergyContext {
      +setPolicy(policy)
      +applyPolicy()
    }
    Handler <|-- CriticalHandler
    Handler <|-- WarningHandler
    Handler <|-- InfoHandler
    Handler --> Handler : next
    Handler ..> Alert : processes
    HomeService ..> Handler : builds chain
```

## Pattern matrix

| Pattern / category | Design problem | Participants | Actual scenario | Benefit | Trade-off |
|---|---|---|---|---|---|
| Singleton / Creational (Bonus) | Guarantee a single central hub for rated device power specs, command execution, and live runtime telemetry | SmartHomeHub (thread-safe double-checked locking singleton); HomeService and HomeController (clients) | Toggle devices or apply energy policies; the Overview Dashboard shows the same Hub Instance ID and live incrementing command/event counters | Single source of truth for hub config and telemetry; thread-safe lazy initialization | Global runtime state requires atomic counters and careful isolation in unit tests |
| Abstract Factory / Creational | Create devices without coupling the service to vendor constructors | DeviceFactory (abstract factory); VendorAFactory and VendorBFactory (concrete factories); SimulatedDevice (product contract); VendorFactories (selector) | Add a light or thermostat from either vendor; later reconstruct its vendor adapter from the stored row | Vendor creation is centralized; clients use a common contract | Adding a new device type requires extending the factory contract and both families |
| Adapter / Structural | Vendor APIs have incompatible commands and temperature units | SimulatedDevice (target); DeviceAdapter and VendorBAdapter (adapters); VendorPowerDevice and VendorBDevice (adaptees) | Toggle devices; set Vendor B thermostat in Celsius while its SDK uses Fahrenheit | Uniform device operations and isolated conversions | Additional adapter classes and mapping logic per vendor |
| Composite / Structural | Treat room-wide actions and individual devices uniformly | HomeComponent (component); DeviceLeaf (leaf); RoomGroup (composite) | Turn a room ON using a RoomGroup containing device leaves | One operation traverses the components | Common interface is limited to shared behavior; nested persisted groups still use SQL traversal |
| Command / Behavioral | Decouple the caller from the device power operation | Action (command interface); DevicePowerOnCommand and DevicePowerOffCommand (concrete commands); Invoker; SimulatedDevice (receiver); HomeService (client) | Toggle a device or change its power during group/scene execution | Encapsulates operation and receiver | Extra objects; no undo stack implemented |
| Observer / Behavioral | React to device changes without embedding every reaction in the operation | EventSource (subject); Listener (observer); HomeService registers activity and automation listeners | Toggle a device or set it offline; listeners record activity or execute matching event rules | Separates event publication from reactions | Synchronous listeners add latency; nested rule chains require cycle protection |
| Strategy / Behavioral | Select interchangeable energy policy behaviors | EnergyPolicy (strategy); ComfortPolicy, EcoPolicy, AwayPolicy (concrete strategies); EnergyContext (context); EnergyOperations (operations interface); EnergyPolicies (selector); HomeService (client) | Apply ECO twice; power remains 75% of the original type power; COMFORT restores it; AWAY switches off lights/plugs | Policy logic is delegated, and new strategies can reuse context operations | New policy registration or context operations may still require changes; estimates are not metered |
| Chain of Responsibility / Behavioral | Route alerts according to severity without one monolithic dispatcher | Alert (request); Handler (base); CriticalHandler, WarningHandler, InfoHandler; HomeService supplies delivery callbacks | Critical private alert reaches subscriber and same-household owners; warnings reach subscriber; INFO is public | Independent severity handlers and extensible routing | Order matters; routing depends on household associations and synchronous persistence |

## Implementation notes

- `VendorFactories` selects a factory; it is not counted as a separate GoF pattern.
- `DeviceAdapter` is the Vendor A adapter. Vendor B converts Celsius to Fahrenheit internally and returns Celsius to the application.
- `RoomGroup` supports child components. Room-wide actions and nested database groups build and execute a recursive component tree.
- The activity and automation event sources use the same Observer implementation; event rules are enabled-only and avoid repeating a rule within a nested event chain.
- `EnergyPolicy.apply(EnergyOperations)` is the Strategy operation. `EnergyContext` holds the selected policy and delegates to it; `HomeService` supplies the database-backed operations. Savings are calculated from device power.
- Active alert chain: CriticalHandler -> WarningHandler -> InfoHandler.
- Household access is enforced separately from the seven GoF patterns: household ownership/membership scopes dashboard queries and resource-changing endpoints. Guest room grants expand to the devices in that room; individual-device grants remain supported.
- See [demo scenarios](demo-scenarios.md) for manual execution steps and expected results. See [README](../README.md) for limitations and test command.