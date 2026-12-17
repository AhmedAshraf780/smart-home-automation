package edu.smarthome.patterns.command;

/** Receives a command and asks it to execute. */
public class Invoker {

  public void run(Action action) {
    action.execute();
  }
}
