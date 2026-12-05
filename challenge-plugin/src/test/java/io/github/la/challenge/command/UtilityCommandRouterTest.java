package io.github.la.challenge.command;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

final class UtilityCommandRouterTest {
    @Test
    void calculatesRecentTickStatisticsInMilliseconds() {
        long[] tickTimes = {10_000_000L, 20_000_000L, 30_000_000L};

        assertEquals(20.0D, UtilityCommandRouter.averageMilliseconds(tickTimes), 0.000_001D);
        assertEquals(30.0D, UtilityCommandRouter.peakMilliseconds(tickTimes), 0.000_001D);
    }

    @Test
    void formatsUptimeWithDays() {
        assertEquals("2d 03h 04m", UtilityCommandRouter.formatDuration((2L * 86_400L + 3L * 3_600L + 4L * 60L) * 1000L));
    }
}
