package io.github.la.pvp.match;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.la.pvp.arena.ArenaType;
import io.github.la.pvp.kit.KitRules;
import org.bukkit.Material;
import org.junit.jupiter.api.Test;

final class MatchRulePolicyTest {
    @Test
    void placementRequiresActiveStateBoundsWorldAndAllowlistedMaterial() {
        KitRules rules = KitRules.uhc();

        assertTrue(MatchRulePolicy.canPlace(MatchState.IN_MATCH, rules, true, true, Material.COBWEB));
        assertFalse(MatchRulePolicy.canPlace(MatchState.COUNTDOWN, rules, true, true, Material.COBWEB));
        assertFalse(MatchRulePolicy.canPlace(MatchState.IN_MATCH, rules, false, true, Material.COBWEB));
        assertFalse(MatchRulePolicy.canPlace(MatchState.IN_MATCH, rules, true, false, Material.COBWEB));
        assertFalse(MatchRulePolicy.canPlace(MatchState.IN_MATCH, rules, true, true, Material.STONE));
    }

    @Test
    void breakingRequiresActiveStateBoundsTouchedBlockAndAllowlistedMaterial() {
        KitRules rules = KitRules.crystal();

        assertTrue(MatchRulePolicy.canBreak(MatchState.IN_MATCH, rules, true, true, Material.OBSIDIAN));
        assertFalse(MatchRulePolicy.canBreak(MatchState.POST_MATCH, rules, true, true, Material.OBSIDIAN));
        assertFalse(MatchRulePolicy.canBreak(MatchState.IN_MATCH, rules, false, true, Material.OBSIDIAN));
        assertFalse(MatchRulePolicy.canBreak(MatchState.IN_MATCH, rules, true, false, Material.OBSIDIAN));
        assertFalse(MatchRulePolicy.canBreak(MatchState.IN_MATCH, rules, true, true, Material.GLOWSTONE));
    }

    @Test
    void bucketFillRequiresActiveStateBoundsAndAllowlistedSource() {
        KitRules rules = KitRules.uhc();

        assertTrue(MatchRulePolicy.canFillBucket(MatchState.IN_MATCH, rules, true, Material.WATER));
        assertFalse(MatchRulePolicy.canFillBucket(MatchState.COUNTDOWN, rules, true, Material.WATER));
        assertFalse(MatchRulePolicy.canFillBucket(MatchState.IN_MATCH, rules, false, Material.WATER));
        assertFalse(MatchRulePolicy.canFillBucket(MatchState.IN_MATCH, rules, true, Material.POWDER_SNOW));
    }

    @Test
    void crystalActionsRequireActiveCrystalRulesAndArena() {
        KitRules rules = KitRules.crystal();

        assertTrue(MatchRulePolicy.isCrystalCombat(MatchState.IN_MATCH, rules, ArenaType.CRYSTAL));
        assertTrue(MatchRulePolicy.canUseCrystalBlock(MatchState.IN_MATCH, rules, ArenaType.CRYSTAL, true));
        assertFalse(MatchRulePolicy.isCrystalCombat(MatchState.COUNTDOWN, rules, ArenaType.CRYSTAL));
        assertFalse(MatchRulePolicy.isCrystalCombat(MatchState.IN_MATCH, KitRules.standard(), ArenaType.CRYSTAL));
        assertFalse(MatchRulePolicy.isCrystalCombat(MatchState.IN_MATCH, rules, ArenaType.GENERAL));
        assertFalse(MatchRulePolicy.canUseCrystalBlock(MatchState.IN_MATCH, rules, ArenaType.CRYSTAL, false));
    }
}
