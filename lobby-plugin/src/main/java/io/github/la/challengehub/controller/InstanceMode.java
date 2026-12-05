package io.github.la.challengehub.controller;

public enum InstanceMode {
    CHALLENGE(ChallengeServerController.CHALLENGE_TYPE_ID, ChallengeServerController.CORE_CHALLENGE_PLUGIN_ID, "Challenge");

    private final String typeId;
    private final String corePluginId;
    private final String label;

    InstanceMode(String typeId, String corePluginId, String label) {
        this.typeId = typeId;
        this.corePluginId = corePluginId;
        this.label = label;
    }

    public String typeId() {
        return this.typeId;
    }

    public String corePluginId() {
        return this.corePluginId;
    }

    public String label() {
        return this.label;
    }
}
