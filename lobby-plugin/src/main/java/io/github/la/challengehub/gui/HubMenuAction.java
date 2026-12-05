package io.github.la.challengehub.gui;

import io.github.la.challengehub.controller.ChallengeServerController;

public record HubMenuAction(HubMenuActionType type, String value) {
    public static HubMenuAction openCreator() {
        return new HubMenuAction(HubMenuActionType.OPEN_CREATOR, "");
    }

    public static HubMenuAction hardcore() {
        return new HubMenuAction(HubMenuActionType.HARDCORE, "");
    }

    public static HubMenuAction normal() {
        return new HubMenuAction(HubMenuActionType.NORMAL, "");
    }

    public static HubMenuAction pvp() {
        return new HubMenuAction(HubMenuActionType.PVP, "");
    }

    public static HubMenuAction instance(String instanceId) {
        return new HubMenuAction(HubMenuActionType.INSTANCE, instanceId);
    }

    public static HubMenuAction confirmDelete(String instanceId) {
        return new HubMenuAction(HubMenuActionType.CONFIRM_DELETE, instanceId);
    }

    public static HubMenuAction cancelDelete() {
        return new HubMenuAction(HubMenuActionType.CANCEL_DELETE, "");
    }

    public static HubMenuAction confirmReset() {
        return new HubMenuAction(HubMenuActionType.CONFIRM_RESET, ChallengeServerController.HARDCORE_INSTANCE_ID);
    }

    public static HubMenuAction cancelReset() {
        return new HubMenuAction(HubMenuActionType.CANCEL_RESET, "");
    }
}
