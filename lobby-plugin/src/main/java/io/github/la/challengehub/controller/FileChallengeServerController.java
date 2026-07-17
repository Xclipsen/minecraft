package io.github.la.challengehub.controller;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.StringReader;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.Properties;
import java.util.Set;
import java.util.UUID;
import java.util.jar.JarFile;
import java.util.stream.Stream;
import org.bukkit.Difficulty;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

public final class FileChallengeServerController implements ChallengeServerController {
    private static final String METADATA_FILE = "instance.properties";
    private static final String STATUS_CHANGED_AT_PROPERTY = "statusChangedAt";
    private static final String STARTED_AT_PROPERTY = "startedAt";
    private static final String HARDCORE_PAUSE_WHEN_EMPTY_SECONDS = "1";
    private static final int READY_MARKER_READ_BYTES = 64 * 1024;

    private final JavaPlugin plugin;
    private final NetworkLayout layout;

    public FileChallengeServerController(JavaPlugin plugin, NetworkLayout layout) {
        this.plugin = plugin;
        this.layout = layout;
    }

    @Override
    public List<TemplateDescriptor> listTemplates() throws IOException {
        Path templates = this.layout.root().resolve("templates");
        if (!Files.isDirectory(templates)) {
            return List.of();
        }
        try (Stream<Path> stream = Files.list(templates)) {
            return stream
                .filter(Files::isDirectory)
                .map(path -> new TemplateDescriptor(path.getFileName().toString(), path))
                .sorted(Comparator.comparing(TemplateDescriptor::id))
                .toList();
        }
    }

    @Override
    public List<PluginDescriptor> listPlugins() throws IOException {
        Path pluginJars = this.layout.root().resolve("plugin-jars");
        if (!Files.isDirectory(pluginJars)) {
            return List.of();
        }
        try (Stream<Path> stream = Files.list(pluginJars)) {
            return stream
                .filter(path -> Files.isRegularFile(path) && path.getFileName().toString().endsWith(".jar"))
                .map(path -> new PluginDescriptor(stripJar(path.getFileName().toString()), path))
                .sorted(Comparator.comparing(PluginDescriptor::id))
                .toList();
        }
    }

    @Override
    public List<InstanceDescriptor> listInstances() throws IOException {
        Path instances = this.layout.root().resolve("instances");
        if (!Files.isDirectory(instances)) {
            return List.of();
        }
        try (Stream<Path> stream = Files.list(instances)) {
            List<InstanceDescriptor> result = new ArrayList<>();
            for (Path path : stream.filter(Files::isDirectory).sorted().toList()) {
                Optional<InstanceDescriptor> descriptor = descriptor(path);
                descriptor.ifPresent(result::add);
            }
            return result;
        }
    }

    @Override
    public Optional<InstanceDescriptor> instance(String instanceId) throws IOException {
        return descriptor(instancePath(instanceId));
    }

    @Override
    public InstanceDescriptor createInstance(String templateId, List<String> pluginIds, UUID ownerUuid, String ownerName, String displayName, InstanceCreateOptions options)
        throws IOException, ControllerException {
        InstanceCreateOptions createOptions = options == null ? InstanceCreateOptions.defaults() : options;
        if (listInstances().size() >= this.layout.maxInstances()) {
            throw new ControllerException("Maximum local instance count reached: " + this.layout.maxInstances());
        }

        Path template = templatePath(templateId);
        if (!Files.isDirectory(template)) {
            throw new ControllerException("Unknown template: " + templateId);
        }
        List<String> effectivePluginIds = effectivePluginIds(pluginIds);
        validatePluginJars(effectivePluginIds);

        String instanceId = uniqueInstanceId(displayName);
        Path instance = instancePath(instanceId);
        Files.createDirectories(instance);
        Files.createDirectories(instance.resolve("plugins"));
        Files.createDirectories(instance.resolve("config"));
        Files.createDirectories(instance.resolve("logs"));

        int port = allocatePort();
        copyTemplate(template, instance, instanceId, port, createOptions);
        copySelectedPlugins(effectivePluginIds, instance.resolve("plugins"));
        writeChallengePluginConfig(instance, createOptions);
        writeOwnerAccess(instance, ownerUuid, ownerName);
        writeStartScript(instance, HeapProfile.STANDARD);

        Properties properties = new Properties();
        properties.setProperty("id", instanceId);
        properties.setProperty("displayName", displayName);
        properties.setProperty("ownerUuid", ownerUuid.toString());
        properties.setProperty("ownerName", ownerName);
        properties.setProperty("templateId", templateId);
        properties.setProperty("pluginIds", String.join(",", effectivePluginIds));
        properties.setProperty("difficulty", createOptions.difficulty().name());
        properties.setProperty("enabledChallengeIds", String.join(",", createOptions.enabledChallengeIds()));
        if (createOptions.levelSeed().isPresent()) {
            properties.setProperty("levelSeed", Long.toString(createOptions.levelSeed().getAsLong()));
        }
        if (createOptions.seedSearchCriteria() != null) {
            properties.setProperty("seedCriteria", createOptions.seedSearchCriteria().toMetadataString());
        }
        if (createOptions.seedSearchResult() != null) {
            properties.setProperty("seedMatches", createOptions.seedSearchResult().matchesMetadata());
            properties.setProperty("seedSearchSource", createOptions.seedSearchResult().source());
            properties.setProperty("seedSearchScore", Integer.toString(createOptions.seedSearchResult().score()));
            properties.setProperty("seedSearchDurationMillis", Long.toString(createOptions.seedSearchResult().durationMillis()));
        }
        properties.setProperty("host", this.layout.host());
        properties.setProperty("port", Integer.toString(port));
        properties.setProperty("status", InstanceStatus.STOPPED.name());
        properties.setProperty(STATUS_CHANGED_AT_PROPERTY, Long.toString(System.currentTimeMillis()));
        storeProperties(instance, properties);

        return descriptor(instance)
            .orElseThrow(() -> new ControllerException("Instance was created, but metadata is missing: " + instanceId));
    }

    @Override
    public InstanceDescriptor startInstance(String instanceId) throws IOException, ControllerException {
        Path instance = instancePath(instanceId);
        loadRequiredProperties(instance);
        return launchInstance(instance, InstanceStatus.STARTING);
    }

