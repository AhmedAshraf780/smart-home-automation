package edu.smarthome.patterns.abstractfactory;

import edu.smarthome.patterns.common.SimulatedDevice;

/** Abstract factory for a compatible family of smart-home devices. */
public interface DeviceFactory {
  SimulatedDevice createLight(String name);
  SimulatedDevice createThermostat(String name);
  SimulatedDevice createPlug(String name);
  SimulatedDevice createSensor(String name);
  String vendorName();
  default SimulatedDevice create(String name, String type) {
    return switch (type) {
      case "LIGHT" -> createLight(name);
      case "THERMOSTAT" -> createThermostat(name);
      case "PLUG" -> createPlug(name);
      case "SENSOR" -> createSensor(name);
      default -> throw new IllegalArgumentException("Unsupported device type");
    };
  }
}
