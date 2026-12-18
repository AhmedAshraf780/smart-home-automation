package edu.smarthome.patterns.command;

import edu.smarthome.patterns.common.SimulatedDevice;

public class DevicePowerOffCommand implements Action {

  private final SimulatedDevice device;

  public DevicePowerOffCommand(SimulatedDevice device) {
    this.device = device;
  }

  @Override
  public void execute() {
    device.turnOff();
  }
}
