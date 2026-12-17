package edu.smarthome.patterns.strategy;

public final class AwayPolicy implements EnergyPolicy {
  @Override
  public String name() {
    return "AWAY";
  }

  @Override
  public void apply(EnergyContext context) {
    // Away mode keeps the remaining devices at their normal power level.
    // This also prevents an earlier Eco policy from affecting Away mode.
    context.setPowerFactor(1.0);
    context.turnOffTypes("LIGHT", "PLUG");
  }
}