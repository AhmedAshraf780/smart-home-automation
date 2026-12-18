package edu.smarthome.patterns.strategy;

public interface EnergyPolicy {
  String name();
  void apply(EnergyOperations operations);
}
