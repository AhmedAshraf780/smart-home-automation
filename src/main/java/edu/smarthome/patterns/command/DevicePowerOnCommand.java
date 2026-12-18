package edu.smarthome.patterns.command;

import edu.smarthome.patterns.common.SimulatedDevice;

public class DevicePowerOnCommand implements Action {

  private final SimulatedDevice device;

  public DevicePowerOnCommand(SimulatedDevice device) {
    this.device = device;
  }

  @Override
  public void execute() {
    device.turnOn();
  }
}
