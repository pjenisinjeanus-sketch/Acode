package com.aeglen.aio.config;

/** Thrown when a profile is structurally valid JSON but violates a semantic rule. */
public final class ConfigValidationException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public ConfigValidationException(String message) {
        super(message);
    }

    public ConfigValidationException(String message, Throwable cause) {
        super(message, cause);
    }
}
