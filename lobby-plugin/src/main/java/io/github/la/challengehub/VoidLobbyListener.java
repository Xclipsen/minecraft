package io.github.la.challengehub;

import java.util.UUID;
import org.bukkit.GameMode;
import org.bukkit.GameRules;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.block.Block;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.TNTPrimed;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockBurnEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockFromToEvent;
import org.bukkit.event.block.BlockIgniteEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.block.BlockSpreadEvent;
import org.bukkit.event.entity.EntityCombustEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.entity.EntityPortalEvent;
import org.bukkit.event.entity.EntitySpawnEvent;
import org.bukkit.event.entity.FoodLevelChangeEvent;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.player.PlayerBucketFillEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerGameModeChangeEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerPortalEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.player.PlayerToggleFlightEvent;
import org.bukkit.event.weather.ThunderChangeEvent;
import org.bukkit.event.weather.WeatherChangeEvent;
import org.bukkit.event.world.PortalCreateEvent;
import org.bukkit.event.world.TimeSkipEvent;
import org.bukkit.event.world.WorldLoadEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.event.Event.Result;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.projectiles.ProjectileSource;

public final class VoidLobbyListener implements Listener {
    private static final String DEFAULT_WORLD = "world";
    private static final String DEFAULT_ADMIN_PERMISSION = "challengehub.admin";
    private static final double MAX_SPAWN_DISTANCE_SQUARED = 500.0D * 500.0D;
    private static VoidLobbyListener activeListener;

    private final JavaPlugin plugin;
    private final String worldName;
    private final double spawnX;
    private final double spawnY;
    private final double spawnZ;
    private final float spawnYaw;
    private final float spawnPitch;
    private final boolean fallbackPlatformEnabled;
    private final boolean protectionEnabled;
    private final String adminPermission;
    private final long fixedTime;
    private final NamespacedKey buildVersionKey;

    public VoidLobbyListener(JavaPlugin plugin) {
        this.plugin = plugin;
        this.worldName = configuredWorldName(plugin);
        this.spawnX = plugin.getConfig().getDouble("lobby.spawn.x", 0.5D);
        this.spawnY = plugin.getConfig().getDouble("lobby.spawn.y", 73.0D);
        this.spawnZ = plugin.getConfig().getDouble("lobby.spawn.z", 48.5D);
        this.spawnYaw = (float) plugin.getConfig().getDouble("lobby.spawn.yaw", 180.0D);
        this.spawnPitch = (float) plugin.getConfig().getDouble("lobby.spawn.pitch", 0.0D);
        this.fallbackPlatformEnabled = plugin.getConfig().getBoolean("lobby.build.fallback-platform", true);
        this.protectionEnabled = plugin.getConfig().getBoolean("lobby.protection.enabled", true);
        this.adminPermission = configuredAdminPermission(plugin);
        this.fixedTime = Math.floorMod(plugin.getConfig().getLong("lobby.protection.fixed-time", 9000L), 24000L);
        this.buildVersionKey = new NamespacedKey(plugin, "lobby_build_version");
        activeListener = this;

        World world = plugin.getServer().getWorld(this.worldName);
        if (world != null) {
            ensureLobbyState(world);
        }
    }

