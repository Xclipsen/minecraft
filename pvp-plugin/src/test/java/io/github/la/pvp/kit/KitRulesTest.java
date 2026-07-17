package io.github.la.pvp.kit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.Set;
import org.bukkit.Material;
import org.junit.jupiter.api.Test;

final class KitRulesTest {
    @Test
    void standardRulesDisallowWorldModificationAndAllowRegeneration() {
        KitRules rules = KitRules.standard();

        assertTrue(rules.placeableBlocks().isEmpty());
        assertTrue(rules.breakableBlocks().isEmpty());
        assertTrue(rules.bucketSources().isEmpty());
        assertFalse(rules.crystalCombat());
        assertTrue(rules.naturalRegeneration());
    }

    @Test
    void uhcRulesExposeExactAllowLists() {
        KitRules rules = KitRules.uhc();

        assertEquals(Set.of(Material.COBWEB, Material.OAK_LOG, Material.WATER, Material.LAVA), rules.placeableBlocks());
        assertEquals(Set.of(Material.COBWEB, Material.OAK_LOG), rules.breakableBlocks());
        assertEquals(Set.of(Material.WATER, Material.LAVA), rules.bucketSources());
        assertFalse(rules.crystalCombat());
        assertFalse(rules.naturalRegeneration());
    }

    @Test
    void crystalRulesExposeExactAllowLists() {
        KitRules rules = KitRules.crystal();

        assertEquals(Set.of(Material.OBSIDIAN, Material.RESPAWN_ANCHOR, Material.GLOWSTONE), rules.placeableBlocks());
        assertEquals(Set.of(Material.OBSIDIAN, Material.RESPAWN_ANCHOR), rules.breakableBlocks());
        assertTrue(rules.bucketSources().isEmpty());
        assertTrue(rules.crystalCombat());
        assertTrue(rules.naturalRegeneration());
    }

    @Test
    void defensivelyCopiesRuleSets() {
        Set<Material> placeable = new HashSet<>(Set.of(Material.OBSIDIAN));
        KitRules rules = new KitRules(placeable, Set.of(), Set.of(), false, true);

        placeable.add(Material.STONE);

        assertEquals(Set.of(Material.OBSIDIAN), rules.placeableBlocks());
        assertThrows(UnsupportedOperationException.class, () -> rules.placeableBlocks().add(Material.STONE));
    }
}
