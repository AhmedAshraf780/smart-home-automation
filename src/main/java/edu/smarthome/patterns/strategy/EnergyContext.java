package edu.smarthome.patterns.strategy;

/** Operations available to energy policies, independent of persistence. */
public interface EnergyContext {
  void setPowerFactor(double factor);
  void turnOffTypes(String... types);
}