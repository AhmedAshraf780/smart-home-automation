package edu.smarthome.patterns.strategy;

/** Strategy contract for an energy policy. */
public interface EnergyPolicy {
  String name();
  void apply(EnergyContext context);
}
