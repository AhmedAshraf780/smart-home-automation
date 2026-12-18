package edu.smarthome.patterns.strategy;

public final class AwayPolicy implements EnergyPolicy {
  @Override
  public String name() {
    return "AWAY";
  }

  @Override
  public void apply(EnergyOperations context) {
    context.setPowerFactor(1.0);
    context.turnOffTypes("LIGHT", "PLUG");
  }
}