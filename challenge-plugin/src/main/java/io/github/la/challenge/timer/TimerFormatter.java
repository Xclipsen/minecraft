package io.github.la.challenge.timer;

public final class TimerFormatter {
    private static final long SECONDS_PER_MINUTE = 60L;
    private static final long SECONDS_PER_HOUR = 60L * SECONDS_PER_MINUTE;
    private static final long SECONDS_PER_DAY = 24L * SECONDS_PER_HOUR;

    private TimerFormatter() {
    }

    public static String formatWithDay(long day, long elapsedSeconds) {
        return "Day %d | %s".formatted(Math.max(1L, day), format(elapsedSeconds));
    }

    public static String format(long elapsedSeconds) {
        long remaining = Math.max(0L, elapsedSeconds);
        long days = remaining / SECONDS_PER_DAY;
        remaining %= SECONDS_PER_DAY;
        long hours = remaining / SECONDS_PER_HOUR;
        remaining %= SECONDS_PER_HOUR;
        long minutes = remaining / SECONDS_PER_MINUTE;
        long seconds = remaining % SECONDS_PER_MINUTE;

        if (days > 0L) {
            return "%dd %02d:%02d:%02d".formatted(days, hours, minutes, seconds);
        }
        return "%02d:%02d:%02d".formatted(hours, minutes, seconds);
    }
}
