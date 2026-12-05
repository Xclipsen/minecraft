package io.github.la.challengehub;

import io.github.la.challengehub.command.HubCommand;
import io.github.la.challengehub.controller.ChallengeServerController;
import io.github.la.challengehub.controller.FileChallengeServerController;
import io.github.la.challengehub.controller.NetworkLayout;
import io.github.la.challengehub.controller.ControllerException;
import io.github.la.challengehub.controller.InstanceDescriptor;
import io.github.la.challengehub.gui.HubHotbarListener;
import io.github.la.challengehub.gui.HubMenu;
import io.github.la.challengehub.gui.HubMenuListener;
import io.github.la.challengehub.proxy.HubProxyBridge;
import io.github.la.challengehub.seed.NativeSeedFinderService;
import io.github.la.challengehub.seed.SeedFinderConfig;
import io.github.la.challengehub.seed.SeedFinderService;
import io.github.la.challengehub.testing.HardcoreTestingSessionManager;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.util.Properties;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.command.PluginCommand;
import org.bukkit.generator.ChunkGenerator;
import org.bukkit.plugin.java.JavaPlugin;
import org.jetbrains.annotations.Nullable;

public final class LaChallengeHubPlugin extends JavaPlugin {
    private final ChunkGenerator voidWorldGenerator = new VoidWorldGenerator();
    private ChallengeServerController controller;
    private HubProxyBridge proxyBridge;
    private SeedFinderService seedFinderService;
    private HardcoreTestingSessionManager testingSessionManager;

    @Override
    public void onEnable() {
        saveDefaultConfig();

        NetworkLayout layout = NetworkLayout.fromConfig(this);
        this.controller = new FileChallengeServerController(this, layout);
        migratePersistentServers();
        this.proxyBridge = new HubProxyBridge(this);
        SeedFinderConfig seedFinderConfig = SeedFinderConfig.fromConfig(this, layout);
        this.seedFinderService = new NativeSeedFinderService(seedFinderConfig);
        this.proxyBridge.register();
        this.testingSessionManager = new HardcoreTestingSessionManager(this, this.controller, this.proxyBridge);
        this.proxyBridge.setTestingRequestHandler(this.testingSessionManager);

        HubMenuListener menuListener = new HubMenuListener(this, this.controller, this.proxyBridge, this.seedFinderService, this.testingSessionManager);
        getServer().getPluginManager().registerEvents(menuListener, this);
        getServer().getPluginManager().registerEvents(new HubHotbarListener(this, menuListener), this);
        getServer().getPluginManager().registerEvents(new VoidLobbyListener(this), this);
        LobbyLungeSpearListener lungeSpearListener = new LobbyLungeSpearListener(this);
        getServer().getPluginManager().registerEvents(lungeSpearListener, this);
        lungeSpearListener.giveToOnlinePlayers();
        LobbyInteractionListener interactionListener = new LobbyInteractionListener(this, menuListener);
        getServer().getPluginManager().registerEvents(interactionListener, this);
        SakuraLobbyBuilder lobbyBuilder = new SakuraLobbyBuilder(this, interactionListener::ensureEntities);
        getServer().getPluginManager().registerEvents(lobbyBuilder, this);
        lobbyBuilder.startForLoadedWorld();
        scheduleHubMenuRefresh();
        scheduleLobbyAmbience();

        HubCommand commandRouter = new HubCommand(this, this.controller, this.proxyBridge, this.seedFinderService);
        PluginCommand command = getCommand("challengehub");
        if (command != null) {
            command.setExecutor(commandRouter);
            command.setTabCompleter(commandRouter);
        }

        getLogger().info("Challenge hub enabled for network root " + layout.root());
    }

    @Override
    public void onDisable() {
        if (this.proxyBridge != null) {
            this.proxyBridge.unregister();
        }
        if (this.seedFinderService != null) {
            this.seedFinderService.shutdown();
        }
        if (this.testingSessionManager != null) {
            this.testingSessionManager.shutdown();
        }
    }

    @Override
    public @Nullable ChunkGenerator getDefaultWorldGenerator(String worldName, @Nullable String id) {
        if ("world".equals(worldName) || "void".equalsIgnoreCase(id)) {
            return this.voidWorldGenerator;
        }
        return null;
    }

    private void scheduleHubMenuRefresh() {
        getServer().getScheduler().runTaskTimer(this, () -> {
            for (var player : getServer().getOnlinePlayers()) {
                if (player.getOpenInventory().getTopInventory().getHolder() instanceof HubMenu menu) {
                    try {
                        menu.render(player);
                    } catch (IOException exception) {
                        player.sendMessage("ChallengeHub: " + exception.getMessage());
                    }
                }
            }
        }, 20L, 20L);
    }

    private void migratePersistentServers() {
        migratePersistentServer(ChallengeServerController.NORMAL_INSTANCE_ID);
        migratePersistentServer(ChallengeServerController.HARDCORE_INSTANCE_ID);
        migratePersistentServer(ChallengeServerController.PVP_INSTANCE_ID);
    }

    private void migratePersistentServer(String instanceId) {
        try {
            InstanceDescriptor existing = this.controller.instance(instanceId).orElse(null);
            if (existing == null || !requiresPersistentMigration(existing)) {
                return;
            }
            switch (instanceId) {
                case ChallengeServerController.NORMAL_INSTANCE_ID -> this.controller.ensureNormalInstance(existing.ownerUuid(), "Owner");
                case ChallengeServerController.HARDCORE_INSTANCE_ID -> this.controller.ensureHardcoreInstance(existing.ownerUuid(), "Owner");
                case ChallengeServerController.PVP_INSTANCE_ID -> this.controller.ensurePvpInstance(existing.ownerUuid(), "Owner");
                default -> {
                }
            }
            getLogger().info("Migrated persistent server metadata and access settings: " + instanceId);
        } catch (IOException | ControllerException exception) {
            getLogger().severe("Could not migrate persistent server " + instanceId + ": " + exception.getMessage());
        }
    }

    private static boolean requiresPersistentMigration(InstanceDescriptor instance) throws IOException {
        Properties properties = new Properties();
        try (InputStream input = Files.newInputStream(instance.path().resolve("instance.properties"))) {
            properties.load(input);
        }
        return !"2".equals(properties.getProperty("accessVersion"));
    }

    private void scheduleLobbyAmbience() {
        getServer().getScheduler().runTaskTimer(this, () -> {
            String worldName = getConfig().getString("lobby.world", "world");
            World world = getServer().getWorld(worldName == null || worldName.isBlank() ? "world" : worldName);
            if (world == null || world.getPlayers().isEmpty()) {
                return;
            }
            world.spawnParticle(Particle.CHERRY_LEAVES, -2.0D, 91.0D, 0.0D, 12, 18.0D, 5.0D, 14.0D, 0.015D);
            world.spawnParticle(Particle.FALLING_WATER, -50.0D, 58.0D, -48.0D, 4, 0.5D, 8.0D, 0.5D, 0.0D);
            world.spawnParticle(Particle.FALLING_WATER, 59.0D, 56.0D, 30.5D, 4, 0.5D, 7.0D, 0.5D, 0.0D);
        }, 40L, 20L);
    }
}
