package edu.smarthome.patterns.command;

public class Invoker {

  private Action command;

  public void setCommand(Action command) {
    this.command = command;
  }

  public void executeCommand() {
    if (command == null) {
      throw new IllegalStateException("No command was set");
    }
    command.execute();
  }
}
