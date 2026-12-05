package io.github.la.challengehub;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.bukkit.Material;
import org.junit.jupiter.api.Test;

class SakuraLobbyBuilderTest {
    @Test
    void createsBoundedNavigableLayoutWithAllLandmarks() {
        SakuraLobbyBuilder.BuildPlan plan = SakuraLobbyBuilder.createPlan();

        assertTrue(plan.blocks().size() >= 100_000, "layout should have substantial terrain detail");
        assertTrue(plan.blocks().size() <= 250_000, "layout must remain safe to batch onto Paper");
        assertTrue(plan.blocks().keySet().stream().allMatch(pos -> pos.x() >= -60 && pos.x() <= 60));
        assertTrue(plan.blocks().keySet().stream().allMatch(pos -> pos.y() >= 35 && pos.y() <= 100));
        assertTrue(plan.blocks().keySet().stream().allMatch(pos -> pos.z() >= -55 && pos.z() <= 55));

        assertTrue(plan.block(0, 72, 48).material() != Material.AIR);
        assertEquals(Material.AIR, plan.block(0, 73, 48).material());
        assertEquals(Material.RED_TERRACOTTA, plan.block(-6, 80, 38).material());
        assertEquals(Material.LIGHTNING_ROD, plan.block(1, 96, -34).material());
        assertEquals(Material.SEA_LANTERN, plan.block(0, 75, 22).material());
        assertEquals(Material.GOLD_BLOCK, plan.block(29, 75, 2).material());
        assertEquals(Material.EMERALD_BLOCK, plan.block(-29, 75, 2).material());
    }
}
