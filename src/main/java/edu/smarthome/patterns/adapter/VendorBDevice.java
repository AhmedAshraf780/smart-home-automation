package edu.smarthome.patterns.adapter;

/** Simulated Vendor B API, which uses Fahrenheit for temperature. */
public final class VendorBDevice {

  private boolean active;
  private int level = 100;
  private double fahrenheit = 71.6;

  public void switchOn() {
    active = true;
  }

  public void switchOff() {
    active = false;
  }

  public boolean active() {
    return active;
  }

  public void adjustLevel(int level) {
    this.level = level;
  }

  public int level() {
    return level;
  }

  public void configureTemperature(double fahrenheit) {
    this.fahrenheit = fahrenheit;
  }

  public double fahrenheit() {
    return fahrenheit;
  }
}
