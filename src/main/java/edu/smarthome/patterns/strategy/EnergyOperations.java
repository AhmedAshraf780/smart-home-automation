package edu.smarthome.patterns.strategy;

public interface EnergyOperations {
  void setPowerFactor(double factor);
  void turnOffTypes(String... types);
}
