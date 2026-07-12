package io.github.la.challengehub.controller;

import java.nio.file.Path;

public record PluginDescriptor(String id, Path jarPath) {
}
