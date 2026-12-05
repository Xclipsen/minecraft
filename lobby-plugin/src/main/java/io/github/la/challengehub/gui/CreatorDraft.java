package io.github.la.challengehub.gui;

import io.github.la.challengehub.controller.InstanceMode;
import io.github.la.challengehub.seed.SeedSearchCriteria;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.LinkedHashMap;
import java.util.Map;
import org.bukkit.Difficulty;

public final class CreatorDraft {
    private InstanceMode mode = InstanceMode.CHALLENGE;
    private String templateId;
    private final Set<String> pluginIds = new LinkedHashSet<>();
    private final Set<String> enabledChallengeIds = new LinkedHashSet<>();
    private final Map<String, String> challengeSettings = new LinkedHashMap<>();
    private String displayName;
    private Difficulty difficulty = Difficulty.NORMAL;
    private boolean seedFinderEnabled;
    private SeedSearchCriteria seedSearchCriteria = SeedSearchCriteria.defaults();

    public CreatorDraft(String displayName) {
        this.displayName = displayName;
    }

    public InstanceMode mode() {
        return this.mode;
    }

    public void cycleMode() {
        this.mode = InstanceMode.CHALLENGE;
    }

    public String templateId() {
        return this.templateId;
    }

    public void templateId(String templateId) {
        this.templateId = templateId;
    }

    public List<String> pluginIds() {
        return List.copyOf(this.pluginIds);
    }

    public boolean hasPlugin(String pluginId) {
        return this.pluginIds.contains(pluginId);
    }

    public void togglePlugin(String pluginId) {
        if (!this.pluginIds.remove(pluginId)) {
            this.pluginIds.add(pluginId);
        }
    }

    public List<String> enabledChallengeIds() {
        return List.copyOf(this.enabledChallengeIds);
    }

    public boolean isChallengeEnabled(String challengeId) {
        return this.enabledChallengeIds.contains(challengeId);
    }

    public void toggleChallenge(String challengeId) {
        if (!this.enabledChallengeIds.remove(challengeId)) {
            this.enabledChallengeIds.add(challengeId);
        }
    }

    public Map<String, String> challengeSettings() {
        return Map.copyOf(this.challengeSettings);
    }

    public String challengeSetting(String key, String defaultValue) {
        return this.challengeSettings.getOrDefault(key, defaultValue);
    }

    public void setChallengeSetting(String key, String value) {
        this.challengeSettings.put(key, value);
    }

    public String displayName() {
        return this.displayName;
    }

    public void displayName(String displayName) {
        this.displayName = displayName;
    }

    public Difficulty difficulty() {
        return this.difficulty;
    }

    public void cycleDifficulty() {
        this.difficulty = switch (this.difficulty) {
            case PEACEFUL -> Difficulty.EASY;
            case EASY -> Difficulty.NORMAL;
            case NORMAL -> Difficulty.HARD;
            case HARD -> Difficulty.PEACEFUL;
        };
    }

    public boolean seedFinderEnabled() {
        return this.seedFinderEnabled;
    }

    public void toggleSeedFinder() {
        this.seedFinderEnabled = !this.seedFinderEnabled;
    }

    public SeedSearchCriteria seedSearchCriteria() {
        return this.seedSearchCriteria;
    }

    public void toggleSeedVillage() {
        this.seedSearchCriteria = this.seedSearchCriteria.withVillage(!this.seedSearchCriteria.village());
    }

    public void toggleSeedLavaPool() {
        this.seedSearchCriteria = this.seedSearchCriteria.withLavaPool(!this.seedSearchCriteria.lavaPool());
    }

    public void toggleSeedRuinedPortal() {
        this.seedSearchCriteria = this.seedSearchCriteria.withRuinedPortal(!this.seedSearchCriteria.ruinedPortal());
    }

    public void toggleSeedOcean() {
        this.seedSearchCriteria = this.seedSearchCriteria.withOcean(!this.seedSearchCriteria.ocean());
    }

    public void toggleSeedGoodNether() {
        this.seedSearchCriteria = this.seedSearchCriteria.withGoodNether(!this.seedSearchCriteria.goodNether());
    }

    public void cycleSeedTimeout() {
        int next = switch (this.seedSearchCriteria.timeoutSeconds()) {
            case 60 -> 120;
            case 120 -> 300;
            default -> 60;
        };
        this.seedSearchCriteria = this.seedSearchCriteria.withTimeoutSeconds(next);
    }
}
