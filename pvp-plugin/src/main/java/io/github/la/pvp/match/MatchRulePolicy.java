package io.github.la.pvp.match;

import io.github.la.pvp.arena.ArenaType;
import io.github.la.pvp.kit.KitRules;
import org.bukkit.Material;

final class MatchRulePolicy {
    private MatchRulePolicy() {
    }

    static boolean canPlace(MatchState state, KitRules rules, boolean inBounds, boolean sameWorld, Material material) {
        return state == MatchState.IN_MATCH && inBounds && sameWorld && rules.placeableBlocks().contains(material);
    }

    static boolean canBreak(MatchState state, KitRules rules, boolean inBounds, boolean touched, Material material) {
        return state == MatchState.IN_MATCH && inBounds && touched && rules.breakableBlocks().contains(material);
    }

    static boolean canFillBucket(MatchState state, KitRules rules, boolean inBounds, Material sourceMaterial) {
        return state == MatchState.IN_MATCH && inBounds && rules.bucketSources().contains(sourceMaterial);
    }

    static boolean isCrystalCombat(MatchState state, KitRules rules, ArenaType arenaType) {
        return state == MatchState.IN_MATCH && rules.crystalCombat() && arenaType == ArenaType.CRYSTAL;
    }

    static boolean canUseCrystalBlock(MatchState state, KitRules rules, ArenaType arenaType, boolean inBounds) {
        return isCrystalCombat(state, rules, arenaType) && inBounds;
    }
}
