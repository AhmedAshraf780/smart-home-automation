package edu.smarthome.patterns.common;

/** Common application-facing interface for every simulated smart device. */
public interface SimulatedDevice {
  String name();
  String type();
  String vendor();
  void turnOn();
  void turnOff();
  boolean isOn();
  default void setBrightness(int value) { throw new UnsupportedOperationException(); }
  default int brightness() { throw new UnsupportedOperationException(); }
  default void setTemperature(double value) { throw new UnsupportedOperationException(); }
  default double temperature() { throw new UnsupportedOperationException(); }
}
