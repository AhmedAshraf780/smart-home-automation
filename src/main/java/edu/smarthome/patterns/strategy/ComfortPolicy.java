package edu.smarthome.patterns.strategy;

public final class ComfortPolicy implements EnergyPolicy {
  @Override
  public String name() {
    return "COMFORT";
  }

  @Override
  public void apply(EnergyOperations context) {
    context.setPowerFactor(1.0);
  }
}