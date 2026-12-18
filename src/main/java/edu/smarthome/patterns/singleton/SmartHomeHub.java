package edu.smarthome.patterns.singleton;

import edu.smarthome.patterns.command.Action;
import edu.smarthome.patterns.command.Invoker;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Thread-safe Singleton representing the single central Smart Home Hub.
 * Centralizes rated device power specs, command execution, and live runtime telemetry.
 */
public final class SmartHomeHub {

  private static volatile SmartHomeHub instance;

  private final String instanceId;
  private final String startedAt;
  private final Invoker invoker = new Invoker();
  private final AtomicLong commandsExecuted = new AtomicLong(0);
  private final AtomicLong eventsProcessed = new AtomicLong(0);
  private final AtomicReference<String> lastAppliedPolicy = new AtomicReference<>("NONE");
  private final AtomicReference<String> lastEvent = new AtomicReference<>("Hub initialized");

  private SmartHomeHub() {
    this.instanceId = "HUB-" + Integer.toHexString(System.identityHashCode(this)).toUpperCase(Locale.ROOT);
    this.startedAt = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));
  }

  public static SmartHomeHub getInstance() {
    SmartHomeHub current = instance;
    if (current == null) {
      synchronized (SmartHomeHub.class) {
        current = instance;
        if (current == null) {
          current = new SmartHomeHub();
          instance = current;
        }
      }
    }
    return current;
  }

  public double ratedPowerWatts(String deviceType) {
    if (deviceType == null) return 0;
    return switch (deviceType.trim().toUpperCase(Locale.ROOT)) {
      case "LIGHT" -> 10;
      case "THERMOSTAT" -> 80;
      case "PLUG" -> 50;
      default -> 0;
    };
  }

  public void executeCommand(Action action) {
    synchronized (invoker) {
      invoker.setCommand(action);
      invoker.executeCommand();
    }
    commandsExecuted.incrementAndGet();
  }

  public void recordEvent(String event) {
    eventsProcessed.incrementAndGet();
    if (event != null && !event.isBlank()) {
      lastEvent.set(event);
    }
  }

  public void recordPolicyChange(String policy) {
    if (policy != null && !policy.isBlank()) {
      lastAppliedPolicy.set(policy);
    }
  }

  public String getInstanceId() {
    return instanceId;
  }

  public String getStartedAt() {
    return startedAt;
  }

  public long getCommandsExecuted() {
    return commandsExecuted.get();
  }

  public long getEventsProcessed() {
    return eventsProcessed.get();
  }

  public String getLastAppliedPolicy() {
    return lastAppliedPolicy.get();
  }

  public String getLastEvent() {
    return lastEvent.get();
  }

  public Map<String, Object> snapshot() {
    Map<String, Object> data = new LinkedHashMap<>();
    data.put("instanceId", instanceId);
    data.put("startedAt", startedAt);
    data.put("commandsExecuted", commandsExecuted.get());
    data.put("eventsProcessed", eventsProcessed.get());
    data.put("lastAppliedPolicy", lastAppliedPolicy.get());
    data.put("lastEvent", lastEvent.get());
    return data;
  }
}
