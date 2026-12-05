package io.github.la.pvp;

import io.github.la.pvp.arena.ArenaManager;
import io.github.la.pvp.arena.GeneratedArenaBuilder;
import io.github.la.pvp.bot.BotManager;
import io.github.la.pvp.command.DuelCommand;
import io.github.la.pvp.command.PvpCommand;
import io.github.la.pvp.duel.DuelInviteService;
import io.github.la.pvp.gui.PvpMenuListener;
import io.github.la.pvp.kit.KitManager;
import io.github.la.pvp.listener.AdvancementListener;
import io.github.la.pvp.listener.PlayerLifecycleListener;
import io.github.la.pvp.listener.ProtectionListener;
import io.github.la.pvp.match.MatchManager;
import io.github.la.pvp.queue.QueueService;
import io.github.la.pvp.stats.StatsService;
import io.github.la.pvp.world.VoidWorldGenerator;
import org.bukkit.Bukkit;
import org.bukkit.GameRule;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.WorldCreator;
import org.bukkit.command.PluginCommand;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.world.WorldLoadEvent;
import org.bukkit.generator.ChunkGenerator;
import org.bukkit.plugin.java.JavaPlugin;
import org.jetbrains.annotations.Nullable;

public final class LaPvpPlugin extends JavaPlugin {
    private final VoidWorldGenerator voidWorldGenerator = new VoidWorldGenerator();
    private ArenaManager arenaManager;
    private KitManager kitManager;
    private StatsService statsService;
    private MatchManager matchManager;
    private QueueService queueService;
    private DuelInviteService duelInviteService;
    private BotManager botManager;
    private Location spawn;

    @Override
    public void onEnable() {
        saveDefaultConfig();

        this.kitManager = new KitManager();
        this.statsService = new StatsService(this);

        getServer().getPluginManager().registerEvents(new StartupWorldListener(), this);
        getServer().getScheduler().runTask(this, this::initializeWhenWorldReady);
    }

    private void initializeWhenWorldReady() {
        if (this.matchManager != null) {
            return;
        }
        World world = ensureWorld();
        this.spawn = spawnLocation(world);
        configureWorld(world);

        GeneratedArenaBuilder arenaBuilder = new GeneratedArenaBuilder(this);
        arenaBuilder.ensureSpawnPlatform(this.spawn);
        this.arenaManager = new ArenaManager(this, world, arenaBuilder);
        this.arenaManager.loadFromConfig();

        org.bukkit.plugin.Plugin citizens = getServer().getPluginManager().getPlugin("Citizens");
        if (citizens == null || !citizens.isEnabled()) {
            getLogger().severe("Citizens is required for LaPvP training bots but is not installed or enabled.");
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        this.matchManager = new MatchManager(this, this.arenaManager, this.statsService, this.spawn);
        this.botManager = new BotManager(this, this.matchManager);
        this.matchManager.botManager(this.botManager);
        this.queueService = new QueueService(this, this.kitManager, this.matchManager);
        this.duelInviteService = new DuelInviteService(this, this.kitManager, this.matchManager, this.queueService);

        registerListeners();
        registerCommands();

        getLogger().info("LaPvP enabled in world " + world.getName() + " with " + this.arenaManager.arenas().size() + " arenas.");
        for (Player player : getServer().getOnlinePlayers()) {
            this.matchManager.moveToSpawn(player);
        }
    }

    @Override
    public void onDisable() {
        if (this.matchManager != null) {
            this.matchManager.cancelAll();
        }
        if (this.botManager != null) {
            this.botManager.shutdown();
        }
        if (this.queueService != null) {
            this.queueService.clear();
        }
        if (this.duelInviteService != null) {
            this.duelInviteService.clear();
        }
        if (this.statsService != null) {
            this.statsService.save();
        }
        getServer().getScheduler().cancelTasks(this);
    }

    @Override
    public @Nullable ChunkGenerator getDefaultWorldGenerator(String worldName, @Nullable String id) {
        String configuredWorld = getConfig().getString("world.name", "pvp_world");
        if (configuredWorld.equals(worldName) || "void".equalsIgnoreCase(id)) {
            return this.voidWorldGenerator;
        }
        return null;
    }

    private void registerListeners() {
        getServer().getPluginManager().registerEvents(new AdvancementListener(this), this);
        getServer().getPluginManager().registerEvents(new PlayerLifecycleListener(this, this.matchManager, this.queueService, this.duelInviteService, this.statsService, this.spawn), this);
        getServer().getPluginManager().registerEvents(new ProtectionListener(this.matchManager), this);
        getServer().getPluginManager().registerEvents(this.botManager, this);
        getServer().getPluginManager().registerEvents(new PvpMenuListener(this.queueService, this.kitManager, this.statsService, this.matchManager, this.botManager, this.duelInviteService), this);
    }

    private void registerCommands() {
        PvpCommand pvpCommand = new PvpCommand(this.queueService, this.kitManager, this.matchManager, this.statsService);
        PluginCommand pvp = getCommand("pvp");
        if (pvp != null) {
            pvp.setExecutor(pvpCommand);
            pvp.setTabCompleter(pvpCommand);
        }
        DuelCommand duelCommand = new DuelCommand(this.duelInviteService, this.kitManager, getConfig().getString("duels.default-kit", "axe_shield"));
        PluginCommand duel = getCommand("duel");
        if (duel != null) {
            duel.setExecutor(duelCommand);
            duel.setTabCompleter(duelCommand);
        }
    }

    private World ensureWorld() {
        String worldName = getConfig().getString("world.name", "pvp_world");
        World existing = Bukkit.getWorld(worldName);
        if (existing != null) {
            return existing;
        }
        WorldCreator creator = new WorldCreator(worldName);
        creator.generator(this.voidWorldGenerator);
        World created = creator.createWorld();
        if (created == null) {
            throw new IllegalStateException("Could not create PvP world: " + worldName);
        }
        return created;
    }

    private final class StartupWorldListener implements Listener {
        @EventHandler
        public void onWorldLoad(WorldLoadEvent event) {
            String worldName = getConfig().getString("world.name", "pvp_world");
            if (event.getWorld().getName().equals(worldName)) {
                getServer().getScheduler().runTask(LaPvpPlugin.this, LaPvpPlugin.this::initializeWhenWorldReady);
            }
        }
    }

    private Location spawnLocation(World world) {
        return new Location(
            world,
            getConfig().getDouble("spawn.x", 0.5D),
            getConfig().getDouble("spawn.y", 80.0D),
            getConfig().getDouble("spawn.z", 0.5D),
            (float) getConfig().getDouble("spawn.yaw", 0.0D),
            (float) getConfig().getDouble("spawn.pitch", 0.0D)
        );
    }

    private static void configureWorld(World world) {
        world.setPVP(true);
        world.setGameRule(GameRule.DO_MOB_SPAWNING, false);
        world.setGameRule(GameRule.KEEP_INVENTORY, true);
        world.setGameRule(GameRule.DO_IMMEDIATE_RESPAWN, true);
        world.setGameRule(GameRule.MOB_GRIEFING, false);
        world.setGameRule(GameRule.ANNOUNCE_ADVANCEMENTS, false);
        world.setStorm(false);
        world.setThundering(false);
    }
}
