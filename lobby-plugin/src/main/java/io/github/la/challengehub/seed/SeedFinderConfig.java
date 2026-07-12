package io.github.la.challengehub.seed;

import io.github.la.challengehub.controller.NetworkLayout;
import java.nio.file.Path;
import org.bukkit.plugin.java.JavaPlugin;

public record SeedFinderConfig(
    boolean enabled,
    String minecraftVersion,
    int maxConcurrentJobs,
    int defaultTimeoutSeconds,
    int maxTimeoutSeconds,
    int spawnRadius,
    int villageRadius,
    int structureRadius,
    int lavaRadius,
    int netherRadius,
    boolean lavaValidationEnabled,
    int lavaValidationMaxCandidates,
    int lavaValidationTimeoutSeconds,
    Path seedfinderBinary,
    Path validatorPluginJar
) {
    public static SeedFinderConfig fromConfig(JavaPlugin plugin, NetworkLayout layout) {
        return new SeedFinderConfig(
            plugin.getConfig().getBoolean("seedfinder.enabled", true),
            plugin.getConfig().getString("seedfinder.minecraft-version", "1.21"),
            Math.max(1, plugin.getConfig().getInt("seedfinder.max-concurrent-jobs", 1)),
            clamp(plugin.getConfig().getInt("seedfinder.default-timeout-seconds", 60), 1, 300),
            Math.max(1, plugin.getConfig().getInt("seedfinder.max-timeout-seconds", 300)),
            clamp(plugin.getConfig().getInt("seedfinder.radii.spawn", 384), 16, 4096),
            clamp(plugin.getConfig().getInt("seedfinder.radii.village", 50), 16, 512),
            clamp(plugin.getConfig().getInt("seedfinder.radii.structure", 512), 16, 8192),
            clamp(plugin.getConfig().getInt("seedfinder.radii.lava", 256), 16, 2048),
            clamp(plugin.getConfig().getInt("seedfinder.radii.nether", 512), 16, 4096),
            plugin.getConfig().getBoolean("seedfinder.lava-validation.enabled", true),
            clamp(plugin.getConfig().getInt("seedfinder.lava-validation.max-candidates", 10), 1, 32),
            clamp(plugin.getConfig().getInt("seedfinder.lava-validation.timeout-seconds", 20), 5, 120),
            layout.root().resolve("tools").resolve("seedfinder").resolve("seedfinder").normalize(),
            layout.root().resolve("tools").resolve("seed-validator").resolve("la-seed-validator.jar").normalize()
        );
    }

    public SeedSearchCriteria defaultCriteria() {
        return new SeedSearchCriteria(false, false, false, false, false, this.spawnRadius, this.villageRadius, this.structureRadius, this.lavaRadius, this.netherRadius, this.defaultTimeoutSeconds);
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }
}
