package io.github.la.challengehub.controller;

import java.nio.file.Path;
import java.util.List;
import java.util.OptionalLong;
import java.util.UUID;
import org.bukkit.Difficulty;

public record InstanceDescriptor(
    String id,
    String displayName,
    UUID ownerUuid,
    String templateId,
    List<String> pluginIds,
    Difficulty difficulty,
    List<String> enabledChallengeIds,
    String type,
    String host,
    int port,
    OptionalLong levelSeed,
    InstanceStatus status,
    long pid,
    boolean ready,
    long statusChangedAt,
    Path path
) {
    public boolean hasPid() {
        return this.pid > 0L;
    }

    public boolean hasType(String typeId) {
        return typeId.equalsIgnoreCase(this.type);
    }
}
