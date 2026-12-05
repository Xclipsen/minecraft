package io.github.la.challengehub.controller;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.StringReader;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.AtomicMoveNotSupportedException;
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
import java.util.function.Consumer;
import java.util.jar.JarFile;
import java.util.zip.GZIPInputStream;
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
    private static final String ACCESS_VERSION_PROPERTY = "accessVersion";
    private static final String CURRENT_ACCESS_VERSION = "2";
    private static final String HARDCORE_PAUSE_WHEN_EMPTY_SECONDS = "0";
    private static final int READY_MARKER_READ_BYTES = 8 * 1024 * 1024;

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
            for (Path path : stream
                .filter(Files::isDirectory)
                .filter(path -> !path.getFileName().toString().startsWith("."))
                .sorted()
                .toList()) {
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
    public synchronized InstanceDescriptor createInstance(String templateId, List<String> pluginIds, UUID ownerUuid, String ownerName, String displayName, InstanceCreateOptions options)
        throws IOException, ControllerException {
        InstanceCreateOptions requestedOptions = options == null ? InstanceCreateOptions.defaults() : options;
        InstanceMode mode = requestedOptions.mode();
        InstanceCreateOptions createOptions = requestedOptions;
        if (listInstances().size() >= this.layout.maxInstances()) {
            throw new ControllerException("Maximum local instance count reached: " + this.layout.maxInstances());
        }

        Path template = templatePath(templateId);
        if (!Files.isDirectory(template)) {
            throw new ControllerException("Unknown template: " + templateId);
        }
        List<String> effectivePluginIds = effectivePluginIds(mode, pluginIds);
        validatePluginJars(effectivePluginIds);

        String instanceId = uniqueInstanceId(displayName);
        Path instance = instancePath(instanceId);
        Files.createDirectories(instance);
        Files.createDirectories(instance.resolve("plugins"));
        Files.createDirectories(instance.resolve("config"));
        Files.createDirectories(instance.resolve("logs"));

        int port = allocatePort();
        copyTemplate(template, instance, instanceId, port, createOptions);
        preparePluginDirectoryForMode(instance, mode);
        copySelectedPlugins(effectivePluginIds, instance.resolve("plugins"));
        writeChallengePluginConfig(instance, createOptions, ownerUuid);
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
        properties.setProperty("type", mode.typeId());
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
            createOptions.seedSearchResult().netherSeed().ifPresent(seed -> properties.setProperty("netherSeed", Long.toString(seed)));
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
    public synchronized InstanceDescriptor startInstance(String instanceId) throws IOException, ControllerException {
        rejectHardcoreLifecycleDuringTesting(instanceId);
        Path instance = instancePath(instanceId);
        loadRequiredProperties(instance);
        InstanceDescriptor current = descriptor(instance).orElseThrow();
        if (current.status() == InstanceStatus.ONLINE || current.status() == InstanceStatus.STARTING || current.status() == InstanceStatus.RESTARTING) {
            return current;
        }
        if (current.status() == InstanceStatus.STOPPING) {
            throw new ControllerException("A lifecycle operation is already running for " + current.id() + ".");
        }
        return launchInstance(instance, InstanceStatus.STARTING);
    }

    private synchronized InstanceDescriptor launchInstance(Path instance, InstanceStatus launchStatus) throws IOException, ControllerException {
        return launchInstance(instance, launchStatus, true);
    }

    private synchronized InstanceDescriptor launchInstance(Path instance, InstanceStatus launchStatus, boolean refreshPlugins)
        throws IOException, ControllerException {
        Optional<InstanceDescriptor> existing = descriptor(instance);
        if (existing.isPresent() && verifiedProcess(instance, loadRequiredProperties(instance)).isPresent()) {
            return existing.get();
        }

        Properties properties = loadRequiredProperties(instance);
        if (refreshPlugins) {
            refreshInstancePlugins(instance, properties);
        }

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
            if (!existing.get().hasType(ChallengeServerController.HARDCORE_TYPE_ID)) {
                throw new ControllerException("Reserved instance ID 'hardcore' is occupied by type " + existing.get().type() + ".");
            }
            Path instance = instancePath(ChallengeServerController.HARDCORE_INSTANCE_ID);
            Properties properties = loadRequiredProperties(instance);
            properties.setProperty(ACCESS_VERSION_PROPERTY, CURRENT_ACCESS_VERSION);
            storeProperties(instance, properties);
            refreshInstancePlugins(instance, properties);
            return descriptor(instancePath(ChallengeServerController.HARDCORE_INSTANCE_ID)).orElseThrow();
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
        writeHardcorePaperConfig(instance);
        writeHardcoreNetherConfig(instance);
        writeHardcoreChallengePluginConfig(instance, true, ownerUuid);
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
        properties.setProperty("type", ChallengeServerController.HARDCORE_TYPE_ID);
        properties.setProperty(ACCESS_VERSION_PROPERTY, CURRENT_ACCESS_VERSION);
        properties.setProperty("host", this.layout.host());
        properties.setProperty("port", Integer.toString(port));
        properties.setProperty("status", InstanceStatus.STOPPED.name());
        properties.setProperty(STATUS_CHANGED_AT_PROPERTY, Long.toString(System.currentTimeMillis()));
        storeProperties(instance, properties);

        return descriptor(instance)
            .orElseThrow(() -> new ControllerException("Hardcore instance was created, but metadata is missing."));
    }

    @Override
    public synchronized InstanceDescriptor ensureNormalInstance(UUID ownerUuid, String ownerName) throws IOException, ControllerException {
        Path instance = instancePath(ChallengeServerController.NORMAL_INSTANCE_ID);
        Optional<InstanceDescriptor> existing = descriptor(instance);
        if (existing.isPresent()) {
            InstanceDescriptor descriptor = existing.get();
            if (!descriptor.hasType(ChallengeServerController.NORMAL_TYPE_ID)
                && !descriptor.hasType(ChallengeServerController.CHALLENGE_TYPE_ID)) {
                throw new ControllerException("Reserved instance ID 'normal' is occupied by type " + descriptor.type() + ".");
            }
            Properties properties = loadRequiredProperties(instance);
            properties.setProperty("type", ChallengeServerController.NORMAL_TYPE_ID);
            properties.setProperty("displayName", "Normal Survival");
            properties.setProperty("pluginIds", ChallengeServerController.CORE_CHALLENGE_PLUGIN_ID);
            properties.setProperty(ACCESS_VERSION_PROPERTY, CURRENT_ACCESS_VERSION);
            storeProperties(instance, properties);
            preparePluginDirectoryForMode(instance, InstanceMode.CHALLENGE);
            copySelectedPlugins(List.of(ChallengeServerController.CORE_CHALLENGE_PLUGIN_ID), instance.resolve("plugins"));
            writeNormalServerProperties(instance);
            writeNormalChallengePluginConfig(instance, ownerUuid(properties, "normal"));
            ensureNonOpOwnerAccess(instance, properties, "normal");
            return descriptor(instance).orElseThrow();
        }
        if (listInstances().size() >= this.layout.maxInstances()) {
            throw new ControllerException("Maximum local instance count reached: " + this.layout.maxInstances());
        }

        Path template = hardcoreTemplate();
        Files.createDirectories(instance.resolve("plugins"));
        Files.createDirectories(instance.resolve("config"));
        Files.createDirectories(instance.resolve("logs"));
        int port = allocatePort();
        copyTemplate(template, instance, ChallengeServerController.NORMAL_INSTANCE_ID, port, InstanceCreateOptions.defaults());
        preparePluginDirectoryForMode(instance, InstanceMode.CHALLENGE);
        copySelectedPlugins(List.of(ChallengeServerController.CORE_CHALLENGE_PLUGIN_ID), instance.resolve("plugins"));
        writeNormalServerProperties(instance);
        writeNormalChallengePluginConfig(instance, ownerUuid);
        writeNonOpOwnerAccess(instance, ownerUuid, ownerName);
        writeStartScript(instance, HeapProfile.STANDARD);

        Properties properties = new Properties();
        properties.setProperty("id", ChallengeServerController.NORMAL_INSTANCE_ID);
        properties.setProperty("displayName", "Normal Survival");
        properties.setProperty("ownerUuid", ownerUuid.toString());
        properties.setProperty("ownerName", ownerName);
        properties.setProperty("templateId", template.getFileName().toString());
        properties.setProperty("pluginIds", ChallengeServerController.CORE_CHALLENGE_PLUGIN_ID);
        properties.setProperty("difficulty", Difficulty.NORMAL.name());
        properties.setProperty("enabledChallengeIds", "");
        properties.setProperty("type", ChallengeServerController.NORMAL_TYPE_ID);
        properties.setProperty(ACCESS_VERSION_PROPERTY, CURRENT_ACCESS_VERSION);
        properties.setProperty("host", this.layout.host());
        properties.setProperty("port", Integer.toString(port));
        properties.setProperty("status", InstanceStatus.STOPPED.name());
        properties.setProperty(STATUS_CHANGED_AT_PROPERTY, Long.toString(System.currentTimeMillis()));
        storeProperties(instance, properties);
        return descriptor(instance).orElseThrow(() -> new ControllerException("Normal instance metadata is missing."));
    }

    @Override
    public InstanceDescriptor ensurePvpInstance(UUID ownerUuid, String ownerName) throws IOException, ControllerException {
        Optional<InstanceDescriptor> existing = instance(ChallengeServerController.PVP_INSTANCE_ID);
        if (existing.isPresent()) {
            if (!existing.get().hasType(ChallengeServerController.PVP_TYPE_ID)) {
                throw new ControllerException("Reserved instance ID 'pvp' is occupied by type " + existing.get().type() + ".");
            }
            Path instance = instancePath(ChallengeServerController.PVP_INSTANCE_ID);
            Properties properties = loadRequiredProperties(instance);
            properties.setProperty(ACCESS_VERSION_PROPERTY, CURRENT_ACCESS_VERSION);
            storeProperties(instance, properties);
            refreshInstancePlugins(instance, properties);
            return descriptor(instance).orElseThrow();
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
        removeHardcoreRuntimePlugins(instance);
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
        properties.setProperty("type", ChallengeServerController.PVP_TYPE_ID);
        properties.setProperty(ACCESS_VERSION_PROPERTY, CURRENT_ACCESS_VERSION);
        properties.setProperty("host", this.layout.host());
        properties.setProperty("port", Integer.toString(port));
        properties.setProperty("status", InstanceStatus.STOPPED.name());
        properties.setProperty(STATUS_CHANGED_AT_PROPERTY, Long.toString(System.currentTimeMillis()));
        storeProperties(instance, properties);

        return descriptor(instance)
            .orElseThrow(() -> new ControllerException("PvP instance was created, but metadata is missing."));
    }

    void refreshInstancePlugins(Path instance, Properties properties) throws IOException, ControllerException {
        List<String> pluginIds = splitList(properties.getProperty("pluginIds", ""));
        String type = properties.getProperty("type", ChallengeServerController.CHALLENGE_TYPE_ID);
        if (ChallengeServerController.HARDCORE_TYPE_ID.equalsIgnoreCase(type)) {
            installHardcoreChallengePlugin(instance);
            writeHardcoreServerProperties(instance);
            writeHardcorePaperConfig(instance);
            writeHardcoreNetherConfig(instance);
            writeHardcoreChallengePluginConfig(instance, false, ownerUuid(properties, "hardcore"));
            if (ChallengeServerController.HARDCORE_TESTING_INSTANCE_ID.equals(properties.getProperty("id"))
                && Boolean.parseBoolean(properties.getProperty("testing", "false"))) {
                UUID operatorUuid = UUID.fromString(properties.getProperty("testingOperatorUuid", properties.getProperty("ownerUuid")));
                writeOperatorAccess(instance, operatorUuid, properties.getProperty("testingOperatorName", properties.getProperty("ownerName")));
                setHardcoreTestingMode(instance, true);
                installTestingFawe(instance);
            } else if (this.plugin != null && isGlobalHardcoreTesting(this.plugin.getConfig(), properties)) {
                writeOperatorAccess(instance, ownerUuid(properties, "hardcore"), properties.getProperty("ownerName"));
                installTestingFawe(instance);
            } else {
                ensureNonOpOwnerAccess(instance, properties, "hardcore");
            }
            return;
        }
        if (ChallengeServerController.NORMAL_TYPE_ID.equalsIgnoreCase(type)) {
            preparePluginDirectoryForMode(instance, InstanceMode.CHALLENGE);
            copySelectedPlugins(List.of(ChallengeServerController.CORE_CHALLENGE_PLUGIN_ID), instance.resolve("plugins"));
            writeNormalServerProperties(instance);
            writeNormalChallengePluginConfig(instance, ownerUuid(properties, "normal"));
            ensureNonOpOwnerAccess(instance, properties, "normal");
            return;
        }
        if (ChallengeServerController.PVP_TYPE_ID.equalsIgnoreCase(type)) {
            removeChallengePluginFromSpecialInstance(instance);
            removeHardcoreRuntimePlugins(instance);
            copyPvpRuntimePlugins(this.layout.root().resolve("pvp-jars"), instance.resolve("plugins"));
            writePvpServerProperties(instance);
            writePvpBukkitConfig(instance);
            ensureNonOpOwnerAccess(instance, properties, "pvp");
            return;
        }
        if (!ChallengeServerController.CHALLENGE_TYPE_ID.equalsIgnoreCase(type)) {
            throw new ControllerException("Unsupported instance type: " + type);
        }
        List<String> challengePluginIds = effectivePluginIds(InstanceMode.CHALLENGE, pluginIds);
        validatePluginJars(challengePluginIds);
        preparePluginDirectoryForMode(instance, InstanceMode.CHALLENGE);
        copySelectedPlugins(challengePluginIds, instance.resolve("plugins"));
    }

    @Override
    public synchronized InstanceDescriptor stopInstance(String instanceId) throws IOException, ControllerException {
        Path instance = instancePath(instanceId);
        Properties properties = loadRequiredProperties(instance);
        InstanceDescriptor current = descriptor(instance).orElseThrow();
        if (current.status() == InstanceStatus.STOPPING || current.status() == InstanceStatus.STOPPED) {
            return current;
        }
        if (current.status() == InstanceStatus.RESTARTING) {
            throw new ControllerException("A lifecycle operation is already running for " + current.id() + ".");
        }
        Optional<ProcessHandle> existingProcess = verifiedProcess(instance, properties);
        if (existingProcess.isEmpty()) {
            properties.remove("pid");
            setStatus(properties, InstanceStatus.STOPPED, true);
            storeProperties(instance, properties);
            return descriptor(instance).orElseThrow();
        }

        setStatus(properties, InstanceStatus.STOPPING, true);
        storeProperties(instance, properties);
        existingProcess.get().destroy();
        return descriptor(instance).orElseThrow();
    }

    @Override
    public synchronized InstanceDescriptor restartInstance(String instanceId) throws IOException, ControllerException {
        rejectHardcoreLifecycleDuringTesting(instanceId);
        Path instance = instancePath(instanceId);
        Properties properties = loadRequiredProperties(instance);
        InstanceDescriptor current = descriptor(instance).orElseThrow();
        if (current.status() == InstanceStatus.STARTING || current.status() == InstanceStatus.STOPPING || current.status() == InstanceStatus.RESTARTING) {
            throw new ControllerException("A lifecycle operation is already running for " + current.id() + ".");
        }
        Optional<ProcessHandle> existingProcess = verifiedProcess(instance, properties);
        if (existingProcess.isPresent()) {
            properties.setProperty(STARTED_AT_PROPERTY, Long.toString(System.currentTimeMillis()));
            setStatus(properties, InstanceStatus.RESTARTING, true);
            storeProperties(instance, properties);
            existingProcess.get().destroy();
            scheduleRestartAfterStop(instance, existingProcess.get().pid());
            return descriptor(instance).orElseThrow();
        }

        properties.remove("pid");
        return launchInstance(instance, InstanceStatus.RESTARTING);
    }

    @Override
    public synchronized InstanceDescriptor addWhitelistEntry(String instanceId, UUID playerUuid, String playerName) throws IOException, ControllerException {
        Path instance = instancePath(instanceId);
        Properties properties = loadRequiredProperties(instance);

        String safeName = playerName == null ? "" : playerName.trim();
        if (!safeName.matches("[A-Za-z0-9_]{3,16}")) {
            throw new ControllerException("Invalid Minecraft player name: " + playerName);
        }

        List<WhitelistEntry> entries = readWhitelist(instance.resolve("whitelist.json"));
        ensureOwnerEntry(entries, properties);
        entries.removeIf(entry -> entry.uuid().equals(playerUuid) || entry.name().equalsIgnoreCase(safeName));
        entries.add(new WhitelistEntry(playerUuid, safeName));
        writeWhitelist(instance, entries);
        return descriptor(instance).orElseThrow();
    }

    @Override
    public synchronized InstanceDescriptor removeWhitelistEntry(String instanceId, UUID playerUuid) throws IOException, ControllerException {
        Path instance = instancePath(instanceId);
        Properties properties = loadRequiredProperties(instance);
        UUID ownerUuid = ownerUuid(properties, instanceId);
        if (ownerUuid.equals(playerUuid)) {
            throw new ControllerException("The server owner cannot be removed from the whitelist.");
        }
        List<WhitelistEntry> entries = readWhitelist(instance.resolve("whitelist.json"));
        ensureOwnerEntry(entries, properties);
        entries.removeIf(entry -> entry.uuid().equals(playerUuid));
        writeWhitelist(instance, entries);
        return descriptor(instance).orElseThrow();
    }

    @Override
    public synchronized List<WhitelistEntry> listWhitelistEntries(String instanceId) throws IOException, ControllerException {
        Path instance = instancePath(instanceId);
        Properties properties = loadRequiredProperties(instance);
        List<WhitelistEntry> entries = readWhitelist(instance.resolve("whitelist.json"));
        if (ensureOwnerEntry(entries, properties)) {
            writeWhitelist(instance, entries);
        }
        UUID ownerUuid = ownerUuid(properties, instanceId);
        return entries.stream()
            .sorted(Comparator.comparing((WhitelistEntry entry) -> !entry.uuid().equals(ownerUuid)).thenComparing(WhitelistEntry::name, String.CASE_INSENSITIVE_ORDER))
            .toList();
    }

    @Override
    public synchronized boolean canAccess(String instanceId, UUID playerUuid) throws IOException, ControllerException {
        Properties properties = loadRequiredProperties(instancePath(instanceId));
        if (ownerUuid(properties, instanceId).equals(playerUuid)) {
            return true;
        }
        return readWhitelist(instancePath(instanceId).resolve("whitelist.json")).stream()
            .anyMatch(entry -> entry.uuid().equals(playerUuid));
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
    public synchronized InstanceDescriptor resetHardcoreInstance() throws IOException, ControllerException {
        rejectHardcoreLifecycleDuringTesting(ChallengeServerController.HARDCORE_INSTANCE_ID);
        Path instance = instancePath(ChallengeServerController.HARDCORE_INSTANCE_ID);
        Properties properties = loadRequiredProperties(instance);
        if (!ChallengeServerController.HARDCORE_TYPE_ID.equalsIgnoreCase(properties.getProperty("type", ""))) {
            throw new ControllerException("The protected hardcore server is missing.");
        }

        stopForDelete(instance);
        deleteIfExists(instance.resolve("world"));
        deleteIfExists(instance.resolve("world_nether"));
        deleteIfExists(instance.resolve("world_the_end"));
        deleteIfExists(instance.resolve("usercache.json"));
        deleteIfExists(instance.resolve("banned-ips.json"));
        deleteIfExists(instance.resolve("banned-players.json"));
        installHardcoreChallengePlugin(instance);
        writeHardcoreServerProperties(instance);
        writeHardcorePaperConfig(instance);
        writeHardcoreNetherConfig(instance);
        writeHardcoreChallengePluginConfig(instance, true, ownerUuid(properties, "hardcore"));
        ensureNonOpOwnerAccess(instance, properties, "hardcore");

        properties.remove("pid");
        setStatus(properties, InstanceStatus.STOPPED, true);
        properties.setProperty("lastResetAt", Long.toString(System.currentTimeMillis()));
        storeProperties(instance, properties);
        return descriptor(instance).orElseThrow();
    }

    @Override
    public synchronized InstanceDescriptor startHardcoreTesting(
        UUID operatorUuid,
        String operatorName,
        Consumer<TestingCopyProgress> progressListener
    ) throws IOException, ControllerException {
        Path hardcore = instancePath(ChallengeServerController.HARDCORE_INSTANCE_ID);
        Path testing = instancePath(ChallengeServerController.HARDCORE_TESTING_INSTANCE_ID);
        Path staging = instancePath(".hardcore-testing-staging");
        Properties hardcoreProperties = loadRequiredProperties(hardcore);
        if (!ChallengeServerController.HARDCORE_TYPE_ID.equalsIgnoreCase(hardcoreProperties.getProperty("type", ""))) {
            throw new ControllerException("The protected hardcore server is missing.");
        }
        if (Files.exists(testing)) {
            throw new ControllerException("A hardcore testing session already exists.");
        }
        cleanupStagingDirectory(staging);
        try {
            long startedAt = System.currentTimeMillis();
            progressListener.accept(new TestingCopyProgress(TestingCopyProgress.Phase.SCANNING, 0L, 0L, startedAt));
            long totalBytes = snapshotSize(hardcore);
            ensureSnapshotCapacity(testing, totalBytes);
            stopForSnapshot(hardcore);
            int testingPort = allocatePort();
            prepareHardcoreTestingCopy(hardcore, staging, testingPort, operatorUuid, operatorName, totalBytes, startedAt, progressListener);
            moveDirectory(staging, testing);
            progressListener.accept(new TestingCopyProgress(TestingCopyProgress.Phase.STARTING, totalBytes, totalBytes, startedAt));
            return launchInstance(testing, InstanceStatus.STARTING);
        } catch (IOException | ControllerException | RuntimeException | LinkageError exception) {
            cleanupFailedTestingInstance(staging);
            cleanupFailedTestingInstance(testing);
            restartHardcoreAfterTestingFailure(hardcore, exception);
            throw exception;
        }
    }

    void prepareHardcoreTestingCopy(Path hardcore, Path testing, int testingPort, UUID operatorUuid, String operatorName)
        throws IOException, ControllerException {
        long startedAt = System.currentTimeMillis();
        long totalBytes = snapshotSize(hardcore);
        prepareHardcoreTestingCopy(hardcore, testing, testingPort, operatorUuid, operatorName, totalBytes, startedAt, progress -> {});
    }

    void prepareHardcoreTestingCopy(
        Path hardcore,
        Path testing,
        int testingPort,
        UUID operatorUuid,
        String operatorName,
        long totalBytes,
        long startedAt,
        Consumer<TestingCopyProgress> progressListener
    ) throws IOException, ControllerException {
        if (Files.exists(testing)) {
            throw new ControllerException("A hardcore testing session already exists.");
        }
        copySnapshot(hardcore, testing, totalBytes, startedAt, progressListener);
        Files.createDirectories(testing.resolve("logs"));

        Properties testingProperties = loadRequiredProperties(testing);
        testingProperties.setProperty("id", ChallengeServerController.HARDCORE_TESTING_INSTANCE_ID);
        testingProperties.setProperty("displayName", "Hardcore Testing");
        testingProperties.setProperty("host", this.layout.host());
        testingProperties.setProperty("port", Integer.toString(testingPort));
        testingProperties.setProperty("testing", "true");
        testingProperties.setProperty("testingOperatorUuid", operatorUuid.toString());
        testingProperties.setProperty("testingOperatorName", safeOwnerName(operatorName));
        testingProperties.remove("pid");
        testingProperties.remove(STARTED_AT_PROPERTY);
        setStatus(testingProperties, InstanceStatus.STOPPED, true);
        storeProperties(testing, testingProperties);

        updateServerAddress(testing, testingPort);
        writeOwnerAccess(testing, operatorUuid, operatorName);
        setHardcoreTestingMode(testing, true);
        installTestingFawe(testing);
    }

    static boolean isGlobalHardcoreTesting(ConfigurationSection config, Properties properties) {
        return config.getBoolean("testing.enabled", false)
            && ChallengeServerController.HARDCORE_TYPE_ID.equalsIgnoreCase(properties.getProperty("type", ""))
            && config.getStringList("testing.allowed-player-uuids").stream()
                .anyMatch(uuid -> uuid.equalsIgnoreCase(properties.getProperty("ownerUuid", "")));
    }

    private void installTestingFawe(Path testing) throws IOException, ControllerException {
        Path lobbyPlugins = this.layout.root().resolve("servers").resolve("lobby").resolve("plugins");
        if (!Files.isDirectory(lobbyPlugins)) {
            throw new ControllerException("Lobby plugin directory is missing; FAWE cannot be installed for testing.");
        }
        List<Path> candidates;
        try (Stream<Path> files = Files.list(lobbyPlugins)) {
            candidates = files
                .filter(Files::isRegularFile)
                .filter(path -> path.getFileName().toString().toLowerCase(Locale.ROOT).contains("fastasyncworldedit"))
                .filter(path -> path.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".jar"))
                .toList();
        }
        if (candidates.size() != 1) {
            throw new ControllerException("Expected exactly one FAWE jar in " + lobbyPlugins + ", found " + candidates.size() + ".");
        }
        Path testingPlugins = testing.resolve("plugins");
        Files.createDirectories(testingPlugins);
        try (Stream<Path> files = Files.list(testingPlugins)) {
            for (Path file : files
                .filter(Files::isRegularFile)
                .filter(path -> path.getFileName().toString().toLowerCase(Locale.ROOT).contains("fastasyncworldedit"))
                .toList()) {
                Files.delete(file);
            }
        }
        Path fawe = candidates.get(0);
        Files.copy(fawe, testingPlugins.resolve(fawe.getFileName()), StandardCopyOption.REPLACE_EXISTING);
    }

    @Override
    public synchronized InstanceDescriptor stopHardcoreTesting() throws IOException, ControllerException {
        Path testing = instancePath(ChallengeServerController.HARDCORE_TESTING_INSTANCE_ID);
        Path hardcore = instancePath(ChallengeServerController.HARDCORE_INSTANCE_ID);
        cleanupStagingDirectory(instancePath(".hardcore-testing-staging"));
        if (Files.exists(testing)) {
            stopForSnapshot(testing);
        }
        Properties hardcoreProperties = loadRequiredProperties(hardcore);
        hardcoreProperties.remove("pid");
        setStatus(hardcoreProperties, InstanceStatus.STOPPED, true);
        storeProperties(hardcore, hardcoreProperties);
        return launchInstance(hardcore, InstanceStatus.STARTING, false);
    }

    @Override
    public synchronized void finishHardcoreTesting() throws IOException, ControllerException {
        Path testing = instancePath(ChallengeServerController.HARDCORE_TESTING_INSTANCE_ID);
        if (!Files.exists(testing)) {
            return;
        }
        InstanceDescriptor hardcore = descriptor(instancePath(ChallengeServerController.HARDCORE_INSTANCE_ID))
            .orElseThrow(() -> new ControllerException("Hardcore is missing; the testing copy was retained."));
        if (!hardcore.ready()) {
            throw new ControllerException("Hardcore is not ready; the testing copy was retained.");
        }
        if (verifiedProcess(testing, loadRequiredProperties(testing)).isPresent()) {
            throw new ControllerException("Testing is still running and cannot be discarded.");
        }
        deleteRecursively(testing);
    }

    private void stopForSnapshot(Path instance) throws IOException, ControllerException {
        stopAndWait(instance, 60_000L);
        Properties properties = loadRequiredProperties(instance);
        if (verifiedProcess(instance, properties).isPresent()) {
            throw new ControllerException("Instance is still running and cannot be snapshotted: " + instance.getFileName());
        }
        properties.remove("pid");
        setStatus(properties, InstanceStatus.STOPPED, true);
        storeProperties(instance, properties);
    }

    private void updateServerAddress(Path instance, int port) throws IOException {
        Path serverPropertiesPath = instance.resolve("server.properties");
        Properties serverProperties = new Properties();
        try (InputStream input = Files.newInputStream(serverPropertiesPath)) {
            serverProperties.load(input);
        }
        serverProperties.setProperty("server-ip", this.layout.host());
        serverProperties.setProperty("server-port", Integer.toString(port));
        try (OutputStream output = Files.newOutputStream(serverPropertiesPath)) {
            serverProperties.store(output, "Minecraft server properties");
        }
    }

    private void setHardcoreTestingMode(Path instance, boolean enabled) throws IOException, ControllerException {
        Path configPath = instance.resolve("plugins").resolve("Hardcore").resolve("config.yml");
        YamlConfiguration config = YamlConfiguration.loadConfiguration(configPath.toFile());
        config.set("testing.enabled", enabled);
        config.save(configPath.toFile());
    }

    private void cleanupFailedTestingInstance(Path testing) {
        try {
            if (Files.exists(testing)) {
                if (Files.isRegularFile(testing.resolve(METADATA_FILE))) {
                    stopForDelete(testing);
                }
                deleteRecursively(testing);
            }
        } catch (IOException | ControllerException cleanupException) {
            this.plugin.getLogger().warning("Could not clean up failed hardcore testing instance: " + cleanupException.getMessage());
        }
    }

    private void restartHardcoreAfterTestingFailure(Path hardcore, Throwable originalFailure) {
        try {
            launchInstance(hardcore, InstanceStatus.STARTING, false);
        } catch (IOException | ControllerException restartException) {
            originalFailure.addSuppressed(restartException);
            this.plugin.getLogger().severe("Could not restart hardcore after testing failed: " + restartException.getMessage());
        }
    }

    private void rejectHardcoreLifecycleDuringTesting(String instanceId) throws ControllerException {
        if (ChallengeServerController.HARDCORE_INSTANCE_ID.equalsIgnoreCase(sanitizeId(instanceId))
            && Files.exists(instancePath(ChallengeServerController.HARDCORE_TESTING_INSTANCE_ID))) {
            throw new ControllerException("Hardcore cannot be started, restarted, or reset while testing is active.");
        }
    }

    @Override
    public synchronized boolean deleteInstance(String instanceId) throws IOException, ControllerException {
        String canonicalId = sanitizeId(instanceId);
        if (canonicalId.isBlank()) {
            throw new ControllerException("Invalid instance ID.");
        }
        if (ChallengeServerController.HARDCORE_INSTANCE_ID.equalsIgnoreCase(canonicalId)) {
            throw new ControllerException("The hardcore server is protected. Use reset instead.");
        }
        if (ChallengeServerController.NORMAL_INSTANCE_ID.equalsIgnoreCase(canonicalId)) {
            throw new ControllerException("The normal survival server is protected.");
        }
        if (ChallengeServerController.PVP_INSTANCE_ID.equalsIgnoreCase(canonicalId)) {
            throw new ControllerException("The PvP practice server is protected.");
        }
        if (ChallengeServerController.HARDCORE_TESTING_INSTANCE_ID.equalsIgnoreCase(canonicalId)) {
            throw new ControllerException("The temporary hardcore testing server is protected.");
        }
        Path instance = instancePath(canonicalId);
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
        Path preferred = this.layout.root().resolve("templates").resolve("challenge-paper-26.3").normalize();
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
        deleteIfExists(instance.resolve("plugins").resolve(ChallengeServerController.HARDCORE_PLUGIN_JAR));
        deleteIfExists(instance.resolve("plugins").resolve("LaChallengePlugin"));
        deleteIfExists(instance.resolve("plugins").resolve("Hardcore"));
    }

    private void preparePluginDirectoryForMode(Path instance, InstanceMode mode) throws IOException, ControllerException {
        Path plugins = instance.resolve("plugins");
        Files.createDirectories(plugins);
        removeHardcoreRuntimePlugins(instance);
    }

    private void installHardcoreChallengePlugin(Path instance) throws IOException, ControllerException {
        migrateHardcoreDataDirectory(instance);
        preparePluginDirectoryForMode(instance, InstanceMode.CHALLENGE);
        Files.deleteIfExists(instance.resolve("plugins").resolve(ChallengeServerController.CORE_CHALLENGE_PLUGIN_ID + ".jar"));
        copyHardcoreRuntimePlugins(this.layout.root().resolve("hardcore-jars"), instance.resolve("plugins"));
        writeHardcoreChunkPreloaderConfig(instance);
        writeHardcoreChunkPreloaderPermissions(instance);
    }

    private void migrateHardcoreDataDirectory(Path instance) throws IOException {
        Path legacy = instance.resolve("plugins").resolve("LaChallengePlugin");
        Path target = instance.resolve("plugins").resolve("Hardcore");
        if (Files.isDirectory(legacy) && !Files.exists(target)) {
            Files.move(legacy, target);
        }
    }

    private void removeHardcoreRuntimePlugins(Path instance) throws IOException {
        Files.deleteIfExists(instance.resolve("plugins").resolve(ChallengeServerController.HARDCORE_LOD_RUNTIME_JAR));
        Files.deleteIfExists(instance.resolve("plugins").resolve(ChallengeServerController.HARDCORE_CHUNK_PRELOADER_RUNTIME_JAR));
        Files.deleteIfExists(instance.resolve("plugins").resolve(ChallengeServerController.HARDCORE_XP_CLUMPS_RUNTIME_JAR));
    }

    private void writeHardcoreChunkPreloaderConfig(Path instance) throws IOException {
        Path config = instance.resolve("plugins").resolve("Chunky").resolve("config.yml");
        if (Files.isRegularFile(config)) {
            return;
        }
        Files.createDirectories(config.getParent());
        Files.writeString(config, """
            version: 2
            language: en
            continue-on-restart: true
            force-load-existing-chunks: false
            silent: false
            update-interval: 1
            """);
    }

    private void writeHardcoreChunkPreloaderPermissions(Path instance) throws IOException {
        Files.writeString(instance.resolve("permissions.yml"), """
            hardcore.chunk-preloader:
              description: Use all Chunky commands on the whitelisted Hardcore server.
              default: true
              children:
                chunky.chunky: true
            """);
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
        serverProperties.setProperty("white-list", "false");
        serverProperties.setProperty("enforce-whitelist", "false");
        serverProperties.setProperty("view-distance", "32");
        serverProperties.setProperty("simulation-distance", "12");
        serverProperties.setProperty("pause-when-empty-seconds", HARDCORE_PAUSE_WHEN_EMPTY_SECONDS);
        serverProperties.remove("level-seed");
        try (OutputStream output = Files.newOutputStream(propertiesPath)) {
            serverProperties.store(output, "Hardcore server properties");
        }
    }

    private void writeHardcorePaperConfig(Path instance) throws IOException {
        Path configPath = instance.resolve("config").resolve("paper-global.yml");
        YamlConfiguration config = new YamlConfiguration();
        if (Files.isRegularFile(configPath)) {
            try {
                config.load(configPath.toFile());
            } catch (InvalidConfigurationException exception) {
                throw new IOException("Could not parse Hardcore paper-global.yml", exception);
            }
        }
        config.set("unsupported-settings.update-equipment-on-player-actions", false);
        try {
            config.save(configPath.toFile());
        } catch (IOException exception) {
            throw new IOException("Could not write Hardcore Paper config", exception);
        }
    }

    private void writeNormalServerProperties(Path instance) throws IOException {
        Path propertiesPath = instance.resolve("server.properties");
        Properties serverProperties = new Properties();
        if (Files.isRegularFile(propertiesPath)) {
            try (InputStream input = Files.newInputStream(propertiesPath)) {
                serverProperties.load(input);
            }
        }
        serverProperties.setProperty("motd", "Normal Survival");
        serverProperties.setProperty("server-ip", this.layout.host());
        serverProperties.setProperty("hardcore", "false");
        serverProperties.setProperty("difficulty", "normal");
        serverProperties.setProperty("gamemode", "survival");
        serverProperties.setProperty("force-gamemode", "false");
        serverProperties.setProperty("white-list", "false");
        serverProperties.setProperty("enforce-whitelist", "false");
        serverProperties.setProperty("online-mode", "false");
        try (OutputStream output = Files.newOutputStream(propertiesPath)) {
            serverProperties.store(output, "Normal survival server properties");
        }
    }

    private void writeHardcoreNetherConfig(Path instance) throws IOException {
        Path configPath = instance.resolve("world/dimensions/minecraft/the_nether/paper-world.yml");
        Files.createDirectories(configPath.getParent());
        YamlConfiguration config = new YamlConfiguration();
        if (Files.isRegularFile(configPath)) {
            try {
                config.load(configPath.toFile());
            } catch (InvalidConfigurationException exception) {
                throw new IOException("Could not parse Hardcore Nether paper-world.yml", exception);
            }
        }
        config.set("entities.spawning.spawn-limits.monster", 70);
        try {
            config.save(configPath.toFile());
        } catch (IOException exception) {
            throw new IOException("Could not write Hardcore Nether Paper config", exception);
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

    static void copyHardcoreRuntimePlugins(Path pluginDirectory, Path targetPlugins) throws IOException, ControllerException {
        Path pluginDir = pluginDirectory.normalize();
        List<Path> jars = List.of(
            requiredHardcoreRuntimeJar(pluginDir, ChallengeServerController.HARDCORE_PLUGIN_JAR, "plugin"),
            requiredHardcoreRuntimeJar(pluginDir, ChallengeServerController.HARDCORE_LOD_RUNTIME_JAR, "LOD Server Support"),
            requiredHardcoreRuntimeJar(pluginDir, ChallengeServerController.HARDCORE_CHUNK_PRELOADER_RUNTIME_JAR, "Chunky"),
            requiredHardcoreRuntimeJar(pluginDir, ChallengeServerController.HARDCORE_XP_CLUMPS_RUNTIME_JAR, "PVP Clumps")
        );
        Files.createDirectories(targetPlugins);
        for (Path jar : jars) {
            Files.copy(jar, targetPlugins.resolve(jar.getFileName()), StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private static Path requiredHardcoreRuntimeJar(Path pluginDir, String fileName, String label) throws ControllerException {
        Path jar = pluginDir.resolve(fileName).normalize();
        if (!jar.startsWith(pluginDir) || !Files.isRegularFile(jar)) {
            throw new ControllerException(
                "Hardcore " + label + " runtime jar is missing: " + jar +
                    ". Supply it separately in hardcore-jars; it is not downloaded by installLocalNetworkPlugins."
            );
        }
        return jar;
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
        serverProperties.setProperty("white-list", "false");
        serverProperties.setProperty("enforce-whitelist", "false");
        if (options.levelSeed().isPresent()) {
            serverProperties.setProperty("level-seed", Long.toString(options.levelSeed().getAsLong()));
        } else {
            serverProperties.remove("level-seed");
        }
        StringWriter writer = new StringWriter();
        serverProperties.store(writer, "Minecraft server properties");
        return writer.toString();
    }

    private void writeChallengePluginConfig(Path instance, InstanceCreateOptions options, UUID ownerUuid) throws IOException, ControllerException {
        Path challengeJar = instance.resolve("plugins").resolve(ChallengeServerController.CORE_CHALLENGE_PLUGIN_ID + ".jar");
        YamlConfiguration config = loadChallengeDefaultConfig(challengeJar);
        config.set("commands.settings-locked", false);
        config.set("management.owner-uuid", ownerUuid.toString());
        config.set("management.timer-read-only", false);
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

        var seedResult = options.seedSearchResult();
        boolean artificialLava = options.seedSearchCriteria() != null && options.seedSearchCriteria().lavaPool();
        boolean independentNether = seedResult != null && seedResult.netherSeed().isPresent();
        config.set("mcsr-seed.enabled", artificialLava || independentNether);
        config.set("mcsr-seed.nether.enabled", independentNether);
        config.set("mcsr-seed.nether.seed", independentNether ? seedResult.netherSeed().getAsLong() : null);
        config.set("mcsr-seed.nether.world-name", "mcsr_nether");
        config.set("mcsr-seed.artificial-lava.enabled", artificialLava);
        config.set("mcsr-seed.artificial-lava.pool-count", 3);
        if (artificialLava && seedResult != null) {
            var anchor = seedResult.matches().stream()
                .filter(match -> "artificial_lava".equals(match.feature()))
                .findFirst()
                .or(() -> seedResult.matches().stream().filter(match -> "spawn".equals(match.feature())).findFirst());
            config.set("mcsr-seed.artificial-lava.anchor-x", anchor.map(match -> match.x()).orElse(0));
            config.set("mcsr-seed.artificial-lava.anchor-z", anchor.map(match -> match.z()).orElse(0));
        }

        Path configPath = instance.resolve("plugins").resolve("LaChallengePlugin").resolve("config.yml");
        Files.createDirectories(configPath.getParent());
        config.save(configPath.toFile());
    }

    private void writeHardcoreChallengePluginConfig(Path instance, boolean freshRun, UUID ownerUuid) throws IOException, ControllerException {
        Path challengeJar = instance.resolve("plugins").resolve(ChallengeServerController.HARDCORE_PLUGIN_JAR);
        YamlConfiguration config = loadChallengeDefaultConfig(challengeJar);
        Path configPath = instance.resolve("plugins").resolve("Hardcore").resolve("config.yml");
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
        config.set("management.owner-uuid", ownerUuid.toString());
        config.set("management.timer-read-only", false);
        config.set("death.spectator-on-lethal-damage", false);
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

    private void writeNormalChallengePluginConfig(Path instance, UUID ownerUuid) throws IOException, ControllerException {
        Path challengeJar = instance.resolve("plugins").resolve(ChallengeServerController.CORE_CHALLENGE_PLUGIN_ID + ".jar");
        YamlConfiguration config = loadChallengeDefaultConfig(challengeJar);
        Path configPath = instance.resolve("plugins").resolve("LaChallengePlugin").resolve("config.yml");
        if (Files.isRegularFile(configPath)) {
            try {
                config.load(configPath.toFile());
            } catch (InvalidConfigurationException exception) {
                throw new ControllerException("Normal survival config.yml is invalid: " + exception.getMessage());
            }
        }
        config.set("timer.running", true);
        config.set("timer.display.style", "blue");
        config.set("timer.display.show-day-count", true);
        config.set("commands.settings-locked", true);
        config.set("management.owner-uuid", ownerUuid.toString());
        config.set("management.timer-read-only", true);
        config.set("presence-freeze.enabled", true);
        config.set("presence-freeze.freeze-server-ticks", true);
        config.set("death.spectator-on-lethal-damage", false);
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

    private List<String> effectivePluginIds(InstanceMode mode, List<String> pluginIds) {
        Set<String> effective = new LinkedHashSet<>();
        effective.add(ChallengeServerController.CORE_CHALLENGE_PLUGIN_ID);
        if (pluginIds != null) {
            effective.addAll(pluginIds);
        }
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
        writeOperatorAccess(instance, ownerUuid, ownerName);
        writeWhitelist(instance, List.of(new WhitelistEntry(ownerUuid, safeOwnerName(ownerName))));
    }

    private void writeOperatorAccess(Path instance, UUID ownerUuid, String ownerName) throws IOException {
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
    }

    private void writeHardcoreAccess(Path instance, UUID ownerUuid, String ownerName) throws IOException {
        writeNonOpOwnerAccess(instance, ownerUuid, ownerName);
    }

    private void writeNonOpOwnerAccess(Path instance, UUID ownerUuid, String ownerName) throws IOException {
        String safeName = ownerName == null || ownerName.isBlank() ? "Owner" : ownerName.replaceAll("[^A-Za-z0-9_]", "");
        Files.writeString(instance.resolve("ops.json"), "[]\n");
        writeWhitelist(instance, List.of(new WhitelistEntry(ownerUuid, safeName)));
    }

    private static List<WhitelistEntry> readWhitelist(Path whitelistPath) throws IOException, ControllerException {
        if (!Files.isRegularFile(whitelistPath)) {
            return new ArrayList<>();
        }
        String content = Files.readString(whitelistPath).trim();
        if (content.isEmpty() || content.equals("[]")) {
            return new ArrayList<>();
        }

        try {
            JsonElement root = JsonParser.parseString(content);
            if (!root.isJsonArray()) {
                throw new IllegalArgumentException("root is not an array");
            }
            List<WhitelistEntry> entries = new ArrayList<>();
            Set<UUID> seenUuids = new LinkedHashSet<>();
            Set<String> seenNames = new LinkedHashSet<>();
            for (JsonElement element : root.getAsJsonArray()) {
                if (!element.isJsonObject()) {
                    throw new IllegalArgumentException("entry is not an object");
                }
                JsonObject object = element.getAsJsonObject();
                UUID uuid = UUID.fromString(object.get("uuid").getAsString());
                String name = object.get("name").getAsString();
                if (!name.matches("[A-Za-z0-9_]{3,16}")) {
                    throw new IllegalArgumentException("invalid player name");
                }
                if (!seenUuids.add(uuid) || !seenNames.add(name.toLowerCase(Locale.ROOT))) {
                    throw new IllegalArgumentException("duplicate entry");
                }
                entries.add(new WhitelistEntry(uuid, name));
            }
            return entries;
        } catch (RuntimeException exception) {
            throw new ControllerException("Could not parse whitelist: " + whitelistPath + " (" + exception.getMessage() + ")");
        }
    }

    private static void writeWhitelist(Path instance, List<WhitelistEntry> entries) throws IOException {
        JsonArray root = new JsonArray();
        for (WhitelistEntry entry : entries) {
            JsonObject object = new JsonObject();
            object.addProperty("uuid", entry.uuid().toString());
            object.addProperty("name", entry.name());
            root.add(object);
        }
        Path target = instance.resolve("whitelist.json");
        Path temporary = instance.resolve("whitelist.json.tmp");
        Files.writeString(temporary, root + "\n");
        try {
            Files.move(temporary, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (AtomicMoveNotSupportedException exception) {
            Files.move(temporary, target, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private void writePvpAccess(Path instance, UUID ownerUuid, String ownerName) throws IOException {
        writeNonOpOwnerAccess(instance, ownerUuid, ownerName);
    }

    private void writeHardcoreAccess(Path instance, Properties properties) throws IOException, ControllerException {
        ensureNonOpOwnerAccess(instance, properties, "hardcore");
    }

    private void ensureNonOpOwnerAccess(Path instance, Properties properties, String label) throws IOException, ControllerException {
        Files.writeString(instance.resolve("ops.json"), "[]\n");
        List<WhitelistEntry> entries = readWhitelist(instance.resolve("whitelist.json"));
        if (ensureOwnerEntry(entries, properties)) {
            writeWhitelist(instance, entries);
        }
    }

    private static boolean ensureOwnerEntry(List<WhitelistEntry> entries, Properties properties) throws ControllerException {
        UUID ownerUuid = ownerUuid(properties, properties.getProperty("id", "instance"));
        String ownerName = safeOwnerName(properties.getProperty("ownerName"));
        WhitelistEntry existing = entries.stream().filter(entry -> entry.uuid().equals(ownerUuid)).findFirst().orElse(null);
        if (existing != null && existing.name().equals(ownerName)) {
            return false;
        }
        entries.removeIf(entry -> entry.uuid().equals(ownerUuid) || entry.name().equalsIgnoreCase(ownerName));
        entries.add(new WhitelistEntry(ownerUuid, ownerName));
        return true;
    }

    private static UUID ownerUuid(Properties properties, String label) throws ControllerException {
        try {
            return UUID.fromString(properties.getProperty("ownerUuid"));
        } catch (IllegalArgumentException | NullPointerException exception) {
            throw new ControllerException("The " + label + " owner UUID is invalid.");
        }
    }

    private static String safeOwnerName(String ownerName) {
        String safeName = ownerName == null ? "" : ownerName.replaceAll("[^A-Za-z0-9_]", "");
        return safeName.matches("[A-Za-z0-9_]{3,16}") ? safeName : "Owner";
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

    private long snapshotSize(Path source) throws IOException, ControllerException {
        long total = 0L;
        try (Stream<Path> paths = Files.walk(source)) {
            var iterator = paths.iterator();
            while (iterator.hasNext()) {
                Path path = iterator.next();
                if (skipSnapshotPath(source, path)) {
                    continue;
                }
                if (Files.isSymbolicLink(path)) {
                    throw new ControllerException("Hardcore contains a symbolic link and cannot be snapshotted safely: " + source.relativize(path));
                }
                if (Files.isRegularFile(path)) {
                    total = Math.addExact(total, Files.size(path));
                }
            }
        } catch (ArithmeticException exception) {
            throw new ControllerException("Hardcore snapshot size exceeds supported limits.");
        }
        return total;
    }

    private void ensureSnapshotCapacity(Path testing, long totalBytes) throws IOException, ControllerException {
        Path instances = testing.getParent();
        Files.createDirectories(instances);
        long safetyMargin = Math.max(2L * 1024L * 1024L * 1024L, totalBytes / 10L);
        long required;
        try {
            required = Math.addExact(totalBytes, safetyMargin);
        } catch (ArithmeticException exception) {
            throw new ControllerException("Hardcore snapshot size exceeds supported limits.");
        }
        long available = Files.getFileStore(instances).getUsableSpace();
        if (available < required) {
            throw new ControllerException(
                "Not enough disk space for testing: need " + required + " bytes including safety margin, available " + available + "."
            );
        }
    }

    private void copySnapshot(
        Path source,
        Path target,
        long totalBytes,
        long startedAt,
        Consumer<TestingCopyProgress> progressListener
    ) throws IOException, ControllerException {
        long copied = 0L;
        try (Stream<Path> paths = Files.walk(source)) {
            var iterator = paths.iterator();
            while (iterator.hasNext()) {
                Path path = iterator.next();
                if (skipSnapshotPath(source, path)) {
                    continue;
                }
                if (Files.isSymbolicLink(path)) {
                    throw new ControllerException("Hardcore contains a symbolic link and cannot be copied safely: " + source.relativize(path));
                }
                Path destination = target.resolve(source.relativize(path));
                if (Files.isDirectory(path)) {
                    Files.createDirectories(destination);
                    continue;
                }
                Files.createDirectories(destination.getParent());
                Files.copy(path, destination, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.COPY_ATTRIBUTES);
                copied = Math.addExact(copied, Files.size(path));
                progressListener.accept(new TestingCopyProgress(TestingCopyProgress.Phase.COPYING, copied, totalBytes, startedAt));
            }
        } catch (ArithmeticException exception) {
            throw new ControllerException("Hardcore snapshot progress exceeds supported limits.");
        }
    }

    private static boolean skipSnapshotPath(Path source, Path path) {
        Path relative = source.relativize(path);
        return relative.getNameCount() > 0 && "logs".equals(relative.getName(0).toString());
    }

    private void cleanupStagingDirectory(Path staging) throws IOException, ControllerException {
        if (Files.exists(staging)) {
            deleteRecursively(staging);
        }
    }

    private static void moveDirectory(Path source, Path target) throws IOException {
        try {
            Files.move(source, target, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException exception) {
            Files.move(source, target);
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
            exec "%s" -Dterminal.jline=false -Dterminal.ansi=false -Xms%s -Xmx%s -jar server.jar --nogui
            """.formatted(javaBinary, heapProfile.initialHeap(), heapProfile.maxHeap());
    }

    static HeapProfile heapProfile(Properties properties) {
        return ChallengeServerController.HARDCORE_TYPE_ID.equalsIgnoreCase(properties.getProperty("type", "")) ? HeapProfile.HARDCORE : HeapProfile.STANDARD;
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
            properties.getProperty("type", ChallengeServerController.CHALLENGE_TYPE_ID),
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
        if (pid.isPresent() && processBelongsToInstance(pid.get(), instance)) {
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

    public static boolean hasDoneMarker(Path logFile, long startedAt) {
        Path logDirectory = logFile.getParent();
        if (logDirectory == null || !Files.isDirectory(logDirectory)) {
            return false;
        }
        try {
            try (Stream<Path> logs = Files.list(logDirectory)) {
                return logs
                    .filter(Files::isRegularFile)
                    .filter(path -> path.equals(logFile) || path.getFileName().toString().endsWith(".log.gz"))
                    .anyMatch(path -> hasDoneMarkerInFile(path, startedAt));
            }
        } catch (IOException ignored) {
            return false;
        }
    }

    private static boolean hasDoneMarkerInFile(Path logFile, long startedAt) {
        try {
            if (startedAt > 0L && Files.getLastModifiedTime(logFile).toMillis() < startedAt) {
                return false;
            }
            try (InputStream fileInput = Files.newInputStream(logFile);
                 InputStream input = logFile.getFileName().toString().endsWith(".gz")
                ? new GZIPInputStream(fileInput)
                : fileInput) {
                return new String(input.readNBytes(READY_MARKER_READ_BYTES), StandardCharsets.UTF_8).contains("Done (");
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

    private static Optional<ProcessHandle> verifiedProcess(Path instance, Properties properties) {
        Optional<Long> storedPid = pid(properties);
        if (storedPid.isPresent() && processBelongsToInstance(storedPid.get(), instance)) {
            return ProcessHandle.of(storedPid.get()).filter(ProcessHandle::isAlive);
        }
        return discoverPidByWorkingDirectory(instance)
            .flatMap(ProcessHandle::of)
            .filter(ProcessHandle::isAlive);
    }

    private static boolean processBelongsToInstance(long processId, Path instance) {
        Optional<ProcessHandle> handle = ProcessHandle.of(processId);
        if (handle.isEmpty() || !handle.get().isAlive()) {
            return false;
        }
        try {
            Path cwd = Files.readSymbolicLink(Path.of("/proc", Long.toString(processId), "cwd"));
            return cwd.isAbsolute() && Files.isSameFile(cwd, instance.toRealPath());
        } catch (IOException exception) {
            return false;
        }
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

    private String uniqueInstanceId(String displayName) throws IOException, ControllerException {
        String base = sanitizeId(displayName);
        if (base.isBlank()) {
            base = "challenge";
        }
        if (isReservedInstanceId(base)) {
            throw new ControllerException("Reserved instance ID: " + base);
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

    private static boolean isReservedInstanceId(String instanceId) {
        return ChallengeServerController.NORMAL_INSTANCE_ID.equalsIgnoreCase(instanceId)
            || ChallengeServerController.HARDCORE_INSTANCE_ID.equalsIgnoreCase(instanceId)
            || ChallengeServerController.PVP_INSTANCE_ID.equalsIgnoreCase(instanceId)
            || ChallengeServerController.HARDCORE_TESTING_INSTANCE_ID.equalsIgnoreCase(instanceId);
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
        Path metadata = instance.resolve(METADATA_FILE);
        Path temporary = instance.resolve(METADATA_FILE + ".tmp");
        try (OutputStream output = Files.newOutputStream(temporary)) {
            properties.store(output, "LaChallengeHub instance metadata");
        }
        try {
            Files.move(temporary, metadata, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (AtomicMoveNotSupportedException exception) {
            Files.move(temporary, metadata, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private void stopForDelete(Path instance) throws IOException, ControllerException {
        stopAndWait(instance, 15_000L);
    }

    private void stopAndWait(Path instance, long timeoutMillis) throws IOException, ControllerException {
        Properties properties = loadRequiredProperties(instance);
        Optional<ProcessHandle> process = verifiedProcess(instance, properties);
        if (process.isEmpty()) {
            return;
        }
        process.get().destroy();
        if (!waitUntilStopped(process.get().pid(), timeoutMillis)) {
            throw new ControllerException("Instance is still stopping and was not deleted: " + instance.getFileName());
        }
    }

    private void deleteRecursively(Path path) throws IOException, ControllerException {
        Path instances = this.layout.root().resolve("instances").normalize();
        Path normalized = path.normalize();
        if (!normalized.startsWith(instances) || normalized.equals(instances)) {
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
