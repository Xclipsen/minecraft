package io.github.la.pvp.bot;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

final class BotActionWindupTest {
    @Test
    void requiresBothElapsedWindupAndAlignment() {
        BotActionWindup windup = new BotActionWindup(20L, 4, 10);

        assertEquals(BotActionWindup.Status.WAITING, windup.status(23L, true));
        assertEquals(BotActionWindup.Status.WAITING, windup.status(24L, false));
        assertEquals(BotActionWindup.Status.READY, windup.status(24L, true));
    }

    @Test
    void expiresWhenLookNeverConverges() {
        BotActionWindup windup = new BotActionWindup(20L, 4, 10);

        assertEquals(BotActionWindup.Status.WAITING, windup.status(34L, false));
        assertEquals(BotActionWindup.Status.EXPIRED, windup.status(35L, false));
    }
}
