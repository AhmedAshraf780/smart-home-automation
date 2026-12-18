package edu.smarthome.patterns.chain;

public abstract class Handler {

    private Handler nextHandler;

    public void setNextHandler(Handler nextHandler) {
        this.nextHandler = nextHandler;
    }

    public void handle(Alert alert) {
        boolean handled = process(alert);

        if (!handled && nextHandler != null) {
            nextHandler.handle(alert);
        }
    }

    protected abstract boolean process(Alert alert);
}
