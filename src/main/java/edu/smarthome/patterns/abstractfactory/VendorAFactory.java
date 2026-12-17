package edu.smarthome.patterns.abstractfactory;

import edu.smarthome.patterns.adapter.DeviceAdapter;
import edu.smarthome.patterns.common.SimulatedDevice;

/** Concrete factory for Vendor A devices. */
public final class VendorAFactory implements DeviceFactory {

  @Override
  public String vendorName() {
    return "Vendor A";
  }

  @Override
  public SimulatedDevice createLight(String n) {
    return createVendorDevice(n, "LIGHT");
  }

  @Override
  public SimulatedDevice createThermostat(String n) {
    return createVendorDevice(n, "THERMOSTAT");
  }

  @Override
  public SimulatedDevice createPlug(String n) {
    return createVendorDevice(n, "PLUG");
  }

  @Override
  public SimulatedDevice createSensor(String n) {
    return createVendorDevice(n, "SENSOR");
  }

  private SimulatedDevice createVendorDevice(String name, String type) {
    return new DeviceAdapter(name, type, vendorName());
  }
}
