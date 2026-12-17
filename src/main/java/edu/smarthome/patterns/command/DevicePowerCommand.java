package edu.smarthome.patterns.command;

import edu.smarthome.patterns.common.SimulatedDevice;

/** A command that turns one device ON or OFF. */
public class DevicePowerCommand implements Action {

  private final SimulatedDevice device;
  private final boolean turnOn;

  public DevicePowerCommand(SimulatedDevice device, boolean turnOn) {
    this.device = device;
    this.turnOn = turnOn;
  }

  @Override
  public void execute() {
    if (turnOn) {
      device.turnOn();
    } else {
      device.turnOff();
    }
  }
}
