# Runnable design-pattern scenarios

These are manual demonstration instructions for the running application, with expected outcomes. They are not a claim that the browser walkthrough has already been executed.

## Setup

1. Start the application and sign in as OWNER.
2. Create a household, a Living Room and a Bedroom.
3. Add Vendor A Living Light (LIGHT), Vendor B Bedroom AC (THERMOSTAT), Vendor B Bedroom Light (LIGHT) and Vendor A Kitchen Sensor (SENSOR). Assign them to rooms in the same household.
4. Create a MEMBER assigned to that household. For critical-alert routing, use an OWNER account explicitly assigned to the same household; the first self-registered owner may have no household association. Create monitoring subscriptions with an explicit household selection; only SENSOR readings in that household should match them.
5. Keep unrelated rules disabled during each demonstration to avoid unexpected automatic state changes.

| Pattern | Steps in the UI | Expected result / evidence |
|---|---|---|
| Singleton (Bonus) | Open Overview (`/`), note the **Hub Instance ID** and counters; toggle a device on `/devices` and apply `ECO` on `/energy`, then return to `/` | The exact same `SmartHomeHub.getInstance()` ID persists across requests while `Commands Executed`, `Events Processed`, and `Last Energy Policy` update in the shared hub instance. |
| Abstract Factory | Add a Vendor A light and a Vendor B light | Devices appear with respective vendor labels. Show factory methods in code and the distinct adapters created. |
| Adapter | Toggle each vendor's light; save brightness 65%; set Vendor B AC target to 23.5°C | Both vendors expose the same UI; settings persist. Show Vendor B Celsius/Fahrenheit conversion and adapter test. |
| Composite | Place two devices in one room and click its room ON action | Online devices turn ON together. Show RoomGroup children and DeviceLeaf delegation. |
| Command | Toggle an online light | State changes via DevicePowerOnCommand or DevicePowerOffCommand, selected by HomeService, and Invoker; show the call in changePower. |
| Observer | Create a Device went offline rule for Kitchen Sensor with a group ON action; set the sensor offline | Matching enabled rule executes immediately, history records the device event, and an alert appears. Repeating the same state should not trigger another event. |
| Strategy | Turn on an online AC; apply COMFORT, ECO, ECO again, then COMFORT | For the 80 W AC, modeled power changes 80 -> 60 -> 60 -> 80 W. Energy estimates reflect active devices. Apply AWAY and check lights/plugs turn off. |
| Chain of Responsibility | As MEMBER create a WARNING subscription for temperature > 30; enter 32. Then create a CRITICAL subscription and enter 32 | Warning is visible to subscriber; critical is visible to subscriber and owners linked to the same household. INFO activity is public. An unacknowledged warning older than five minutes is escalated during scheduler checks. |

## Additional feature checks

- Public registration: the first self-registered account becomes OWNER; later self-registrations become unassigned GUEST accounts. Submit an extra `householdId` parameter and confirm it is ignored. From the OWNER account, add the guest by their existing email in Users without entering a password; the account should be assigned to the selected household without creating a duplicate.
- Guest permissions: create a guest with one room grant and one individual-device grant in another room. Sign in as guest and verify only granted rooms/devices are visible and controllable. Try a direct request for an ungranted device; it must not change the device. Room grants include devices added to that room later. Group/scene controls remain unavailable.
- Automation controls: create a temperature rule, disable it, submit a matching reading, and confirm the rule does not execute; enable it and wait for the scheduled check. Create a TIME rule and verify it repeats at that time each day. Use Run now for manual execution when enabled.
- Groups and scenes: create a group of lights, nest it under another group, execute the parent group; create a scene with different ON/OFF states for individual devices.
- Energy reporting: apply ECO repeatedly on the same day; the daily report shows the latest estimate per household for that day, not the sum of multiple full-day estimates. Verify the policy changes only devices in the signed-in user's household(s).
- Manual readings are intentional in this version. Automatic live monitoring is not implemented.

## Focused automated verification

All 9 test classes (`DesignPatternsTest`, `HomeControllerTest`, `HomeServiceCompositeTest`, `HomeServiceDeviceEventTest`, `HomeServiceSubscriptionTest`, `HomeServiceEnergyPolicyTest`, `HomeServiceRegistrationTest`, `CsrfProtectionFilterTest`, and `PostgresIntegrationTest`) pass together (**50 tests, 0 failures, 0 errors**). See [PROJECT_DOCUMENTATION.md](PROJECT_DOCUMENTATION.md) for the full deliverable matrix, UML diagram, bonus pattern justification, and runnable scenarios.