    private synchronized InstanceDescriptor launchInstance(Path instance, InstanceStatus launchStatus) throws IOException, ControllerException {
        Optional<InstanceDescriptor> existing = descriptor(instance);
        if (existing.isPresent() && existing.get().pid() > 0L && isAlive(existing.get().pid())) {
            return existing.get();
        }

        Properties properties = loadRequiredProperties(instance);
        refreshInstancePlugins(instance, properties);

        Path serverJar = instance.resolve("server.jar");
        if (!Files.isRegularFile(serverJar)) {
            throw new ControllerException("server.jar is missing in " + instance);
        }
        Path eula = instance.resolve("eula.txt");
        if (!Files.isRegularFile(eula) || !Files.readString(eula).toLowerCase(Locale.ROOT).contains("eula=true")) {
            throw new ControllerException("EULA is not accepted for this instance: " + instance.resolve("eula.txt"));
        }

        HeapProfile heapProfile = heapProfile(properties);
        ensureHeapCapacity(instance, heapProfile);
        writeStartScript(instance, heapProfile);

        Path latestLog = instance.resolve("logs/latest.log");
        Files.createDirectories(latestLog.getParent());
        Files.deleteIfExists(latestLog);
        Process process = new ProcessBuilder("./start.sh")
            .directory(instance.toFile())
            .redirectOutput(latestLog.toFile())
            .redirectErrorStream(true)
            .start();

        properties.setProperty("pid", Long.toString(process.pid()));
        properties.setProperty(STARTED_AT_PROPERTY, Long.toString(System.currentTimeMillis()));
        setStatus(properties, launchStatus, true);
        storeProperties(instance, properties);
        return descriptor(instance).orElseThrow();
    }

    @Override
    public InstanceDescriptor ensureHardcoreInstance(UUID ownerUuid, String ownerName) throws IOException, ControllerException {
        Optional<InstanceDescriptor> existing = instance(ChallengeServerController.HARDCORE_INSTANCE_ID);
        if (existing.isPresent()) {
            return existing.get();
        }
        if (listInstances().size() >= this.layout.maxInstances()) {
            throw new ControllerException("Maximum local instance count reached: " + this.layout.maxInstances());
        }

        Path template = hardcoreTemplate();
        Path instance = instancePath(ChallengeServerController.HARDCORE_INSTANCE_ID);
        Files.createDirectories(instance);
        Files.createDirectories(instance.resolve("plugins"));
        Files.createDirectories(instance.resolve("config"));
        Files.createDirectories(instance.resolve("logs"));

        int port = allocatePort();
        copyTemplate(template, instance, ChallengeServerController.HARDCORE_INSTANCE_ID, port, new InstanceCreateOptions(Difficulty.HARD, List.of()));
        installHardcoreChallengePlugin(instance);
        writeHardcoreServerProperties(instance);
        writeHardcoreChallengePluginConfig(instance, true);
        writeHardcoreAccess(instance, ownerUuid, ownerName);
        writeStartScript(instance, HeapProfile.HARDCORE);

        Properties properties = new Properties();
        properties.setProperty("id", ChallengeServerController.HARDCORE_INSTANCE_ID);
        properties.setProperty("displayName", "Hardcore");
        properties.setProperty("ownerUuid", ownerUuid.toString());
        properties.setProperty("ownerName", ownerName);
        properties.setProperty("templateId", template.getFileName().toString());
        properties.setProperty("pluginIds", ChallengeServerController.CORE_CHALLENGE_PLUGIN_ID);
        properties.setProperty("difficulty", Difficulty.HARD.name());
        properties.setProperty("enabledChallengeIds", "");
        properties.setProperty("type", "hardcore");
        properties.setProperty("host", this.layout.host());
        properties.setProperty("port", Integer.toString(port));
        properties.setProperty("status", InstanceStatus.STOPPED.name());
        properties.setProperty(STATUS_CHANGED_AT_PROPERTY, Long.toString(System.currentTimeMillis()));
        storeProperties(instance, properties);

        return descriptor(instance)
            .orElseThrow(() -> new ControllerException("Hardcore instance was created, but metadata is missing."));
    }

    @Override
    public InstanceDescriptor ensurePvpInstance(UUID ownerUuid, String ownerName) throws IOException, ControllerException {
        Optional<InstanceDescriptor> existing = instance(ChallengeServerController.PVP_INSTANCE_ID);
        if (existing.isPresent()) {
            writePvpAccess(instancePath(ChallengeServerController.PVP_INSTANCE_ID), ownerUuid, ownerName);
            return existing.get();
        }
        if (listInstances().size() >= this.layout.maxInstances()) {
            throw new ControllerException("Maximum local instance count reached: " + this.layout.maxInstances());
        }

        Path template = hardcoreTemplate();
        Path instance = instancePath(ChallengeServerController.PVP_INSTANCE_ID);
        Files.createDirectories(instance);
        Files.createDirectories(instance.resolve("plugins"));
        Files.createDirectories(instance.resolve("config"));
        Files.createDirectories(instance.resolve("logs"));

        int port = allocatePort();
        copyTemplate(template, instance, ChallengeServerController.PVP_INSTANCE_ID, port, InstanceCreateOptions.defaults());
        removeChallengePluginFromSpecialInstance(instance);
        copyPvpRuntimePlugins(this.layout.root().resolve("pvp-jars"), instance.resolve("plugins"));
        writePvpServerProperties(instance);
        writePvpBukkitConfig(instance);
        writePvpAccess(instance, ownerUuid, ownerName);
        writeStartScript(instance, HeapProfile.STANDARD);

        Properties properties = new Properties();
        properties.setProperty("id", ChallengeServerController.PVP_INSTANCE_ID);
        properties.setProperty("displayName", "PvP Practice");
        properties.setProperty("ownerUuid", ownerUuid.toString());
        properties.setProperty("ownerName", ownerName);
        properties.setProperty("templateId", template.getFileName().toString());
        properties.setProperty("pluginIds", ChallengeServerController.PVP_PLUGIN_ID);
        properties.setProperty("difficulty", Difficulty.NORMAL.name());
        properties.setProperty("enabledChallengeIds", "");
        properties.setProperty("type", "pvp");
        properties.setProperty("host", this.layout.host());
        properties.setProperty("port", Integer.toString(port));
        properties.setProperty("status", InstanceStatus.STOPPED.name());
        properties.setProperty(STATUS_CHANGED_AT_PROPERTY, Long.toString(System.currentTimeMillis()));
        storeProperties(instance, properties);

        return descriptor(instance)
            .orElseThrow(() -> new ControllerException("PvP instance was created, but metadata is missing."));
    }

