package edu.smarthome.patterns.chain;

import java.util.function.Consumer;

public class WarningHandler extends Handler {
    private final Consumer<Alert> delivery;
    public WarningHandler(Consumer<Alert> delivery) { this.delivery = delivery; }
    @Override
    protected boolean process(Alert alert) {
        if (!"WARNING".equalsIgnoreCase(alert.getSeverity())) return false;
        delivery.accept(alert);
        return true;
    }
}