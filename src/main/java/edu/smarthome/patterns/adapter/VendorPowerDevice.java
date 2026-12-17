package edu.smarthome.patterns.adapter;

/** Simulates a vendor API that controls power with setPower(boolean). */
public final class VendorPowerDevice {

  private boolean powered;
  private int brightness = 100;
  private double temperature = 22;

  public void setPower(boolean powered) {
    this.powered = powered;
  }

  public boolean isPowerOn() {
    return powered;
  }

  public void setBrightness(int value) {
    brightness = value;
  }

  public int brightness() {
    return brightness;
  }

  public void setTemperature(double value) {
    temperature = value;
  }

  public double temperature() {
    return temperature;
  }
}
