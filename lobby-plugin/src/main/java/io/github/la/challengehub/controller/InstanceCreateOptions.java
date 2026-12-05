package io.github.la.challengehub.controller;

import io.github.la.challengehub.seed.SeedSearchCriteria;
import io.github.la.challengehub.seed.SeedSearchResult;
import java.util.List;
import java.util.Map;
import java.util.OptionalLong;
import org.bukkit.Difficulty;

public record InstanceCreateOptions(
    InstanceMode mode,
    Difficulty difficulty,
    List<String> enabledChallengeIds,
    Map<String, String> challengeSettings,
    OptionalLong levelSeed,
    SeedSearchCriteria seedSearchCriteria,
    SeedSearchResult seedSearchResult
) {
    public InstanceCreateOptions(Difficulty difficulty, List<String> enabledChallengeIds) {
        this(InstanceMode.CHALLENGE, difficulty, enabledChallengeIds, Map.of());
    }

    public InstanceCreateOptions(Difficulty difficulty, List<String> enabledChallengeIds, Map<String, String> challengeSettings) {
        this(InstanceMode.CHALLENGE, difficulty, enabledChallengeIds, challengeSettings);
    }

    public InstanceCreateOptions(InstanceMode mode, Difficulty difficulty, List<String> enabledChallengeIds, Map<String, String> challengeSettings) {
        this(mode, difficulty, enabledChallengeIds, challengeSettings, OptionalLong.empty(), null, null);
    }

    public InstanceCreateOptions {
        mode = mode == null ? InstanceMode.CHALLENGE : mode;
        difficulty = difficulty == null ? Difficulty.NORMAL : difficulty;
        enabledChallengeIds = enabledChallengeIds == null ? List.of() : List.copyOf(enabledChallengeIds);
        challengeSettings = challengeSettings == null ? Map.of() : Map.copyOf(challengeSettings);
        levelSeed = levelSeed == null ? OptionalLong.empty() : levelSeed;
    }

    public static InstanceCreateOptions defaults() {
        return new InstanceCreateOptions(Difficulty.NORMAL, List.of(), Map.of());
    }

    public InstanceCreateOptions withSeed(SeedSearchCriteria criteria, SeedSearchResult result) {
        OptionalLong seed = result == null ? OptionalLong.empty() : OptionalLong.of(result.seed());
        return new InstanceCreateOptions(this.mode, this.difficulty, this.enabledChallengeIds, this.challengeSettings, seed, criteria, result);
    }
}
