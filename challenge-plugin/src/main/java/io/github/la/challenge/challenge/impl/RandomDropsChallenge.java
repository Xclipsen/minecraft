package io.github.la.challenge.challenge.impl;

import io.github.la.challenge.challenge.Challenge;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.inventory.ItemStack;

public final class RandomDropsChallenge extends Challenge {
    private static final String CONFIG_PATH = "challenges.random_drops.";

    private final List<Material> drops = Arrays.stream(Material.values())
        .filter(Material::isItem)
        .filter(material -> material != Material.AIR)
        .toList();

    @Override
    public String id() {
        return "random_drops";
    }

    @Override
    public String displayName() {
        return "Random Drops";
    }

    @Override
    public Material icon() {
        return Material.CHEST;
    }

    @Override
    public List<String> description() {
        return List.of("Block and mob drops can", "be remapped by mode.");
    }

    @EventHandler(ignoreCancelled = true)
    public void onBlockBreak(BlockBreakEvent event) {
        if (!shouldAffect(event.getPlayer())) {
            return;
        }
        Block block = event.getBlock();
        event.setDropItems(false);
        Material material = randomBlockDrop(block.getLocation(), block.getType());
        block.getWorld().dropItemNaturally(block.getLocation().toCenterLocation(), new ItemStack(material, 1));
    }

    @EventHandler(ignoreCancelled = true)
    public void onEntityDeath(EntityDeathEvent event) {
        if (event.getEntity() instanceof Player) {
            return;
        }
        Player killer = event.getEntity().getKiller();
        if (killer == null || !shouldAffect(killer)) {
            return;
        }
        String mode = mobDropMode();
        if ("off".equalsIgnoreCase(mode)) {
            return;
        }

        event.getDrops().clear();
        Material material = randomMobDrop(event, mode);
        event.getDrops().add(new ItemStack(material, 1));
    }

    private Material randomBlockDrop(Location location, Material source) {
        String mode = blockMode();
        if ("chaos".equalsIgnoreCase(mode)) {
            return this.drops.get(ThreadLocalRandom.current().nextInt(this.drops.size()));
        }
        long seed = location.getWorld().getSeed();
        long hash = seed;
        if ("position".equalsIgnoreCase(mode)) {
            hash = 31L * hash + location.getBlockX();
            hash = 31L * hash + location.getBlockY();
            hash = 31L * hash + location.getBlockZ();
        }
        hash = 31L * hash + source.ordinal();
        return dropFromHash(hash);
    }

    private Material randomMobDrop(EntityDeathEvent event, String mode) {
        if ("chaos".equalsIgnoreCase(mode)) {
            return this.drops.get(ThreadLocalRandom.current().nextInt(this.drops.size()));
        }

        long hash = event.getEntity().getWorld().getSeed();
        hash = 31L * hash + event.getEntityType().ordinal();
        if ("mob_instance".equalsIgnoreCase(mode)) {
            hash = 31L * hash + event.getEntity().getUniqueId().hashCode();
        }
        return dropFromHash(hash);
    }

    private Material dropFromHash(long hash) {
        int index = Math.floorMod(Long.hashCode(hash), this.drops.size());
        return this.drops.get(index);
    }

    private String blockMode() {
        return context().plugin().getConfig().getString(CONFIG_PATH + "block-mode", "block_type");
    }

    private String mobDropMode() {
        return context().plugin().getConfig().getString(CONFIG_PATH + "mob-drop-mode", "off");
    }
}
