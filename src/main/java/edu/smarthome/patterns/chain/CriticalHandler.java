package edu.smarthome.patterns.chain;

import java.util.function.Consumer;

public class CriticalHandler extends Handler {
    private final Consumer<Alert> delivery;
    public CriticalHandler(Consumer<Alert> delivery) { this.delivery = delivery; }
    @Override
    protected boolean process(Alert alert) {
        if (!"CRITICAL".equalsIgnoreCase(alert.getSeverity())) return false;
        delivery.accept(alert);
        return true;
    }
}