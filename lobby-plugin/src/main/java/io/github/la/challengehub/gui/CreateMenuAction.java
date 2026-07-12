package io.github.la.challengehub.gui;

public record CreateMenuAction(CreateMenuActionType type, String value) {
    public static CreateMenuAction selectTemplate(String templateId) {
        return new CreateMenuAction(CreateMenuActionType.SELECT_TEMPLATE, templateId);
    }

    public static CreateMenuAction togglePlugin(String pluginId) {
        return new CreateMenuAction(CreateMenuActionType.TOGGLE_PLUGIN, pluginId);
    }

    public static CreateMenuAction toggleChallenge(String challengeId) {
        return new CreateMenuAction(CreateMenuActionType.TOGGLE_CHALLENGE, challengeId);
    }

    public static CreateMenuAction openChallengeSettings(String challengeId) {
        return new CreateMenuAction(CreateMenuActionType.OPEN_CHALLENGE_SETTINGS, challengeId);
    }

    public static CreateMenuAction setChallengeSetting(String key, String value) {
        return new CreateMenuAction(CreateMenuActionType.SET_CHALLENGE_SETTING, key + "=" + value);
    }

    public String settingKey() {
        int separator = this.value.indexOf('=');
        return separator < 0 ? this.value : this.value.substring(0, separator);
    }

    public String settingValue() {
        int separator = this.value.indexOf('=');
        return separator < 0 ? "" : this.value.substring(separator + 1);
    }

    public static CreateMenuAction simple(CreateMenuActionType type) {
        return new CreateMenuAction(type, "");
    }
}