    private void refreshInstancePlugins(Path instance, Properties properties) throws IOException, ControllerException {
        List<String> pluginIds = splitList(properties.getProperty("pluginIds", ""));
        if ("hardcore".equalsIgnoreCase(properties.getProperty("type", ""))) {
            installHardcoreChallengePlugin(instance);
            writeHardcoreServerProperties(instance);
            writeHardcoreChallengePluginConfig(instance, false);
            writeHardcoreAccess(instance, properties);
            return;
        }
        if ("pvp".equalsIgnoreCase(properties.getProperty("type", ""))) {
            removeChallengePluginFromSpecialInstance(instance);
            copyPvpRuntimePlugins(this.layout.root().resolve("pvp-jars"), instance.resolve("plugins"));
            writePvpServerProperties(instance);
            writePvpBukkitConfig(instance);
            return;
        }
        if (pluginIds.isEmpty()) {
            pluginIds = List.of(ChallengeServerController.CORE_CHALLENGE_PLUGIN_ID);
        }
        Files.createDirectories(instance.resolve("plugins"));
        copySelectedPlugins(pluginIds, instance.resolve("plugins"));
    }

    @Override
    public InstanceDescriptor stopInstance(String instanceId) throws IOException, ControllerException {
        Path instance = instancePath(instanceId);
        Properties properties = loadRequiredProperties(instance);
        Optional<Long> existingPid = pid(properties);
        if (existingPid.isEmpty() || !isAlive(existingPid.get())) {
            properties.remove("pid");
            setStatus(properties, InstanceStatus.STOPPED, true);
            storeProperties(instance, properties);
            return descriptor(instance).orElseThrow();
        }

        setStatus(properties, InstanceStatus.STOPPING, true);
        storeProperties(instance, properties);
        ProcessHandle.of(existingPid.get()).ifPresent(ProcessHandle::destroy);
        return descriptor(instance).orElseThrow();
    }

    @Override
    public InstanceDescriptor restartInstance(String instanceId) throws IOException, ControllerException {
        Path instance = instancePath(instanceId);
        Properties properties = loadRequiredProperties(instance);
        Optional<Long> existingPid = pid(properties);
        if (existingPid.isPresent() && isAlive(existingPid.get())) {
            properties.setProperty(STARTED_AT_PROPERTY, Long.toString(System.currentTimeMillis()));
            setStatus(properties, InstanceStatus.RESTARTING, true);
            storeProperties(instance, properties);
            ProcessHandle.of(existingPid.get()).ifPresent(ProcessHandle::destroy);
            scheduleRestartAfterStop(instance, existingPid.get());
            return descriptor(instance).orElseThrow();
        }

        properties.remove("pid");
        return launchInstance(instance, InstanceStatus.RESTARTING);
    }

    private void scheduleRestartAfterStop(Path instance, long pid) {
        this.plugin.getServer().getScheduler().runTaskAsynchronously(this.plugin, () -> {
            try {
                if (!waitUntilStopped(pid, 15_000L)) {
                    this.plugin.getLogger().warning("Instance is still running and could not be restarted yet: " + instance.getFileName());
                    return;
                }
                launchInstance(instance, InstanceStatus.RESTARTING);
            } catch (ControllerException | IOException exception) {
                this.plugin.getLogger().warning("Could not restart instance " + instance.getFileName() + ": " + exception.getMessage());
            }
        });
    }

    @Override
    public InstanceDescriptor resetHardcoreInstance() throws IOException, ControllerException {
        Path instance = instancePath(ChallengeServerController.HARDCORE_INSTANCE_ID);
        Properties properties = loadRequiredProperties(instance);
        if (!"hardcore".equalsIgnoreCase(properties.getProperty("type", ""))) {
            throw new ControllerException("The protected hardcore server is missing.");
        }

        stopForDelete(instance);
        deleteIfExists(instance.resolve("world"));
        deleteIfExists(instance.resolve("world_nether"));
        deleteIfExists(instance.resolve("world_the_end"));
        deleteIfExists(instance.resolve("usercache.json"));
        deleteIfExists(instance.resolve("banned-ips.json"));
        deleteIfExists(instance.resolve("banned-players.json"));
        deleteIfExists(instance.resolve("whitelist.json"));
        installHardcoreChallengePlugin(instance);
        writeHardcoreServerProperties(instance);
        writeHardcoreChallengePluginConfig(instance, true);
        try {
            writeHardcoreAccess(instance, UUID.fromString(properties.getProperty("ownerUuid")), properties.getProperty("ownerName"));
        } catch (IllegalArgumentException exception) {
            throw new ControllerException("The hardcore owner UUID is invalid.");
        }

        properties.remove("pid");
        setStatus(properties, InstanceStatus.STOPPED, true);
        properties.setProperty("lastResetAt", Long.toString(System.currentTimeMillis()));
        storeProperties(instance, properties);
        return descriptor(instance).orElseThrow();
    }

    @Override
    public boolean deleteInstance(String instanceId) throws IOException, ControllerException {
        if (ChallengeServerController.HARDCORE_INSTANCE_ID.equalsIgnoreCase(instanceId)) {
            throw new ControllerException("The hardcore server is protected. Use reset instead.");
        }
        if (ChallengeServerController.PVP_INSTANCE_ID.equalsIgnoreCase(instanceId)) {
            throw new ControllerException("The PvP practice server is protected.");
        }
        Path instance = instancePath(instanceId);
        if (!Files.exists(instance)) {
            return false;
        }
        stopForDelete(instance);
        deleteRecursively(instance);
        return true;
    }

