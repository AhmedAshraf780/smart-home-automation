package edu.smarthome.patterns.observer;

import java.util.ArrayList;
import java.util.List;

/** Keeps a list of listeners and informs them when an event happens. */
public class EventSource {

  private final List<Listener> listeners = new ArrayList<>();

  public void subscribe(Listener listener) {
    listeners.add(listener);
  }

  public void publish(String event) {
    for (Listener listener : listeners) {
      listener.onEvent(event);
    }
  }
}
