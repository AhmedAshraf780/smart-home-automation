package edu.smarthome.patterns;

import static org.junit.jupiter.api.Assertions.*;

import edu.smarthome.patterns.abstractfactory.*;
import edu.smarthome.patterns.adapter.*;
import edu.smarthome.patterns.chain.*;
import edu.smarthome.patterns.command.*;
import edu.smarthome.patterns.common.SimulatedDevice;
import edu.smarthome.patterns.composite.*;
import edu.smarthome.patterns.observer.*;
import edu.smarthome.patterns.strategy.*;
import org.junit.jupiter.api.Test;

class DesignPatternsTest {

    // A very small helper used by tests to count how many times something happens.
    private static class Counter {
        private int value = 0;

        public void increase() {
            value++;
        }

        public int getValue() {
            return value;
        }
    }

    @Test
    void abstractFactoryCreatesVendorDevices() {
        DeviceFactory factory = VendorFactories.forVendor("Vendor B");

        assertEquals("Vendor B", factory.createLight("Light").vendor());
        assertEquals("THERMOSTAT", factory.createThermostat("Thermostat").type());
        assertEquals("PLUG", factory.createPlug("Plug").type());
        assertEquals("SENSOR", factory.createSensor("Sensor").type());
    }

    @Test
    void adapterChangesPower() {
        DeviceAdapter adapter = new DeviceAdapter("Test Light", "LIGHT", "Vendor A");

        adapter.turnOn();
        assertTrue(adapter.isOn());

        adapter.turnOff();
        assertFalse(adapter.isOn());
    }

    @Test
    void compositeRunsEveryChild() {
        Counter counter = new Counter();

        SimulatedDevice firstDevice = new SimulatedDevice() {
            public String name() { return "First"; }
            public String type() { return "LIGHT"; }
            public String vendor() { return "Vendor A"; }
            public void turnOn() { counter.increase(); }
            public void turnOff() { }
            public boolean isOn() { return false; }
        };

        SimulatedDevice secondDevice = new SimulatedDevice() {
            public String name() { return "Second"; }
            public String type() { return "LIGHT"; }
            public String vendor() { return "Vendor A"; }
            public void turnOn() { counter.increase(); }
            public void turnOff() { }
            public boolean isOn() { return false; }
        };

        RoomGroup room = new RoomGroup();
        room.add(new DeviceLeaf(firstDevice));
        room.add(new DeviceLeaf(secondDevice));

        room.turnOn();

        assertEquals(2, counter.getValue());
    }

    @Test
    void commandExecutes() {
        DeviceAdapter device = new DeviceAdapter("Test", "LIGHT", "Vendor A");
        Invoker invoker = new Invoker();

        invoker.run(new DevicePowerCommand(device, true));

        assertTrue(device.isOn());
    }

    @Test
    void observerNotifiesListener() {
        final Counter counter = new Counter();
        EventSource events = new EventSource();

        events.subscribe(new Listener() {
            @Override
            public void onEvent(String event) {
                counter.increase();
            }
        });

        events.publish("A device was turned on");

        assertEquals(1, counter.getValue());
    }

    @Test
    void strategiesDiffer() {
        assertInstanceOf(ComfortPolicy.class, EnergyPolicies.choose("COMFORT"));
        assertInstanceOf(EcoPolicy.class, EnergyPolicies.choose("ECO"));
        assertInstanceOf(AwayPolicy.class, EnergyPolicies.choose("AWAY"));
    }

    @Test
    void alertChainRoutesBySeverity() {
        final Counter criticalCounter = new Counter();
        final Counter generalCounter = new Counter();

        Handler criticalHandler = new Handler() {
            @Override
            protected boolean process(Alert alert) {
                if (alert.getSeverity().equals("CRITICAL")) {
                    criticalCounter.increase();
                    return true;
                }
                return false;
            }
        };

        Handler generalHandler = new Handler() {
            @Override
            protected boolean process(Alert alert) {
                generalCounter.increase();
                return true;
            }
        };

        criticalHandler.setNextHandler(generalHandler);

        criticalHandler.handle(new Alert("Danger", "CRITICAL"));
        criticalHandler.handle(new Alert("Information", "INFO"));

        assertEquals(1, criticalCounter.getValue());
        assertEquals(1, generalCounter.getValue());
    }
    @Test
    void vendorsUseDifferentAdaptersWithSameControls() {
        SimulatedDevice a = VendorFactories.forVendor("Vendor A").createLight("A");
        SimulatedDevice b = VendorFactories.forVendor("Vendor B").createLight("B");
        assertInstanceOf(DeviceAdapter.class, a);
        assertInstanceOf(VendorBAdapter.class, b);
        for (SimulatedDevice device : java.util.List.of(a, b)) {
            device.turnOn();
            assertTrue(device.isOn());
            device.setBrightness(65);
            assertEquals(65, device.brightness());
            device.turnOff();
            assertFalse(device.isOn());
        }
        for (String vendor : java.util.List.of("Vendor A", "Vendor B")) {
            SimulatedDevice thermostat = VendorFactories.forVendor(vendor).createThermostat("AC");
            thermostat.setTemperature(23.5);
            assertEquals(23.5, thermostat.temperature(), 0.00001);
        }
    }
    @Test
    void energyStrategiesApplyTheirOwnBehavior() {
        class Context implements EnergyContext {
            double watts = 80;
            java.util.List<String> off = new java.util.ArrayList<>();
            public void setPowerFactor(double factor) { watts = 80 * factor; }
            public void turnOffTypes(String... types) { off.addAll(java.util.List.of(types)); }
        }
        Context context = new Context();
        EnergyPolicies.choose("ECO").apply(context);
        assertEquals(60, context.watts, 0.001);
        EnergyPolicies.choose("ECO").apply(context);
        assertEquals(60, context.watts, 0.001);
        EnergyPolicies.choose("COMFORT").apply(context);
        assertEquals(80, context.watts, 0.001);

        EnergyPolicies.choose("ECO").apply(context);
        assertEquals(60, context.watts, 0.001);

        EnergyPolicies.choose("AWAY").apply(context);
        assertEquals(80, context.watts, 0.001);
        assertEquals(java.util.List.of("LIGHT", "PLUG"), context.off);
    }
}