    private void copyTemplate(Path template, Path instance, String instanceId, int port, InstanceCreateOptions options) throws IOException {
        copyIfExists(template.resolve("server.jar"), instance.resolve("server.jar"));
        copyIfExists(template.resolve("eula.txt"), instance.resolve("eula.txt"));
        copyDirectoryIfExists(template.resolve("plugins"), instance.resolve("plugins"));
        copyConfigTemplates(template.resolve("config"), instance.resolve("config"));

        Path propertiesTemplate = template.resolve("server.properties.template");
        String serverProperties = Files.isRegularFile(propertiesTemplate)
            ? Files.readString(propertiesTemplate)
            : "server-ip={host}\nserver-port={port}\n";
        serverProperties = serverProperties
            .replace("{instance_id}", instanceId)
            .replace("{host}", this.layout.host())
            .replace("{port}", Integer.toString(port));
        Files.writeString(instance.resolve("server.properties"), serverPropertiesWithOptions(serverProperties, options));
    }

    private Path hardcoreTemplate() throws IOException, ControllerException {
        Path preferred = this.layout.root().resolve("templates").resolve("challenge-paper-26.1.2").normalize();
        if (Files.isDirectory(preferred)) {
            return preferred;
        }
        List<TemplateDescriptor> templates = listTemplates();
        if (templates.isEmpty()) {
            throw new ControllerException("No template is available for the hardcore server.");
        }
        return templates.get(0).path();
    }

    private void removeChallengePluginFromSpecialInstance(Path instance) throws IOException, ControllerException {
        deleteIfExists(instance.resolve("plugins").resolve(ChallengeServerController.CORE_CHALLENGE_PLUGIN_ID + ".jar"));
        deleteIfExists(instance.resolve("plugins").resolve("LaChallengePlugin"));
    }

    private void installHardcoreChallengePlugin(Path instance) throws IOException, ControllerException {
        copySelectedPlugins(List.of(ChallengeServerController.CORE_CHALLENGE_PLUGIN_ID), instance.resolve("plugins"));
    }

    private void writeHardcoreServerProperties(Path instance) throws IOException {
        Path propertiesPath = instance.resolve("server.properties");
        Properties serverProperties = new Properties();
        if (Files.isRegularFile(propertiesPath)) {
            try (InputStream input = Files.newInputStream(propertiesPath)) {
                serverProperties.load(input);
            }
        }
        serverProperties.setProperty("server-ip", this.layout.host());
        serverProperties.setProperty("hardcore", "true");
        serverProperties.setProperty("difficulty", "hard");
        serverProperties.setProperty("gamemode", "survival");
        serverProperties.setProperty("white-list", "true");
        serverProperties.setProperty("enforce-whitelist", "true");
        serverProperties.setProperty("view-distance", "24");
        serverProperties.setProperty("simulation-distance", "8");
        serverProperties.setProperty("pause-when-empty-seconds", HARDCORE_PAUSE_WHEN_EMPTY_SECONDS);
        serverProperties.remove("level-seed");
        try (OutputStream output = Files.newOutputStream(propertiesPath)) {
            serverProperties.store(output, "Hardcore server properties");
        }
    }

    private void writePvpServerProperties(Path instance) throws IOException {
        Path propertiesPath = instance.resolve("server.properties");
        Properties serverProperties = new Properties();
        if (Files.isRegularFile(propertiesPath)) {
            try (InputStream input = Files.newInputStream(propertiesPath)) {
                serverProperties.load(input);
            }
        }
        serverProperties.setProperty("motd", "PvP Practice");
        serverProperties.setProperty("server-ip", this.layout.host());
        serverProperties.setProperty("level-name", "pvp_world");
        serverProperties.setProperty("level-type", "minecraft:normal");
        serverProperties.setProperty("generate-structures", "false");
        serverProperties.setProperty("pvp", "true");
        serverProperties.setProperty("gamemode", "adventure");
        serverProperties.setProperty("difficulty", "normal");
        serverProperties.setProperty("white-list", "false");
        serverProperties.setProperty("enforce-whitelist", "false");
        serverProperties.setProperty("spawn-protection", "0");
        serverProperties.setProperty("online-mode", "false");
        try (OutputStream output = Files.newOutputStream(propertiesPath)) {
            serverProperties.store(output, "PvP practice server properties");
        }
    }

    private void writePvpBukkitConfig(Path instance) throws IOException {
        Path bukkitPath = instance.resolve("bukkit.yml");
        YamlConfiguration config = new YamlConfiguration();
        if (Files.isRegularFile(bukkitPath)) {
            try {
                config.load(bukkitPath.toFile());
            } catch (InvalidConfigurationException exception) {
                this.plugin.getLogger().warning("Could not parse bukkit.yml for PvP instance, rewriting generator section: " + exception.getMessage());
            }
        }
        config.set("worlds.pvp_world.generator", "LaPvP:void");
        try {
            config.save(bukkitPath.toFile());
        } catch (IOException exception) {
            throw new IOException("Could not write PvP bukkit.yml generator config", exception);
        }
    }

    private void copySelectedPlugins(List<String> pluginIds, Path targetPlugins) throws IOException, ControllerException {
        for (String pluginId : pluginIds) {
            Path jar = pluginJar(pluginId);
            Files.copy(jar, targetPlugins.resolve(jar.getFileName()), StandardCopyOption.REPLACE_EXISTING);
        }
    }

