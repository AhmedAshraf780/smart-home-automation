package edu.smarthome.patterns;

import static org.junit.jupiter.api.Assertions.*;

import edu.smarthome.patterns.abstractfactory.*;
import edu.smarthome.patterns.adapter.*;
import edu.smarthome.patterns.chain.*;
import edu.smarthome.patterns.command.*;
import edu.smarthome.patterns.common.SimulatedDevice;
import edu.smarthome.patterns.composite.*;
import edu.smarthome.patterns.observer.*;
import edu.smarthome.patterns.singleton.SmartHomeHub;
import edu.smarthome.patterns.strategy.*;
import java.lang.reflect.Constructor;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.*;
import org.junit.jupiter.api.Test;

class DesignPatternsTest {

    @Test
    void abstractFactoryCreatesRelatedDevicesForEachVendor() {
        DeviceFactory vendorA = VendorFactories.forVendor("Vendor A");
        DeviceFactory vendorB = VendorFactories.forVendor("Vendor B");

        assertEquals("Vendor A", vendorA.createLight("A Light").vendor());
        assertEquals("Vendor A", vendorA.createThermostat("A AC").vendor());
        assertEquals("Vendor B", vendorB.createLight("B Light").vendor());
        assertEquals("Vendor B", vendorB.createThermostat("B AC").vendor());
        assertEquals("PLUG", vendorB.createPlug("B Plug").type());
        assertEquals("SENSOR", vendorB.createSensor("B Sensor").type());
        assertThrows(IllegalArgumentException.class, () -> VendorFactories.forVendor("Unknown"));
    }

    @Test
    void adapterMakesDifferentVendorControlsWorkThroughOneInterface() {
        SimulatedDevice vendorA = new DeviceAdapter("A Light", "LIGHT", "Vendor A");
        SimulatedDevice vendorB = new VendorBAdapter("B Light", "LIGHT");

        for (SimulatedDevice device : List.of(vendorA, vendorB)) {
            device.turnOn();
            assertTrue(device.isOn());
            device.setBrightness(65);
            assertEquals(65, device.brightness());
            device.turnOff();
            assertFalse(device.isOn());
        }

        SimulatedDevice thermostat = new VendorBAdapter("B AC", "THERMOSTAT");
        thermostat.setTemperature(23.5);
        assertEquals(23.5, thermostat.temperature(), 0.00001);
    }

    @Test
    void commandUsesSeparateClassesForOnAndOff() {
        DeviceAdapter device = new DeviceAdapter("Test Light", "LIGHT", "Vendor A");
        Invoker invoker = new Invoker();

        invoker.setCommand(new DevicePowerOnCommand(device));
        invoker.executeCommand();
        assertTrue(device.isOn());

        invoker.setCommand(new DevicePowerOffCommand(device));
        invoker.executeCommand();
        assertFalse(device.isOn());

        assertThrows(IllegalStateException.class, () -> new Invoker().executeCommand());
    }

    @Test
    void compositeRunsNestedGroupsAndAllDevices() {
        DeviceAdapter first = new DeviceAdapter("First", "LIGHT", "Vendor A");
        DeviceAdapter second = new DeviceAdapter("Second", "LIGHT", "Vendor A");

        RoomGroup livingRoom = new RoomGroup();
        livingRoom.add(new DeviceLeaf(first));

        RoomGroup home = new RoomGroup();
        home.add(livingRoom);
        home.add(new DeviceLeaf(second));

        home.turnOn();
        assertTrue(first.isOn());
        assertTrue(second.isOn());

        home.turnOff();
        assertFalse(first.isOn());
        assertFalse(second.isOn());
    }

    @Test
    void observerNotifiesAndUnsubscribesListeners() {
        List<String> received = new ArrayList<>();
        EventSource events = new EventSource();
        Listener listener = (event, householdId) ->
            received.add(event + ":" + householdId);

        events.subscribe(listener);
        events.publish("ON", 17L);
        events.unsubscribe(listener);
        events.publish("OFF", 17L);

        assertEquals(List.of("ON:17"), received);
    }

