package edu.smarthome.patterns.chain;

/**
 * Base class for all alert handlers.
 * If this handler cannot handle an alert, it sends it to the next handler.
 */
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