    static void copyPvpRuntimePlugins(Path pluginDirectory, Path targetPlugins) throws IOException, ControllerException {
        Path pluginDir = pluginDirectory.normalize();
        List<Path> jars = List.of(
            requiredPvpRuntimeJar(pluginDir, ChallengeServerController.PVP_PLUGIN_ID + ".jar", "PvP plugin"),
            requiredPvpRuntimeJar(pluginDir, ChallengeServerController.CITIZENS_RUNTIME_JAR, "Citizens runtime jar")
        );
        Files.createDirectories(targetPlugins);
        for (Path jar : jars) {
            Files.copy(jar, targetPlugins.resolve(jar.getFileName()), StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private static Path requiredPvpRuntimeJar(Path pluginDir, String fileName, String label) throws ControllerException {
        Path jar = pluginDir.resolve(fileName).normalize();
        if (!jar.startsWith(pluginDir) || !Files.isRegularFile(jar)) {
            String guidance = ChallengeServerController.CITIZENS_RUNTIME_JAR.equals(fileName)
                ? " Supply it separately as pvp-jars/citizens.jar; it is not downloaded by installLocalNetworkPlugins."
                : " Run ./gradlew installLocalNetworkPlugins.";
            throw new ControllerException(label + " is missing: " + jar + "." + guidance);
        }
        return jar;
    }

    static String serverPropertiesWithOptions(String serverPropertiesText, InstanceCreateOptions options) throws IOException {
        Properties serverProperties = new Properties();
        serverProperties.load(new StringReader(serverPropertiesText));
        serverProperties.setProperty("difficulty", options.difficulty().name().toLowerCase(Locale.ROOT));
        serverProperties.setProperty("white-list", "true");
        serverProperties.setProperty("enforce-whitelist", "true");
        if (options.levelSeed().isPresent()) {
            serverProperties.setProperty("level-seed", Long.toString(options.levelSeed().getAsLong()));
        } else {
            serverProperties.remove("level-seed");
        }
        StringWriter writer = new StringWriter();
        serverProperties.store(writer, "Minecraft server properties");
        return writer.toString();
    }

    private void writeChallengePluginConfig(Path instance, InstanceCreateOptions options) throws IOException, ControllerException {
        Path challengeJar = instance.resolve("plugins").resolve(ChallengeServerController.CORE_CHALLENGE_PLUGIN_ID + ".jar");
        YamlConfiguration config = loadChallengeDefaultConfig(challengeJar);
        config.set("commands.settings-locked", true);
        ConfigurationSection challenges = config.getConfigurationSection("challenges");
        if (challenges != null) {
            for (String challengeId : challenges.getKeys(false)) {
                config.set("challenges." + challengeId + ".enabled", false);
            }
        }
        for (String challengeId : options.enabledChallengeIds()) {
            config.set("challenges." + challengeId + ".enabled", true);
        }
        for (var entry : options.challengeSettings().entrySet()) {
            config.set("challenges." + entry.getKey(), settingValue(entry.getValue()));
        }

        Path configPath = instance.resolve("plugins").resolve("LaChallengePlugin").resolve("config.yml");
        Files.createDirectories(configPath.getParent());
        config.save(configPath.toFile());
    }

    private void writeHardcoreChallengePluginConfig(Path instance, boolean freshRun) throws IOException, ControllerException {
        Path challengeJar = instance.resolve("plugins").resolve(ChallengeServerController.CORE_CHALLENGE_PLUGIN_ID + ".jar");
        YamlConfiguration config = loadChallengeDefaultConfig(challengeJar);
        Path configPath = instance.resolve("plugins").resolve("LaChallengePlugin").resolve("config.yml");
        if (Files.isRegularFile(configPath) && !freshRun) {
            try {
                config.load(configPath.toFile());
            } catch (InvalidConfigurationException exception) {
                throw new ControllerException("Hardcore challenge config.yml is invalid: " + exception.getMessage());
            }
        }
        if (freshRun || !Files.isRegularFile(configPath)) {
            config.set("timer.elapsed-seconds", 0L);
            config.set("timer.running", true);
        }
        config.set("timer.display.style", "red");
        config.set("timer.display.show-day-count", true);
        config.set("commands.settings-locked", true);
        config.set("death.spectator-on-lethal-damage", true);
        config.set("death.title", "Hardcore run ended");

        ConfigurationSection challenges = config.getConfigurationSection("challenges");
        if (challenges != null) {
            for (String challengeId : challenges.getKeys(false)) {
                config.set("challenges." + challengeId + ".enabled", false);
            }
        }

        Files.createDirectories(configPath.getParent());
        config.save(configPath.toFile());
    }

    private static Object settingValue(String rawValue) {
        if ("true".equalsIgnoreCase(rawValue)) {
            return true;
        }
        if ("false".equalsIgnoreCase(rawValue)) {
            return false;
        }
        return rawValue;
    }

    private YamlConfiguration loadChallengeDefaultConfig(Path challengeJar) throws IOException, ControllerException {
        YamlConfiguration config = new YamlConfiguration();
        if (!Files.isRegularFile(challengeJar)) {
            throw new ControllerException("Challenge system is missing in the new instance: " + challengeJar);
        }
        try (JarFile jarFile = new JarFile(challengeJar.toFile())) {
            java.util.jar.JarEntry entry = jarFile.getJarEntry("config.yml");
            if (entry == null) {
                throw new ControllerException("Challenge system contains no config.yml: " + challengeJar);
            }
            try (InputStream input = jarFile.getInputStream(entry);
                 InputStreamReader reader = new InputStreamReader(input, StandardCharsets.UTF_8)) {
                config.load(reader);
            }
        } catch (InvalidConfigurationException exception) {
            throw new ControllerException("Challenge config.yml is invalid: " + exception.getMessage());
        }
        return config;
    }

    private List<String> effectivePluginIds(List<String> pluginIds) {
        Set<String> effective = new LinkedHashSet<>();
        effective.add(ChallengeServerController.CORE_CHALLENGE_PLUGIN_ID);
        effective.addAll(pluginIds);
        return List.copyOf(effective);
    }

    private void validatePluginJars(List<String> pluginIds) throws ControllerException {
        for (String pluginId : pluginIds) {
            pluginJar(pluginId);
        }
    }

    private Path pluginJar(String pluginId) throws ControllerException {
        String safeId = safePathSegment(pluginId, "Plugin-ID");
        Path pluginDir = this.layout.root().resolve("plugin-jars").normalize();
        Path jar = pluginDir.resolve(safeId + ".jar").normalize();
        if (!jar.startsWith(pluginDir) || !Files.isRegularFile(jar)) {
            throw new ControllerException("Challenge system is missing in the local catalog: " + safeId + ".jar. Run ./gradlew installLocalNetworkPlugins.");
        }
        return jar;
    }

    private void writeOwnerAccess(Path instance, UUID ownerUuid, String ownerName) throws IOException {
        String safeName = ownerName == null || ownerName.isBlank() ? "Owner" : ownerName.replaceAll("[^A-Za-z0-9_]", "");
        Files.writeString(instance.resolve("ops.json"), """
            [
              {
                "uuid": "%s",
                "name": "%s",
                "level": 4,
                "bypassesPlayerLimit": true
              }
            ]
            """.formatted(ownerUuid, safeName));
        Files.writeString(instance.resolve("whitelist.json"), """
            [
              {
                "uuid": "%s",
                "name": "%s"
              }
            ]
            """.formatted(ownerUuid, safeName));
    }

    private void writeHardcoreAccess(Path instance, UUID ownerUuid, String ownerName) throws IOException {
        String safeName = ownerName == null || ownerName.isBlank() ? "Owner" : ownerName.replaceAll("[^A-Za-z0-9_]", "");
        Files.writeString(instance.resolve("ops.json"), "[]\n");
        Files.writeString(instance.resolve("whitelist.json"), """
            [
              {
                "uuid": "%s",
                "name": "%s"
              }
            ]
            """.formatted(ownerUuid, safeName));
    }

    private void writePvpAccess(Path instance, UUID ownerUuid, String ownerName) throws IOException {
        writeHardcoreAccess(instance, ownerUuid, ownerName);
    }

    private void writeHardcoreAccess(Path instance, Properties properties) throws IOException, ControllerException {
        try {
            writeHardcoreAccess(instance, UUID.fromString(properties.getProperty("ownerUuid")), properties.getProperty("ownerName"));
        } catch (IllegalArgumentException exception) {
            throw new ControllerException("The hardcore owner UUID is invalid.");
        }
    }

    private void copyConfigTemplates(Path source, Path target) throws IOException {
        if (!Files.isDirectory(source)) {
            return;
        }
        try (Stream<Path> stream = Files.walk(source)) {
            for (Path path : stream.toList()) {
                Path relative = source.relativize(path);
                Path destination = target.resolve(relative.toString().replace(".template", ""));
                if (Files.isDirectory(path)) {
                    Files.createDirectories(destination);
                } else {
                    Files.createDirectories(destination.getParent());
                    Files.copy(path, destination, StandardCopyOption.REPLACE_EXISTING);
                }
            }
        }
    }

    private void copyDirectoryIfExists(Path source, Path target) throws IOException {
        if (!Files.isDirectory(source)) {
            return;
        }
        try (Stream<Path> stream = Files.walk(source)) {
            for (Path path : stream.toList()) {
                Path destination = target.resolve(source.relativize(path));
                if (Files.isDirectory(path)) {
                    Files.createDirectories(destination);
                } else {
                    Files.createDirectories(destination.getParent());
                    Files.copy(path, destination, StandardCopyOption.REPLACE_EXISTING);
                }
            }
        }
    }

    private void copyIfExists(Path source, Path target) throws IOException {
        if (!Files.isRegularFile(source)) {
            return;
        }
        Files.createDirectories(target.getParent());
        Files.copy(source, target, StandardCopyOption.REPLACE_EXISTING);
    }

    private void ensureHeapCapacity(Path target, HeapProfile requestedProfile) throws IOException, ControllerException {
        long runningHeapMiB = 0L;
        for (InstanceDescriptor instance : listInstances()) {
            if (instance.path().equals(target) || !instance.status().hasRunningProcess()) {
                continue;
            }
            runningHeapMiB += heapProfile(loadProperties(instance.path())).maxHeapMiB();
        }
        ensureHeapCapacity(
            target.getFileName().toString(),
            runningHeapMiB,
            requestedProfile.maxHeapMiB(),
            this.layout.maxRunningInstanceHeapMiB()
        );
    }

    static void ensureHeapCapacity(String instanceId, long runningHeapMiB, int requestedHeapMiB, int limitMiB) throws ControllerException {
        if (runningHeapMiB + requestedHeapMiB <= limitMiB) {
            return;
        }
        throw new ControllerException(
            "Cannot start " + instanceId + ": running instance heap " + runningHeapMiB + " MiB + requested " + requestedHeapMiB
                + " MiB exceeds the " + limitMiB + " MiB limit. Stop another instance first."
        );
    }

    private void writeStartScript(Path instance, HeapProfile heapProfile) throws IOException {
        Path start = instance.resolve("start.sh");
        String javaBinary = Path.of(System.getProperty("java.home"), "bin", "java").toString();
        Files.writeString(start, startScript(javaBinary, heapProfile));
        if (!start.toFile().setExecutable(true, false)) {
            this.plugin.getLogger().warning("Could not mark start script executable: " + start);
        }
    }

    static String startScript(String javaBinary, HeapProfile heapProfile) {
        return """
            #!/usr/bin/env bash
            set -euo pipefail
            cd "$(dirname "$0")"
            exec "%s" -Xms%s -Xmx%s -jar server.jar --nogui
            """.formatted(javaBinary, heapProfile.initialHeap(), heapProfile.maxHeap());
    }

    static HeapProfile heapProfile(Properties properties) {
        return "hardcore".equalsIgnoreCase(properties.getProperty("type", "")) ? HeapProfile.HARDCORE : HeapProfile.STANDARD;
    }

    private Optional<InstanceDescriptor> descriptor(Path instance) throws IOException {
        Path metadata = instance.resolve(METADATA_FILE);
        if (!Files.isRegularFile(metadata)) {
            return Optional.empty();
        }
        Properties properties = loadProperties(instance);
        InstanceStatus storedStatus = parseStatus(properties.getProperty("status"));
        RuntimeState runtime = runtimeState(instance, properties);
        InstanceStatus status = status(storedStatus, runtime, timestamp(properties.getProperty(STATUS_CHANGED_AT_PROPERTY)));
        boolean changed = false;
        if (!properties.containsKey(STATUS_CHANGED_AT_PROPERTY)) {
            properties.setProperty(STATUS_CHANGED_AT_PROPERTY, Long.toString(System.currentTimeMillis()));
            changed = true;
        }
        if (status != storedStatus) {
            setStatus(properties, status, false);
            changed = true;
        }
        Optional<Long> storedPid = pid(properties);
        if (runtime.alive() && (storedPid.isEmpty() || storedPid.get() != runtime.pid())) {
            properties.setProperty("pid", Long.toString(runtime.pid()));
            changed = true;
        } else if (!runtime.alive() && properties.containsKey("pid")) {
            properties.remove("pid");
            changed = true;
        }
        if (changed) {
            storeProperties(instance, properties);
        }
        long pid = runtime.alive() ? runtime.pid() : 0L;
        return Optional.of(new InstanceDescriptor(
            properties.getProperty("id", instance.getFileName().toString()),
            properties.getProperty("displayName", instance.getFileName().toString()),
            UUID.fromString(properties.getProperty("ownerUuid", new UUID(0L, 0L).toString())),
            properties.getProperty("templateId", "unknown"),
            splitList(properties.getProperty("pluginIds", "")),
            difficulty(properties.getProperty("difficulty", Difficulty.NORMAL.name())),
            splitList(properties.getProperty("enabledChallengeIds", "")),
            properties.getProperty("host", this.layout.host()),
            Integer.parseInt(properties.getProperty("port", "0")),
            levelSeed(properties.getProperty("levelSeed")),
            status,
            pid,
            runtime.ready(),
            timestamp(properties.getProperty(STATUS_CHANGED_AT_PROPERTY)),
            instance
        ));
    }

    private RuntimeState runtimeState(Path instance, Properties properties) {
        Optional<Long> pid = pid(properties);
        if (pid.isPresent() && isAlive(pid.get())) {
            boolean ready = hasDoneMarker(instance.resolve("logs/latest.log"), timestamp(properties.getProperty(STARTED_AT_PROPERTY)));
            return new RuntimeState(pid.get(), true, ready);
        }
        Optional<Long> discoveredPid = discoverPidByWorkingDirectory(instance);
        if (discoveredPid.isEmpty()) {
            return new RuntimeState(pid.orElse(0L), false, false);
        }
        boolean ready = hasDoneMarker(instance.resolve("logs/latest.log"), timestamp(properties.getProperty(STARTED_AT_PROPERTY)));
        return new RuntimeState(discoveredPid.get(), true, ready);
    }

    private InstanceStatus status(InstanceStatus storedStatus, RuntimeState runtime, long statusChangedAt) {
        if (runtime.alive()) {
            if (storedStatus == InstanceStatus.STOPPING) {
                return InstanceStatus.STOPPING;
            }
            if (storedStatus == InstanceStatus.RESTARTING) {
                return runtime.ready() ? InstanceStatus.ONLINE : InstanceStatus.RESTARTING;
            }
            return runtime.ready() ? InstanceStatus.ONLINE : InstanceStatus.STARTING;
        }
        return switch (storedStatus) {
            case RESTARTING -> isRecent(statusChangedAt, 60_000L) ? InstanceStatus.RESTARTING : InstanceStatus.CRASHED;
            case STARTING, ONLINE -> InstanceStatus.CRASHED;
            case STOPPING -> InstanceStatus.STOPPED;
            case STOPPED, CRASHED -> storedStatus;
        };
    }

    private static boolean isRecent(long timestamp, long maxAgeMillis) {
        return timestamp > 0L && System.currentTimeMillis() - timestamp < maxAgeMillis;
    }

    private static InstanceStatus parseStatus(String rawStatus) {
        if (rawStatus == null || rawStatus.isBlank()) {
            return InstanceStatus.STOPPED;
        }
        try {
            return InstanceStatus.valueOf(rawStatus);
        } catch (IllegalArgumentException exception) {
            return InstanceStatus.STOPPED;
        }
    }

    private static void setStatus(Properties properties, InstanceStatus status, boolean forceTimestamp) {
        String previous = properties.getProperty("status");
        if (forceTimestamp || !status.name().equals(previous)) {
            properties.setProperty(STATUS_CHANGED_AT_PROPERTY, Long.toString(System.currentTimeMillis()));
        }
        properties.setProperty("status", status.name());
    }

    private static long timestamp(String raw) {
        if (raw == null || raw.isBlank()) {
            return 0L;
        }
        try {
            return Long.parseLong(raw);
        } catch (NumberFormatException exception) {
            return 0L;
        }
    }

    private static boolean hasDoneMarker(Path logFile, long statusChangedAt) {
        try {
            if (!Files.isRegularFile(logFile)) {
                return false;
            }
            if (statusChangedAt > 0L && Files.getLastModifiedTime(logFile).toMillis() < statusChangedAt) {
                return false;
            }
            long size = Files.size(logFile);
            int bytesToRead = (int) Math.min(size, READY_MARKER_READ_BYTES);
            try (InputStream input = Files.newInputStream(logFile)) {
                long offset = Math.max(0L, size - bytesToRead);
                long skipped = 0L;
                while (skipped < offset) {
                    long next = input.skip(offset - skipped);
                    if (next <= 0L) {
                        break;
                    }
                    skipped += next;
                }
                return new String(input.readNBytes(bytesToRead), StandardCharsets.UTF_8).contains("Done (");
            }
        } catch (IOException ignored) {
            return false;
        }
    }

    private static Optional<Long> discoverPidByWorkingDirectory(Path instance) {
        Path proc = Path.of("/proc");
        if (!Files.isDirectory(proc)) {
            return Optional.empty();
        }
        Path instanceReal;
        try {
            instanceReal = instance.toRealPath();
        } catch (IOException exception) {
            return Optional.empty();
        }
        try (Stream<Path> stream = Files.list(proc)) {
            for (Path processDir : stream.toList()) {
                String name = processDir.getFileName().toString();
                if (!isNumeric(name)) {
                    continue;
                }
                try {
                    Path cwd = Files.readSymbolicLink(processDir.resolve("cwd"));
                    if (!cwd.isAbsolute()) {
                        continue;
                    }
                    if (cwd.normalize().equals(instanceReal) || Files.isSameFile(cwd, instanceReal)) {
                        return Optional.of(Long.parseLong(name));
                    }
                } catch (IOException | NumberFormatException ignored) {
                    // Processes can exit while /proc is being scanned.
                }
            }
        } catch (IOException ignored) {
            return Optional.empty();
        }
        return Optional.empty();
    }

    private static boolean isNumeric(String value) {
        for (int index = 0; index < value.length(); index++) {
            if (!Character.isDigit(value.charAt(index))) {
                return false;
            }
        }
        return !value.isEmpty();
    }

    private int allocatePort() throws IOException {
        int next = this.layout.instanceStartPort();
        for (InstanceDescriptor instance : listInstances()) {
            next = Math.max(next, instance.port() + 1);
        }
        return next;
    }

    private String uniqueInstanceId(String displayName) throws IOException {
        String base = sanitizeId(displayName);
        if (base.isBlank()) {
            base = "challenge";
        }
        String candidate = base;
        int counter = 2;
        while (Files.exists(instancePath(candidate))) {
            if (!Files.isRegularFile(instancePath(candidate).resolve(METADATA_FILE))) {
                return candidate;
            }
            candidate = base + "-" + counter;
            counter++;
        }
        return candidate;
    }

    private Path templatePath(String templateId) throws ControllerException {
        String safeId = safePathSegment(templateId, "Template-ID");
        Path path = this.layout.root().resolve("templates").resolve(safeId).normalize();
        Path templates = this.layout.root().resolve("templates").normalize();
        if (!path.startsWith(templates)) {
            throw new ControllerException("Invalid Template-ID: " + templateId);
        }
        return path;
    }

    private Path instancePath(String instanceId) {
        String safeId = sanitizeId(instanceId);
        return this.layout.root().resolve("instances").resolve(safeId).normalize();
    }

    private Properties loadRequiredProperties(Path instance) throws IOException, ControllerException {
        if (!Files.isRegularFile(instance.resolve(METADATA_FILE))) {
            throw new ControllerException("Unknown instance: " + instance.getFileName());
        }
        return loadProperties(instance);
    }

    private Properties loadProperties(Path instance) throws IOException {
        Properties properties = new Properties();
        try (InputStream input = Files.newInputStream(instance.resolve(METADATA_FILE))) {
            properties.load(input);
        }
        return properties;
    }

    private void storeProperties(Path instance, Properties properties) throws IOException {
        try (OutputStream output = Files.newOutputStream(instance.resolve(METADATA_FILE))) {
            properties.store(output, "LaChallengeHub instance metadata");
        }
    }

    private void stopForDelete(Path instance) throws IOException, ControllerException {
        Properties properties = loadRequiredProperties(instance);
        Optional<Long> existingPid = pid(properties);
        if (existingPid.isEmpty()) {
            return;
        }
        Optional<ProcessHandle> handle = ProcessHandle.of(existingPid.get());
        if (handle.isEmpty() || !handle.get().isAlive()) {
            return;
        }
        handle.get().destroy();
        if (!waitUntilStopped(existingPid.get(), 15_000L)) {
            throw new ControllerException("Instance is still stopping and was not deleted: " + instance.getFileName());
        }
    }

    private void deleteRecursively(Path path) throws IOException, ControllerException {
        Path instances = this.layout.root().resolve("instances").normalize();
        Path normalized = path.normalize();
        if (!normalized.startsWith(instances)) {
            throw new ControllerException("Refusing to delete outside instances directory: " + path);
        }
        try (Stream<Path> stream = Files.walk(normalized)) {
            for (Path current : stream.sorted(Comparator.reverseOrder()).toList()) {
                Files.deleteIfExists(current);
            }
        }
    }

    private void deleteIfExists(Path path) throws IOException, ControllerException {
        if (!Files.exists(path)) {
            return;
        }
        deleteRecursively(path);
    }

    private static List<String> splitList(String raw) {
        if (raw == null || raw.isBlank()) {
            return List.of();
        }
        List<String> result = new ArrayList<>();
        for (String value : raw.split(",")) {
            String trimmed = value.trim();
            if (!trimmed.isEmpty()) {
                result.add(trimmed);
            }
        }
        return result;
    }

    private static Optional<Long> pid(Properties properties) {
        String rawPid = properties.getProperty("pid");
        if (rawPid == null || rawPid.isBlank()) {
            return Optional.empty();
        }
        try {
            return Optional.of(Long.parseLong(rawPid));
        } catch (NumberFormatException ignored) {
            return Optional.empty();
        }
    }

    private static OptionalLong levelSeed(String rawSeed) {
        if (rawSeed == null || rawSeed.isBlank()) {
            return OptionalLong.empty();
        }
        try {
            return OptionalLong.of(Long.parseLong(rawSeed));
        } catch (NumberFormatException ignored) {
            return OptionalLong.empty();
        }
    }

    private static boolean isAlive(long pid) {
        return ProcessHandle.of(pid).map(ProcessHandle::isAlive).orElse(false);
    }

    private static boolean waitUntilStopped(long pid, long timeoutMillis) {
        long deadline = System.currentTimeMillis() + timeoutMillis;
        while (System.currentTimeMillis() < deadline) {
            if (!isAlive(pid)) {
                return true;
            }
            try {
                Thread.sleep(250L);
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                return false;
            }
        }
        return !isAlive(pid);
    }

    private static Difficulty difficulty(String raw) {
        try {
            return Difficulty.valueOf(raw.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            return Difficulty.NORMAL;
        }
    }

    private static String sanitizeId(String value) {
        return value.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_-]+", "-").replaceAll("(^-|-$)", "");
    }

    private static String safePathSegment(String value, String label) throws ControllerException {
        if (value == null || ".".equals(value) || !value.matches("[A-Za-z0-9._-]+") || value.contains("..")) {
            throw new ControllerException("Invalid " + label + ": " + value);
        }
        return value;
    }

    private static String stripJar(String fileName) {
        return fileName.endsWith(".jar") ? fileName.substring(0, fileName.length() - 4) : fileName;
    }

    private record RuntimeState(long pid, boolean alive, boolean ready) {
    }

    enum HeapProfile {
        STANDARD("512M", "2G", 2_048),
        HARDCORE("2G", "8G", 8_192);

        private final String initialHeap;
        private final String maxHeap;
        private final int maxHeapMiB;

        HeapProfile(String initialHeap, String maxHeap, int maxHeapMiB) {
            this.initialHeap = initialHeap;
            this.maxHeap = maxHeap;
            this.maxHeapMiB = maxHeapMiB;
        }

        String initialHeap() {
            return this.initialHeap;
        }

        String maxHeap() {
            return this.maxHeap;
        }

        int maxHeapMiB() {
            return this.maxHeapMiB;
        }
    }
}
