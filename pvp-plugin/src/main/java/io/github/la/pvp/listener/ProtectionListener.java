package io.github.la.pvp.listener;

import io.github.la.pvp.match.MatchManager;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.entity.EnderCrystal;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockFromToEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.entity.EntityPlaceEvent;
import org.bukkit.event.entity.EntityRegainHealthEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.entity.EntityShootBowEvent;
import org.bukkit.event.entity.FoodLevelChangeEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.entity.ProjectileLaunchEvent;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.player.PlayerBucketFillEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.projectiles.ProjectileSource;

public final class ProtectionListener implements Listener {
    private final MatchManager matchManager;

    public ProtectionListener(MatchManager matchManager) {
        this.matchManager = matchManager;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player player)) {
            return;
        }
        if (!this.matchManager.canTakeDamage(player)) {
            event.setCancelled(true);
            return;
        }
        if ((event.getCause() == EntityDamageEvent.DamageCause.ENTITY_EXPLOSION || event.getCause() == EntityDamageEvent.DamageCause.BLOCK_EXPLOSION)
            && !this.matchManager.isCrystalCombat(player)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDamageByEntity(EntityDamageByEntityEvent event) {
        if (event.getEntity() instanceof EnderCrystal crystal) {
            Player attacker = attackingPlayer(event.getDamager());
            boolean chainExplosion = event.getDamager() instanceof EnderCrystal && this.matchManager.isActiveMatchCrystal(crystal);
            if (!chainExplosion && (attacker == null || !this.matchManager.canDamageCrystal(attacker, crystal))) {
                event.setCancelled(true);
            }
            return;
        }
        if (!(event.getEntity() instanceof Player victim)) {
            return;
        }
        Player attacker = attackingPlayer(event.getDamager());
        if (attacker == null) {
            if (event.getDamager() instanceof EnderCrystal && this.matchManager.isCrystalCombat(victim)) {
                return;
            }
            event.setCancelled(true);
            return;
        }
        if (!this.matchManager.canDamage(attacker, victim)) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent event) {
        this.matchManager.handleDeath(event);
    }

    @EventHandler(ignoreCancelled = true)
    public void onFood(FoodLevelChangeEvent event) {
        if (event.getEntity() instanceof Player player && !this.matchManager.isInMatch(player)) {
            event.setCancelled(true);
            player.setFoodLevel(20);
            player.setSaturation(20.0F);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onRegainHealth(EntityRegainHealthEvent event) {
        if (event.getEntity() instanceof Player player
            && event.getRegainReason() == EntityRegainHealthEvent.RegainReason.SATIATED
            && !this.matchManager.allowsNaturalRegeneration(player)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onDrop(PlayerDropItemEvent event) {
        event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onPickup(EntityPickupItemEvent event) {
        if (event.getEntity() instanceof Player player && !this.matchManager.isInMatch(player.getUniqueId())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        if (!this.matchManager.canBreakBlock(event.getPlayer(), event.getBlock().getLocation(), event.getBlock().getType())) {
            event.setCancelled(true);
            return;
        }
        event.setDropItems(false);
        event.setExpToDrop(0);
    }

    @EventHandler(ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) {
        Material material = event.getBlockPlaced().getType();
        if (!this.matchManager.canPlaceBlock(event.getPlayer(), material, event.getBlockPlaced().getLocation())) {
            event.setCancelled(true);
            return;
        }
        this.matchManager.trackPlacedBlock(event.getPlayer(), event.getBlockPlaced().getLocation());
    }

    @EventHandler(ignoreCancelled = true)
    public void onBucketEmpty(PlayerBucketEmptyEvent event) {
        if (this.matchManager.isCountdown(event.getPlayer().getUniqueId())) {
            event.setCancelled(true);
            return;
        }
        Material placed = event.getBucket() == Material.WATER_BUCKET ? Material.WATER : Material.LAVA;
        Location placedAt = event.getBlock().getRelative(event.getBlockFace()).getLocation();
        if (!this.matchManager.canPlaceBlock(event.getPlayer(), placed, placedAt)) {
            event.setCancelled(true);
            return;
        }
        this.matchManager.trackPlacedBlock(event.getPlayer(), placedAt);
    }

    @EventHandler(ignoreCancelled = true)
    public void onBucketFill(PlayerBucketFillEvent event) {
        if (this.matchManager.isCountdown(event.getPlayer().getUniqueId())) {
            event.setCancelled(true);
            return;
        }
        Material source = bucketSourceMaterial(event);
        if (!this.matchManager.canFillBucket(event.getPlayer(), source, event.getBlockClicked().getLocation())) {
            event.setCancelled(true);
            return;
        }
        this.matchManager.trackPlacedBlock(event.getPlayer(), event.getBlockClicked().getLocation());
    }

    @EventHandler(ignoreCancelled = true)
    public void onInteract(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) {
            return;
        }
        if (this.matchManager.isCountdown(event.getPlayer().getUniqueId()) && event.hasItem()) {
            event.setCancelled(true);
            return;
        }
        ItemStack item = event.getItem();
        if (item != null && item.getType() == Material.END_CRYSTAL && !this.matchManager.isCrystalCombat(event.getPlayer())) {
            event.setCancelled(true);
            return;
        }
        Block clicked = event.getClickedBlock();
        if (clicked == null || event.getAction() != Action.RIGHT_CLICK_BLOCK) {
            return;
        }
        if (clicked.getType() == Material.RESPAWN_ANCHOR && !this.matchManager.canUseCrystalBlock(event.getPlayer(), clicked.getLocation())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onEntityPlace(EntityPlaceEvent event) {
        if (event.getEntity() instanceof EnderCrystal) {
            Player player = event.getPlayer();
            if (player == null || !this.matchManager.canUseCrystalBlock(player, event.getEntity().getLocation())) {
                event.setCancelled(true);
                return;
            }
            this.matchManager.trackEntity(player, event.getEntity());
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onConsume(PlayerItemConsumeEvent event) {
        if (this.matchManager.isCountdown(event.getPlayer().getUniqueId())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onProjectileLaunch(ProjectileLaunchEvent event) {
        ProjectileSource source = event.getEntity().getShooter();
        if (source instanceof Player player) {
            if (this.matchManager.isCountdown(player.getUniqueId())) {
                event.setCancelled(true);
                return;
            }
            this.matchManager.trackEntity(player, event.getEntity());
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onBowShoot(EntityShootBowEvent event) {
        if (event.getEntity() instanceof Player player && this.matchManager.isCountdown(player.getUniqueId())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onEntityExplode(EntityExplodeEvent event) {
        event.blockList().clear();
    }

    @EventHandler(ignoreCancelled = true)
    public void onBlockExplode(BlockExplodeEvent event) {
        event.blockList().clear();
    }

    @EventHandler(ignoreCancelled = true)
    public void onFluidFlow(BlockFromToEvent event) {
        if ((event.getBlock().getType() == Material.WATER || event.getBlock().getType() == Material.LAVA)
            && !this.matchManager.trackFluidFlow(event.getBlock().getLocation(), event.getToBlock().getLocation())) {
            return;
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onInventoryOpen(InventoryOpenEvent event) {
        if (event.getPlayer() instanceof Player player
            && this.matchManager.isBusy(player)
            && event.getInventory().getType() != InventoryType.CRAFTING
            && event.getInventory().getType() != InventoryType.PLAYER) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent event) {
        if (!this.matchManager.canTeleportWithinMatch(event.getPlayer(), event.getTo())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onMove(PlayerMoveEvent event) {
        if (event.getTo() == null) {
            return;
        }
        if (event.getFrom().getBlockX() == event.getTo().getBlockX()
            && event.getFrom().getBlockY() == event.getTo().getBlockY()
            && event.getFrom().getBlockZ() == event.getTo().getBlockZ()) {
            return;
        }
        this.matchManager.handleOutOfBounds(event.getPlayer());
    }

    private static Player attackingPlayer(Entity damager) {
        if (damager instanceof Player player) {
            return player;
        }
        if (damager instanceof Projectile projectile) {
            ProjectileSource source = projectile.getShooter();
            if (source instanceof Player player) {
                return player;
            }
        }
        return null;
    }

    private static Material bucketSourceMaterial(PlayerBucketFillEvent event) {
        Material clicked = event.getBlockClicked().getType();
        if (clicked == Material.WATER || clicked == Material.LAVA) {
            return clicked;
        }
        return event.getBlock().getType();
    }
}