    @Test
    void chainRoutesAlertsToTheMatchingSeverityHandler() {
        List<String> delivered = new ArrayList<>();

        Handler critical = new CriticalHandler(alert -> delivered.add("CRITICAL"));
        Handler warning = new WarningHandler(alert -> delivered.add("WARNING"));
        Handler info = new InfoHandler(alert -> delivered.add("INFO"));

        critical.setNextHandler(warning);
        warning.setNextHandler(info);

        critical.handle(new Alert("Danger", "CRITICAL"));
        critical.handle(new Alert("Hot", "WARNING"));
        critical.handle(new Alert("Notice", "INFO"));

        assertEquals(List.of("CRITICAL", "WARNING", "INFO"), delivered);
    }

    @Test
    void strategyContextCanSwitchBetweenEnergyPolicies() {
        class Operations implements EnergyOperations {
            double powerFactor;
            List<String> turnedOffTypes = new ArrayList<>();

            @Override
            public void setPowerFactor(double factor) {
                powerFactor = factor;
            }

            @Override
            public void turnOffTypes(String... types) {
                turnedOffTypes.addAll(List.of(types));
            }
        }

        Operations operations = new Operations();
        EnergyContext context = new EnergyContext(EnergyPolicies.choose("ECO"), operations);

        context.applyPolicy();
        assertEquals(0.75, operations.powerFactor);

        context.setPolicy(EnergyPolicies.choose("COMFORT"));
        context.applyPolicy();
        assertEquals(1.0, operations.powerFactor);

        context.setPolicy(EnergyPolicies.choose("AWAY"));
        context.applyPolicy();
        assertEquals(1.0, operations.powerFactor);
        assertEquals(List.of("LIGHT", "PLUG"), operations.turnedOffTypes);

        assertThrows(IllegalArgumentException.class, () -> EnergyPolicies.choose("UNKNOWN"));
    }

    @Test
    void singletonReturnsSameInstanceAndCentralizesHubOperations() throws Exception {
        SmartHomeHub first = SmartHomeHub.getInstance();
        SmartHomeHub second = SmartHomeHub.getInstance();

        assertSame(first, second);
        assertEquals(first.getInstanceId(), second.getInstanceId());

        Constructor<SmartHomeHub> ctor = SmartHomeHub.class.getDeclaredConstructor();
        assertTrue(Modifier.isPrivate(ctor.getModifiers()));

        assertEquals(10.0, first.ratedPowerWatts("LIGHT"));
        assertEquals(80.0, first.ratedPowerWatts("THERMOSTAT"));
        assertEquals(50.0, first.ratedPowerWatts("PLUG"));
        assertEquals(0.0, first.ratedPowerWatts("SENSOR"));

        long before = first.getCommandsExecuted();
        DeviceAdapter device = new DeviceAdapter("Hub Light", "LIGHT", "Vendor A");
        first.executeCommand(new DevicePowerOnCommand(device));
        assertTrue(device.isOn());
        assertEquals(before + 1, second.getCommandsExecuted());

        first.recordPolicyChange("ECO");
        assertEquals("ECO", second.getLastAppliedPolicy());
    }

    @Test
    void singletonIsThreadSafeAcrossConcurrentCallers() throws Exception {
        int threads = 8;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CyclicBarrier startGate = new CyclicBarrier(threads);
        Set<Integer> identities = ConcurrentHashMap.newKeySet();

        try {
            List<Future<?>> futures = new ArrayList<>();
            for (int i = 0; i < threads; i++) {
                futures.add(pool.submit(() -> {
                    startGate.await();
                    identities.add(System.identityHashCode(SmartHomeHub.getInstance()));
                    return null;
                }));
            }
            for (Future<?> f : futures) {
                f.get(5, TimeUnit.SECONDS);
            }
        } finally {
            pool.shutdownNow();
        }

        assertEquals(1, identities.size());
    }
}
