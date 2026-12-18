package edu.smarthome.patterns.strategy;

public final class EcoPolicy implements EnergyPolicy {
  @Override
  public String name() {
    return "ECO";
  }

  @Override
  public void apply(EnergyOperations context) {
    context.setPowerFactor(0.75);
  }
}