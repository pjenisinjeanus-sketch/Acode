package com.aeglen.aio.core;

/**
 * Explicit outcome of a single {@link BotAPI} action. Never null; a success always has
 * {@link ActionFailure#NONE}, a failure never does.
 */
public record ActionResult(boolean success, ActionFailure failure, String detail) {

    private static final ActionResult OK = new ActionResult(true, ActionFailure.NONE, "");

    public ActionResult {
        if (failure == null || detail == null) {
            throw new IllegalArgumentException("failure and detail must be non-null");
        }
        if (success != (failure == ActionFailure.NONE)) {
            throw new IllegalArgumentException("success must be true iff failure == NONE");
        }
    }

    public static ActionResult ok() {
        return OK;
    }

    public static ActionResult ok(String detail) {
        return new ActionResult(true, ActionFailure.NONE, detail);
    }

    public static ActionResult fail(ActionFailure failure, String detail) {
        if (failure == ActionFailure.NONE) {
            throw new IllegalArgumentException("use ok() for successes");
        }
        return new ActionResult(false, failure, detail);
    }

    public boolean failed() {
        return !success;
    }
}
