package io.github.la.challengehub.controller;

public enum InstanceStatus {
    STOPPED,
    STARTING,
    ONLINE,
    STOPPING,
    RESTARTING,
    CRASHED;

    public String label() {
        return switch (this) {
            case STOPPED -> "Stopped";
            case STARTING -> "Starting";
            case ONLINE -> "Online";
            case STOPPING -> "Stopping";
            case RESTARTING -> "Restarting";
            case CRASHED -> "Crashed";
        };
    }

    public String detail() {
        return switch (this) {
            case STOPPED -> "No running process";
            case STARTING -> "Process running, waiting for Paper";
            case ONLINE -> "Paper startup complete";
            case STOPPING -> "Stop signal sent";
            case RESTARTING -> "Restart in progress";
            case CRASHED -> "Process exited unexpectedly";
        };
    }

    public boolean hasRunningProcess() {
        return this == STARTING || this == ONLINE || this == STOPPING || this == RESTARTING;
    }
}
