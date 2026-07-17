package io.github.la.pvp.bot;

import java.util.Locale;
import org.bukkit.Material;

public enum BotDifficulty {
    EASY(Material.LIME_WOOL, 0.82F, 14, 9.0D),
    NORMAL(Material.YELLOW_WOOL, 1.0F, 9, 4.5D),
    HARD(Material.RED_WOOL, 1.16F, 6, 1.8D);

    private final Material icon;
    private final float speed;
    private final int reactionTicks;
    private final double aimErrorDegrees;

    BotDifficulty(Material icon, float speed, int reactionTicks, double aimErrorDegrees) {
        this.icon = icon;
        this.speed = speed;
        this.reactionTicks = reactionTicks;
        this.aimErrorDegrees = aimErrorDegrees;
    }

    public Material icon() {
        return this.icon;
    }

    public float speed() {
        return this.speed;
    }

    public int reactionTicks() {
        return this.reactionTicks;
    }

    public double aimErrorDegrees() {
        return this.aimErrorDegrees;
    }

    public String displayName() {
        String lower = name().toLowerCase(Locale.ROOT);
        return Character.toUpperCase(lower.charAt(0)) + lower.substring(1);
    }
}
