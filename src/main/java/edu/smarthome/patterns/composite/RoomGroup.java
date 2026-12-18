package edu.smarthome.patterns.composite;

import java.util.ArrayList;
import java.util.List;

public class RoomGroup implements HomeComponent {

  private final List<HomeComponent> components = new ArrayList<>();

  public void add(HomeComponent component) {
    components.add(component);
  }

  @Override
  public void turnOn() {
    for (HomeComponent component : components) {
      component.turnOn();
    }
  }

  @Override
  public void turnOff() {
    for (HomeComponent component : components) {
      component.turnOff();
    }
  }
}
