package io.github.la.challenge.timer;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class TimerFormatterTest {
    @Test
    void keepsHoursOnlyFormatBelowOneDay() {
        assertEquals("23:59:59", TimerFormatter.format(86_399L));
    }

    @Test
    void displaysDaysAfterOneDay() {
        assertEquals("1d 00:00:00", TimerFormatter.format(86_400L));
        assertEquals("2d 03:04:05", TimerFormatter.format(183_845L));
    }

    @Test
    void clampsNegativeElapsedTime() {
        assertEquals("00:00:00", TimerFormatter.format(-1L));
    }
}
