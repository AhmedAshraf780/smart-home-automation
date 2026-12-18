package edu.smarthome.patterns.observer;

@FunctionalInterface
public interface Listener {
  void onEvent(String event, Long householdId);
}
