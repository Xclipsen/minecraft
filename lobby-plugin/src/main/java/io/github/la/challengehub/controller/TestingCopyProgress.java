package io.github.la.challengehub.controller;

public record TestingCopyProgress(Phase phase, long copiedBytes, long totalBytes, long startedAtMillis) {
    public enum Phase {
        SCANNING,
        COPYING,
        STARTING
    }
}
