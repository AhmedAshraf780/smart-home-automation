package edu.smarthome.patterns.observer;

/** Observer contract for home events. */
@FunctionalInterface
public interface Listener {
  void onEvent(String event);
}
