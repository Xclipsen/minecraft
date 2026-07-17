package io.github.la.challengehub.controller;

import java.io.IOException;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ChallengeServerController {
    String CORE_CHALLENGE_PLUGIN_ID = "la-challenge";
    String HARDCORE_INSTANCE_ID = "hardcore";
    String PVP_INSTANCE_ID = "pvp";
    String PVP_PLUGIN_ID = "la-pvp";
    String CITIZENS_RUNTIME_JAR = "citizens.jar";

    List<TemplateDescriptor> listTemplates() throws IOException;

    List<PluginDescriptor> listPlugins() throws IOException;

    List<InstanceDescriptor> listInstances() throws IOException;

    Optional<InstanceDescriptor> instance(String instanceId) throws IOException;

    InstanceDescriptor createInstance(String templateId, List<String> pluginIds, UUID ownerUuid, String ownerName, String displayName, InstanceCreateOptions options)
        throws IOException, ControllerException;

    InstanceDescriptor ensureHardcoreInstance(UUID ownerUuid, String ownerName) throws IOException, ControllerException;

    InstanceDescriptor ensurePvpInstance(UUID ownerUuid, String ownerName) throws IOException, ControllerException;

    InstanceDescriptor startInstance(String instanceId) throws IOException, ControllerException;

    InstanceDescriptor stopInstance(String instanceId) throws IOException, ControllerException;

    InstanceDescriptor restartInstance(String instanceId) throws IOException, ControllerException;

    InstanceDescriptor resetHardcoreInstance() throws IOException, ControllerException;

    boolean deleteInstance(String instanceId) throws IOException, ControllerException;
}
