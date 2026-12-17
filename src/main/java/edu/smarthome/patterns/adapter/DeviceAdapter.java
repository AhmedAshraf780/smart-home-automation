package edu.smarthome.patterns.adapter;

import edu.smarthome.patterns.common.SimulatedDevice;

/** Adapts the vendor power API to the application's device interface. */
public final class DeviceAdapter implements SimulatedDevice {

  private final String name;
  private final String type;
  private final String vendor;
  private final VendorPowerDevice adaptee = new VendorPowerDevice();

  public DeviceAdapter(String name, String type, String vendor) {
    this.name = name;
    this.type = type;
    this.vendor = vendor;
  }

  @Override
  public String name() {
    return name;
  }

  @Override
  public String type() {
    return type;
  }

  @Override
  public String vendor() {
    return vendor;
  }

  @Override
  public void turnOn() {
    adaptee.setPower(true);
  }

  @Override
  public void turnOff() {
    adaptee.setPower(false);
  }

  @Override
  public boolean isOn() {
    return adaptee.isPowerOn();
  }

  @Override
  public void setBrightness(int value) {
    adaptee.setBrightness(value);
  }

  @Override
  public int brightness() {
    return adaptee.brightness();
  }

  @Override
  public void setTemperature(double value) {
    adaptee.setTemperature(value);
  }

  @Override
  public double temperature() {
    return adaptee.temperature();
  }
}
