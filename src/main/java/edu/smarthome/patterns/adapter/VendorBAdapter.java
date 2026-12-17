package edu.smarthome.patterns.adapter;

import edu.smarthome.patterns.common.SimulatedDevice;

/** Adapts Vendor B's API and converts Celsius to Fahrenheit. */
public final class VendorBAdapter implements SimulatedDevice {

  private final String name;
  private final String type;
  private final VendorBDevice device = new VendorBDevice();

  public VendorBAdapter(String name, String type) {
    this.name = name;
    this.type = type;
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
    return "Vendor B";
  }

  @Override
  public void turnOn() {
    device.switchOn();
  }

  @Override
  public void turnOff() {
    device.switchOff();
  }

  @Override
  public boolean isOn() {
    return device.active();
  }

  @Override
  public void setBrightness(int value) {
    device.adjustLevel(value);
  }

  @Override
  public int brightness() {
    return device.level();
  }

  @Override
  public void setTemperature(double value) {
    device.configureTemperature(value * 9.0 / 5 + 32);
  }

  @Override
  public double temperature() {
    return (device.fahrenheit() - 32) * 5.0 / 9;
  }
}
