package io.github.la.pvp.kit;

import java.util.Set;
import org.bukkit.Material;

public record KitRules(
    Set<Material> placeableBlocks,
    Set<Material> breakableBlocks,
    Set<Material> bucketSources,
    boolean crystalCombat,
    boolean naturalRegeneration
) {
    public KitRules {
        placeableBlocks = Set.copyOf(placeableBlocks);
        breakableBlocks = Set.copyOf(breakableBlocks);
        bucketSources = Set.copyOf(bucketSources);
    }

    public static KitRules standard() {
        return new KitRules(Set.of(), Set.of(), Set.of(), false, true);
    }

    public static KitRules uhc() {
        return new KitRules(
            Set.of(Material.COBWEB, Material.OAK_LOG, Material.WATER, Material.LAVA),
            Set.of(Material.COBWEB, Material.OAK_LOG),
            Set.of(Material.WATER, Material.LAVA),
            false,
            false
        );
    }

    public static KitRules crystal() {
        return new KitRules(
            Set.of(Material.OBSIDIAN, Material.RESPAWN_ANCHOR, Material.GLOWSTONE),
            Set.of(Material.OBSIDIAN, Material.RESPAWN_ANCHOR),
            Set.of(),
            true,
            true
        );
    }
}
