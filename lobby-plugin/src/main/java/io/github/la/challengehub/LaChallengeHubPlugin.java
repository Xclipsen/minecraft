package io.github.la.challengehub;

import io.github.la.challengehub.command.HubCommand;
import io.github.la.challengehub.controller.ChallengeServerController;
import io.github.la.challengehub.controller.FileChallengeServerController;
import io.github.la.challengehub.controller.NetworkLayout;
import io.github.la.challengehub.gui.HubHotbarListener;
import io.github.la.challengehub.gui.HubMenu;
import io.github.la.challengehub.gui.HubMenuListener;
import io.github.la.challengehub.proxy.HubProxyBridge;
import io.github.la.challengehub.seed.NativeSeedFinderService;
import io.github.la.challengehub.seed.SeedFinderConfig;
import io.github.la.challengehub.seed.SeedFinderService;
import java.io.IOException;
import org.bukkit.command.PluginCommand;
import org.bukkit.generator.ChunkGenerator;
import org.bukkit.plugin.java.JavaPlugin;
import org.jetbrains.annotations.Nullable;

public final class LaChallengeHubPlugin extends JavaPlugin {
    private final ChunkGenerator voidWorldGenerator = new VoidWorldGenerator();
    private ChallengeServerController controller;
    private HubProxyBridge proxyBridge;
    private SeedFinderService seedFinderService;

    @Override
    public void onEnable() {
        saveDefaultConfig();

        NetworkLayout layout = NetworkLayout.fromConfig(this);
        this.controller = new FileChallengeServerController(this, layout);
        this.proxyBridge = new HubProxyBridge(this);
        SeedFinderConfig seedFinderConfig = SeedFinderConfig.fromConfig(this, layout);
        this.seedFinderService = new NativeSeedFinderService(this, layout, seedFinderConfig);
        this.proxyBridge.register();

        HubMenuListener menuListener = new HubMenuListener(this, this.controller, this.proxyBridge, this.seedFinderService);
        getServer().getPluginManager().registerEvents(menuListener, this);
        getServer().getPluginManager().registerEvents(new HubHotbarListener(this, this.controller), this);
        getServer().getPluginManager().registerEvents(new VoidLobbyListener(this), this);
        scheduleVoidSpawnSetup();
        scheduleHubMenuRefresh();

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
    }

    @Override
    public @Nullable ChunkGenerator getDefaultWorldGenerator(String worldName, @Nullable String id) {
        if ("world".equals(worldName) || "void".equalsIgnoreCase(id)) {
            return this.voidWorldGenerator;
        }
        return null;
    }

    private void scheduleVoidSpawnSetup() {
        long[] delays = {20L, 80L, 160L};
        for (long delay : delays) {
            getServer().getScheduler().runTaskLater(this, () -> {
                if (VoidLobbyListener.ensureVoidSpawn(getServer().getWorld("world"))) {
                    getLogger().info("Void lobby spawn platform ensured at 0 64 0.");
                }
            }, delay);
        }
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
}
