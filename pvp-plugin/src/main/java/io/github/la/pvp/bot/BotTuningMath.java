package io.github.la.pvp.bot;

final class BotTuningMath {
    private BotTuningMath() {
    }

    static Angles lookAngles(double x, double y, double z) {
        double horizontal = Math.sqrt(x * x + z * z);
        float yaw = (float) Math.toDegrees(Math.atan2(-x, z));
        float pitch = (float) Math.toDegrees(-Math.atan2(y, horizontal));
        return new Angles(normalizeDegrees(yaw), Math.max(-90.0F, Math.min(90.0F, pitch)));
    }

    static float normalizeDegrees(float degrees) {
        float normalized = degrees % 360.0F;
        if (normalized >= 180.0F) {
            normalized -= 360.0F;
        }
        if (normalized < -180.0F) {
            normalized += 360.0F;
        }
        return normalized;
    }

    static float stepAngle(float current, float target, float maximumStep) {
        float delta = normalizeDegrees(target - current);
        float bounded = Math.max(-maximumStep, Math.min(maximumStep, delta));
        return normalizeDegrees(current + bounded);
    }

    static float stepLinear(float current, float target, float maximumStep) {
        float delta = target - current;
        return current + Math.max(-maximumStep, Math.min(maximumStep, delta));
    }

    static double angularError(float currentYaw, float currentPitch, Angles target) {
        double yaw = normalizeDegrees(target.yaw() - currentYaw);
        double pitch = target.pitch() - currentPitch;
        return Math.hypot(yaw, pitch);
    }

    static boolean effectivelySame(double ax, double ay, double az, double bx, double by, double bz, double tolerance) {
        double dx = ax - bx;
        double dy = ay - by;
        double dz = az - bz;
        return dx * dx + dy * dy + dz * dz <= tolerance * tolerance;
    }

    record Angles(float yaw, float pitch) {
    }
}
