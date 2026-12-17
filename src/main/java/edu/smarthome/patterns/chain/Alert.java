package edu.smarthome.patterns.chain;

/** Carries an alert message and its severity. */
public class Alert {

  private final String message;
  private final String severity;

  public Alert(String message, String severity) {
    this.message = message;
    this.severity = severity;
  }

  public String getMessage() {
    return message;
  }

  public String getSeverity() {
    return severity;
  }
}
