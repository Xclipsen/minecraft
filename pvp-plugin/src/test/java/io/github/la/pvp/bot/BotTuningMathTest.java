package io.github.la.pvp.bot;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

final class BotTuningMathTest {
    @Test
    void computesMinecraftLookAngles() {
        assertEquals(0.0F, BotTuningMath.lookAngles(0.0D, 0.0D, 4.0D).yaw(), 0.001F);
        assertEquals(-90.0F, BotTuningMath.lookAngles(4.0D, 0.0D, 0.0D).yaw(), 0.001F);
        assertEquals(-45.0F, BotTuningMath.lookAngles(0.0D, 4.0D, 4.0D).pitch(), 0.001F);
    }

    @Test
    void takesShortestBoundedStepAcrossYawWrap() {
        assertEquals(-175.0F, BotTuningMath.stepAngle(175.0F, -170.0F, 10.0F), 0.001F);
        assertEquals(-170.0F, BotTuningMath.stepAngle(-175.0F, -170.0F, 10.0F), 0.001F);
        assertEquals(8.0F, BotTuningMath.stepLinear(3.0F, 12.0F, 5.0F), 0.001F);
        assertEquals(-2.0F, BotTuningMath.stepLinear(3.0F, -12.0F, 5.0F), 0.001F);
    }

    @Test
    void comparesNavigationTargetsWithTolerance() {
        assertTrue(BotTuningMath.effectivelySame(1.0D, 2.0D, 3.0D, 1.4D, 2.0D, 3.0D, 0.5D));
        assertFalse(BotTuningMath.effectivelySame(1.0D, 2.0D, 3.0D, 1.6D, 2.0D, 3.0D, 0.5D));
    }
}
