package edu.smarthome.patterns.chain;

import java.util.function.Consumer;

public class InfoHandler extends Handler {
    private final Consumer<Alert> delivery;
    public InfoHandler(Consumer<Alert> delivery) { this.delivery = delivery; }
    @Override
    protected boolean process(Alert alert) {
        if (!"INFO".equalsIgnoreCase(alert.getSeverity())) return false;
        delivery.accept(alert);
        return true;
    }
}