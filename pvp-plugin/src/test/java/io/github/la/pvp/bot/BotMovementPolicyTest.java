package io.github.la.pvp.bot;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

final class BotMovementPolicyTest {
    @Test
    void chaseUsesHysteresisNearDesiredRange() {
        assertEquals(
            BotMovementPolicy.Mode.CHASE,
            BotMovementPolicy.selectMode(BotMovementPolicy.Mode.CHASE, 4.0D, 3.0D, false, false, 10.0D)
        );
        assertEquals(
            BotMovementPolicy.Mode.ORBIT,
            BotMovementPolicy.selectMode(BotMovementPolicy.Mode.CHASE, 3.5D, 3.0D, false, false, 10.0D)
        );
        assertEquals(
            BotMovementPolicy.Mode.ORBIT,
            BotMovementPolicy.selectMode(BotMovementPolicy.Mode.ORBIT, 4.5D, 3.0D, false, false, 10.0D)
        );
        assertEquals(
            BotMovementPolicy.Mode.CHASE,
            BotMovementPolicy.selectMode(BotMovementPolicy.Mode.ORBIT, 5.1D, 3.0D, false, false, 10.0D)
        );
    }

    @Test
    void rangedRetreatDoesNotFlipAtSingleDistanceThreshold() {
        assertEquals(
            BotMovementPolicy.Mode.RETREAT,
            BotMovementPolicy.selectMode(BotMovementPolicy.Mode.ORBIT, 9.5D, 12.0D, false, true, 10.5D)
        );
        assertEquals(
            BotMovementPolicy.Mode.RETREAT,
            BotMovementPolicy.selectMode(BotMovementPolicy.Mode.RETREAT, 11.5D, 12.0D, false, true, 10.5D)
        );
        assertEquals(
            BotMovementPolicy.Mode.ORBIT,
            BotMovementPolicy.selectMode(BotMovementPolicy.Mode.RETREAT, 12.1D, 12.0D, false, true, 10.5D)
        );
    }

    @Test
    void forcedRetreatOverridesNormalRangeChoice() {
        assertEquals(
            BotMovementPolicy.Mode.RETREAT,
            BotMovementPolicy.selectMode(BotMovementPolicy.Mode.CHASE, 20.0D, 3.0D, true, false, 10.0D)
        );
    }

    @Test
    void committedWaypointSurvivesUntilModeChangesArrivalOrExpiry() {
        assertFalse(BotMovementPolicy.shouldReplaceWaypoint(BotMovementPolicy.Mode.ORBIT, BotMovementPolicy.Mode.ORBIT, 20L, 30L, true));
        assertTrue(BotMovementPolicy.shouldReplaceWaypoint(BotMovementPolicy.Mode.ORBIT, BotMovementPolicy.Mode.RETREAT, 20L, 30L, true));
        assertTrue(BotMovementPolicy.shouldReplaceWaypoint(BotMovementPolicy.Mode.ORBIT, BotMovementPolicy.Mode.ORBIT, 30L, 30L, true));
        assertTrue(BotMovementPolicy.shouldReplaceWaypoint(BotMovementPolicy.Mode.ORBIT, BotMovementPolicy.Mode.ORBIT, 20L, 30L, false));
    }

    @Test
    void radialCorrectionIsBounded() {
        assertEquals(1.35D, BotMovementPolicy.radialCorrection(1.0D, 4.0D), 0.0001D);
        assertEquals(-1.35D, BotMovementPolicy.radialCorrection(7.0D, 4.0D), 0.0001D);
        assertEquals(0.5D, BotMovementPolicy.radialCorrection(3.5D, 4.0D), 0.0001D);
    }
}
