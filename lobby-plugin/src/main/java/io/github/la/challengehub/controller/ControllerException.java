package io.github.la.challengehub.controller;

public final class ControllerException extends Exception {
    public ControllerException(String message) {
        super(message);
    }

    public ControllerException(String message, Throwable cause) {
        super(message, cause);
    }
}
