package edu.smarthome.patterns.strategy;

public class EnergyContext {

  private EnergyPolicy policy;
  private final EnergyOperations operations;

  public EnergyContext(EnergyPolicy policy, EnergyOperations operations) {
    this.policy = policy;
    this.operations = operations;
  }

  public void setPolicy(EnergyPolicy policy) {
    this.policy = policy;
  }

  public void applyPolicy() {
    if (policy == null) throw new IllegalStateException("Select an energy policy");
    policy.apply(operations);
  }
}
