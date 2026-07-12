package io.github.la.challengehub.controller;

import java.util.List;
import java.util.Map;
import org.bukkit.Difficulty;

public record InstanceCreateOptions(Difficulty difficulty, List<String> enabledChallengeIds, Map<String, String> challengeSettings) {
    public InstanceCreateOptions(Difficulty difficulty, List<String> enabledChallengeIds) {
        this(difficulty, enabledChallengeIds, Map.of());
    }

    public InstanceCreateOptions {
        difficulty = difficulty == null ? Difficulty.NORMAL : difficulty;
        enabledChallengeIds = enabledChallengeIds == null ? List.of() : List.copyOf(enabledChallengeIds);
        challengeSettings = challengeSettings == null ? Map.of() : Map.copyOf(challengeSettings);
    }

    public static InstanceCreateOptions defaults() {
        return new InstanceCreateOptions(Difficulty.NORMAL, List.of(), Map.of());
    }
}
