package edu.smarthome.patterns.composite;

import edu.smarthome.patterns.common.SimulatedDevice;

/** One individual device in the composite. */
public class DeviceLeaf implements HomeComponent {

  private final SimulatedDevice device;

  public DeviceLeaf(SimulatedDevice device) {
    this.device = device;
  }

  @Override
  public void turnOn() {
    device.turnOn();
  }
}
