package io.github.la.pvp.bot;

final class BotMovementPolicy {
    private static final double CHASE_ENTER_MARGIN = 2.0D;
    private static final double CHASE_EXIT_MARGIN = 0.75D;
    private static final double KITE_EXIT_MARGIN = 1.5D;

    private BotMovementPolicy() {
    }

    static Mode selectMode(Mode current, double distance, double desiredRange, boolean forcedRetreat, boolean rangedKite, double kiteDistance) {
        if (forcedRetreat) {
            return Mode.RETREAT;
        }
        if (rangedKite && (distance < kiteDistance || (current == Mode.RETREAT && distance < kiteDistance + KITE_EXIT_MARGIN))) {
            return Mode.RETREAT;
        }
        if (current == Mode.CHASE && distance > desiredRange + CHASE_EXIT_MARGIN) {
            return Mode.CHASE;
        }
        return distance > desiredRange + CHASE_ENTER_MARGIN ? Mode.CHASE : Mode.ORBIT;
    }

    static boolean shouldReplaceWaypoint(Mode current, Mode next, long now, long refreshAt, boolean navigating) {
        return current != next || !navigating || now >= refreshAt;
    }

    static double radialCorrection(double distance, double desiredRange) {
        return Math.max(-1.35D, Math.min(1.35D, desiredRange - distance));
    }

    enum Mode {
        SEARCH,
        CHASE,
        ORBIT,
        RETREAT
    }
}
