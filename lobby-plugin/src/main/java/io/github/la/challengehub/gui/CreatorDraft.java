package io.github.la.challengehub.gui;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.LinkedHashMap;
import org.bukkit.Difficulty;

public final class CreatorDraft {
    private String templateId;
    private final Set<String> pluginIds = new LinkedHashSet<>();
    private final Set<String> enabledChallengeIds = new LinkedHashSet<>();
    private final Map<String, String> challengeSettings = new LinkedHashMap<>();
    private String displayName;
    private Difficulty difficulty = Difficulty.NORMAL;

    public CreatorDraft(String displayName) {
        this.displayName = displayName;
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
}
