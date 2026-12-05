package io.github.la.challengehub.controller;

import java.io.IOException;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;

public interface ChallengeServerController {
    String CORE_CHALLENGE_PLUGIN_ID = "la-challenge";
    String CHALLENGE_TYPE_ID = "challenge";
    String NORMAL_TYPE_ID = "normal";
    String HARDCORE_TYPE_ID = "hardcore";
    String PVP_TYPE_ID = "pvp";
    String NORMAL_INSTANCE_ID = "normal";
    String HARDCORE_INSTANCE_ID = "hardcore";
    String HARDCORE_TESTING_INSTANCE_ID = "hardcore-testing";
    String PVP_INSTANCE_ID = "pvp";
    String PVP_PLUGIN_ID = "la-pvp";
    String CITIZENS_RUNTIME_JAR = "citizens.jar";
    String HARDCORE_LOD_RUNTIME_JAR = "lod-server-support.jar";
    String HARDCORE_CHUNK_PRELOADER_RUNTIME_JAR = "chunky.jar";
    String HARDCORE_XP_CLUMPS_RUNTIME_JAR = "pvp-clumps.jar";
    String HARDCORE_PLUGIN_JAR = "hardcore.jar";

    List<TemplateDescriptor> listTemplates() throws IOException;

    List<PluginDescriptor> listPlugins() throws IOException;

    List<InstanceDescriptor> listInstances() throws IOException;

    Optional<InstanceDescriptor> instance(String instanceId) throws IOException;

    InstanceDescriptor createInstance(String templateId, List<String> pluginIds, UUID ownerUuid, String ownerName, String displayName, InstanceCreateOptions options)
        throws IOException, ControllerException;

    InstanceDescriptor ensureHardcoreInstance(UUID ownerUuid, String ownerName) throws IOException, ControllerException;

    InstanceDescriptor ensureNormalInstance(UUID ownerUuid, String ownerName) throws IOException, ControllerException;

    InstanceDescriptor ensurePvpInstance(UUID ownerUuid, String ownerName) throws IOException, ControllerException;

    InstanceDescriptor startInstance(String instanceId) throws IOException, ControllerException;

    InstanceDescriptor stopInstance(String instanceId) throws IOException, ControllerException;

    InstanceDescriptor restartInstance(String instanceId) throws IOException, ControllerException;

    InstanceDescriptor addWhitelistEntry(String instanceId, UUID playerUuid, String playerName) throws IOException, ControllerException;

    InstanceDescriptor removeWhitelistEntry(String instanceId, UUID playerUuid) throws IOException, ControllerException;

    List<WhitelistEntry> listWhitelistEntries(String instanceId) throws IOException, ControllerException;

    boolean canAccess(String instanceId, UUID playerUuid) throws IOException, ControllerException;

    default boolean isOwner(InstanceDescriptor instance, UUID playerUuid) {
        return instance.ownerUuid().equals(playerUuid);
    }

    default boolean isProtectedInstance(InstanceDescriptor instance) {
        return NORMAL_INSTANCE_ID.equalsIgnoreCase(instance.id())
            || HARDCORE_INSTANCE_ID.equalsIgnoreCase(instance.id())
            || PVP_INSTANCE_ID.equalsIgnoreCase(instance.id());
    }

    InstanceDescriptor resetHardcoreInstance() throws IOException, ControllerException;

    default InstanceDescriptor startHardcoreTesting(UUID operatorUuid, String operatorName) throws IOException, ControllerException {
        return startHardcoreTesting(operatorUuid, operatorName, progress -> {});
    }

    InstanceDescriptor startHardcoreTesting(UUID operatorUuid, String operatorName, Consumer<TestingCopyProgress> progressListener)
        throws IOException, ControllerException;

    InstanceDescriptor stopHardcoreTesting() throws IOException, ControllerException;

    void finishHardcoreTesting() throws IOException, ControllerException;

    boolean deleteInstance(String instanceId) throws IOException, ControllerException;
}