    @EventHandler
    public void onWorldLoad(WorldLoadEvent event) {
        ensureLobbyState(event.getWorld());
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onPlayerJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        this.plugin.getServer().getScheduler().runTaskLater(this.plugin, () -> {
            if (!player.isOnline()) {
                return;
            }
            World world = this.plugin.getServer().getWorld(this.worldName);
            if (world == null) {
                return;
            }
            ensureLobbyState(world);
            player.teleport(spawn(world));
            if (isLobbyWorld(player.getWorld())) {
                applyPlayerState(player);
            }
        }, 2L);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onRespawn(PlayerRespawnEvent event) {
        World world = this.plugin.getServer().getWorld(this.worldName);
        if (world == null) {
            return;
        }
        ensureLobbyState(world);
        event.setRespawnLocation(spawn(world));
        Player player = event.getPlayer();
        this.plugin.getServer().getScheduler().runTask(this.plugin, () -> {
            if (player.isOnline() && isLobbyWorld(player.getWorld())) {
                applyPlayerState(player);
            }
        });
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent event) {
        Entity entity = event.getEntity();
        if (!isProtectedWorld(entity.getWorld()) || isDecoration(entity) || isAdminSource(entity)) {
            return;
        }
        if (event instanceof EntityDamageByEntityEvent damageByEntity && isAdminSource(damageByEntity.getDamager())) {
            return;
        }
        event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onHunger(FoodLevelChangeEvent event) {
        if (!(event.getEntity() instanceof Player player) || !shouldProtect(player)) {
            return;
        }
        event.setCancelled(true);
        player.setFoodLevel(20);
        player.setSaturation(20.0F);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBlockBreak(BlockBreakEvent event) {
        if (shouldProtect(event.getPlayer())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBlockPlace(BlockPlaceEvent event) {
        if (shouldProtect(event.getPlayer())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPlayerInteract(PlayerInteractEvent event) {
        if (!shouldProtect(event.getPlayer())) {
            return;
        }
        event.setUseInteractedBlock(Result.DENY);
        if (LobbyLungeSpearListener.isLobbySpear(this.plugin, event.getItem())) {
            return;
        }
        event.setUseItemInHand(Result.DENY);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBucketEmpty(PlayerBucketEmptyEvent event) {
        if (shouldProtect(event.getPlayer())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBucketFill(PlayerBucketFillEvent event) {
        if (shouldProtect(event.getPlayer())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onItemDrop(PlayerDropItemEvent event) {
        if (shouldProtect(event.getPlayer())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onItemPickup(EntityPickupItemEvent event) {
        if (!isProtectedWorld(event.getEntity().getWorld())) {
            return;
        }
        if (event.getEntity() instanceof Player player && isAdmin(player)) {
            return;
        }
        event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPlayerPortal(PlayerPortalEvent event) {
        if (shouldProtect(event.getPlayer())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onEntityPortal(EntityPortalEvent event) {
        Entity entity = event.getEntity();
        if (isProtectedWorld(entity.getWorld()) && !isDecoration(entity) && !isAdminSource(entity)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPortalCreate(PortalCreateEvent event) {
        if (!isProtectedWorld(event.getWorld())) {
            return;
        }
        Entity entity = event.getEntity();
        if (entity == null || (!isDecoration(entity) && !isAdminSource(entity))) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBlockIgnite(BlockIgniteEvent event) {
        if (!isProtectedWorld(event.getBlock().getWorld())) {
            return;
        }
        Player player = event.getPlayer();
        Entity ignitingEntity = event.getIgnitingEntity();
        if ((player != null && isAdmin(player))
            || (ignitingEntity != null && (isDecoration(ignitingEntity) || isAdminSource(ignitingEntity)))) {
            return;
        }
        event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBlockBurn(BlockBurnEvent event) {
        if (isProtectedWorld(event.getBlock().getWorld())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onFireSpread(BlockSpreadEvent event) {
        Material source = event.getSource().getType();
        if (isProtectedWorld(event.getBlock().getWorld())
            && (source == Material.FIRE || source == Material.SOUL_FIRE)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onLiquidFlow(BlockFromToEvent event) {
        if (isProtectedWorld(event.getBlock().getWorld())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onEntityCombust(EntityCombustEvent event) {
        Entity entity = event.getEntity();
        if (isProtectedWorld(entity.getWorld()) && !isDecoration(entity) && !isAdminSource(entity)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onEntityExplode(EntityExplodeEvent event) {
        Entity entity = event.getEntity();
        if (isProtectedWorld(entity.getWorld()) && !isDecoration(entity) && !isAdminSource(entity)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBlockExplode(BlockExplodeEvent event) {
        if (isProtectedWorld(event.getBlock().getWorld())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onEntitySpawn(EntitySpawnEvent event) {
        Entity entity = event.getEntity();
        if (!isProtectedWorld(entity.getWorld())
            || entity instanceof Player
            || isDecoration(entity)
            || isAdminSource(entity)) {
            return;
        }
        event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onWeatherChange(WeatherChangeEvent event) {
        if (isProtectedWorld(event.getWorld()) && event.toWeatherState()) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onThunderChange(ThunderChangeEvent event) {
        if (isProtectedWorld(event.getWorld()) && event.toThunderState()) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onTimeSkip(TimeSkipEvent event) {
        if (isProtectedWorld(event.getWorld())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onGameModeChange(PlayerGameModeChangeEvent event) {
        if (shouldProtect(event.getPlayer()) && event.getNewGameMode() != GameMode.ADVENTURE) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onToggleFlight(PlayerToggleFlightEvent event) {
        if (event.isFlying() && shouldProtect(event.getPlayer())) {
            event.setCancelled(true);
            event.getPlayer().setFlying(false);
            event.getPlayer().setAllowFlight(false);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onMove(PlayerMoveEvent event) {
        Player player = event.getPlayer();
        Location to = event.getTo();
        if (to == null || !isLobbyWorld(player.getWorld())) {
            return;
        }
        Location from = event.getFrom();
        if (from.getBlockX() == to.getBlockX()
            && from.getBlockY() == to.getBlockY()
            && from.getBlockZ() == to.getBlockZ()) {
            return;
        }
        double distanceX = to.getX() - this.spawnX;
        double distanceZ = to.getZ() - this.spawnZ;
        if (distanceX * distanceX + distanceZ * distanceZ > MAX_SPAWN_DISTANCE_SQUARED) {
            player.setFallDistance(0.0F);
            event.setTo(spawn(player.getWorld()));
            return;
        }
        if (to.getY() >= 0.0D) {
            return;
        }
        player.setFallDistance(0.0F);
        event.setTo(to.clone().add(0.0D, 150.0D, 0.0D));
    }

    public static boolean ensureVoidSpawn(World world) {
        return activeListener != null && activeListener.ensureLobbyState(world);
    }

    private boolean ensureLobbyState(World world) {
        if (!isLobbyWorld(world)) {
            return false;
        }
        Location spawn = spawn(world);
        world.setSpawnLocation(spawn);
        boolean createdFallback = ensureFallbackPlatform(world, spawn);
        if (this.protectionEnabled) {
            configureProtectedWorld(world);
        }
        return createdFallback;
    }

    private boolean ensureFallbackPlatform(World world, Location spawn) {
        PersistentDataContainer data = world.getPersistentDataContainer();
        if (data.has(this.buildVersionKey) || !this.fallbackPlatformEnabled) {
            return false;
        }

        int platformY = spawn.getBlockY() - 1;
        Block belowSpawn = world.getBlockAt(spawn.getBlockX(), platformY, spawn.getBlockZ());
        boolean createdFallback = false;
        if (belowSpawn.getType().isAir()) {
            for (int x = spawn.getBlockX() - 3; x <= spawn.getBlockX() + 3; x++) {
                for (int z = spawn.getBlockZ() - 3; z <= spawn.getBlockZ() + 3; z++) {
                    Block block = world.getBlockAt(x, platformY, z);
                    if (block.getType().isAir()) {
                        block.setType(Material.GLASS, false);
                        createdFallback = true;
                    }
                }
            }
        }
        return createdFallback;
    }

    private void configureProtectedWorld(World world) {
        world.setTime(this.fixedTime);
        world.setStorm(false);
        world.setThundering(false);
        world.setClearWeatherDuration(Integer.MAX_VALUE);
        world.setGameRule(GameRules.ADVANCE_TIME, false);
        world.setGameRule(GameRules.ADVANCE_WEATHER, false);
        world.setGameRule(GameRules.FIRE_SPREAD_RADIUS_AROUND_PLAYER, 0);
        world.setGameRule(GameRules.SPAWN_MOBS, false);
        world.setGameRule(GameRules.SPAWN_PATROLS, false);
        world.setGameRule(GameRules.SPAWN_WANDERING_TRADERS, false);
        world.setGameRule(GameRules.SPAWN_PHANTOMS, false);
        world.setGameRule(GameRules.SPAWN_WARDENS, false);
        world.setGameRule(GameRules.RAIDS, false);
        world.setGameRule(GameRules.MOB_GRIEFING, false);
        world.setGameRule(GameRules.KEEP_INVENTORY, true);
        world.setGameRule(GameRules.IMMEDIATE_RESPAWN, true);
        world.setGameRule(GameRules.SHOW_ADVANCEMENT_MESSAGES, false);
        world.setGameRule(GameRules.RESPAWN_RADIUS, 0);
    }

    private void applyPlayerState(Player player) {
        if (!this.protectionEnabled || isAdmin(player)) {
            return;
        }
        player.setGameMode(GameMode.ADVENTURE);
        player.getInventory().clear();
        player.getInventory().setArmorContents(new ItemStack[4]);
        player.getInventory().setItemInOffHand(new ItemStack(Material.AIR));
        AttributeInstance maxHealth = player.getAttribute(Attribute.MAX_HEALTH);
        if (maxHealth != null) {
            player.setHealth(maxHealth.getValue());
        }
        player.setAbsorptionAmount(0.0D);
        player.setFoodLevel(20);
        player.setSaturation(20.0F);
        player.setExhaustion(0.0F);
        player.setFlying(false);
        player.setAllowFlight(false);
        player.setFallDistance(0.0F);
    }

    private Location spawn(World world) {
        return new Location(
            world,
            this.spawnX,
            this.spawnY,
            this.spawnZ,
            this.spawnYaw,
            this.spawnPitch
        );
    }

    private boolean isLobbyWorld(World world) {
        return world != null && this.worldName.equals(world.getName());
    }

    private boolean isProtectedWorld(World world) {
        return this.protectionEnabled && isLobbyWorld(world);
    }

    private boolean shouldProtect(Player player) {
        return isProtectedWorld(player.getWorld()) && !isAdmin(player);
    }

    private boolean isAdmin(Player player) {
        return player.hasPermission(this.adminPermission);
    }

    private boolean isAdminSource(Entity entity) {
        if (entity instanceof Player player) {
            return isAdmin(player);
        }
        if (entity instanceof Projectile projectile) {
            ProjectileSource shooter = projectile.getShooter();
            return shooter instanceof Player player && isAdmin(player);
        }
        if (entity instanceof TNTPrimed tnt && tnt.getSource() != null) {
            return isAdminSource(tnt.getSource());
        }
        if (entity instanceof Item item) {
            UUID thrower = item.getThrower();
            Player player = thrower == null ? null : this.plugin.getServer().getPlayer(thrower);
            return player != null && isAdmin(player);
        }
        return false;
    }

    private static boolean isDecoration(Entity entity) {
        return entity instanceof Display || entity instanceof Interaction;
    }

    private static String configuredWorldName(JavaPlugin plugin) {
        String configured = plugin.getConfig().getString("lobby.world", DEFAULT_WORLD);
        return configured == null || configured.isBlank() ? DEFAULT_WORLD : configured;
    }

    private static String configuredAdminPermission(JavaPlugin plugin) {
        String configured = plugin.getConfig().getString("lobby.protection.admin-permission", DEFAULT_ADMIN_PERMISSION);
        return configured == null || configured.isBlank() ? DEFAULT_ADMIN_PERMISSION : configured;
    }
}
