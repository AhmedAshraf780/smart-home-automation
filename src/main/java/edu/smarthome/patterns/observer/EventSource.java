package edu.smarthome.patterns.observer;

import java.util.ArrayList;
import java.util.List;

public class EventSource {

  private final List<Listener> listeners = new ArrayList<>();

  public synchronized void subscribe(Listener listener) {
    listeners.add(listener);
  }

  public synchronized void unsubscribe(Listener listener) {
    listeners.remove(listener);
  }

  public void publish(String event, Long householdId) {
    List<Listener> currentListeners;
    synchronized (this) {
      currentListeners = List.copyOf(listeners);
    }
    for (Listener listener : currentListeners) {
      listener.onEvent(event, householdId);
    }
  }
}
