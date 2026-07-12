package io.github.la.challengehub.seed;

import java.util.ArrayList;
import java.util.List;

public record SeedSearchCriteria(
    boolean village,
    boolean lavaPool,
    boolean ruinedPortal,
    boolean ocean,
    boolean goodNether,
    int spawnRadius,
    int villageRadius,
    int structureRadius,
    int lavaRadius,
    int netherRadius,
    int timeoutSeconds
) {
    public static SeedSearchCriteria defaults() {
        return new SeedSearchCriteria(false, false, false, false, false, 384, 50, 512, 256, 512, 60);
    }

    public SeedSearchCriteria withVillage(boolean value) {
        return new SeedSearchCriteria(value, this.lavaPool, this.ruinedPortal, this.ocean, this.goodNether, this.spawnRadius, this.villageRadius, this.structureRadius, this.lavaRadius, this.netherRadius, this.timeoutSeconds);
    }

    public SeedSearchCriteria withLavaPool(boolean value) {
        return new SeedSearchCriteria(this.village, value, this.ruinedPortal, this.ocean, this.goodNether, this.spawnRadius, this.villageRadius, this.structureRadius, this.lavaRadius, this.netherRadius, this.timeoutSeconds);
    }

    public SeedSearchCriteria withRuinedPortal(boolean value) {
        return new SeedSearchCriteria(this.village, this.lavaPool, value, this.ocean, this.goodNether, this.spawnRadius, this.villageRadius, this.structureRadius, this.lavaRadius, this.netherRadius, this.timeoutSeconds);
    }

    public SeedSearchCriteria withOcean(boolean value) {
        return new SeedSearchCriteria(this.village, this.lavaPool, this.ruinedPortal, value, this.goodNether, this.spawnRadius, this.villageRadius, this.structureRadius, this.lavaRadius, this.netherRadius, this.timeoutSeconds);
    }

    public SeedSearchCriteria withGoodNether(boolean value) {
        return new SeedSearchCriteria(this.village, this.lavaPool, this.ruinedPortal, this.ocean, value, this.spawnRadius, this.villageRadius, this.structureRadius, this.lavaRadius, this.netherRadius, this.timeoutSeconds);
    }

    public SeedSearchCriteria withTimeoutSeconds(int timeoutSeconds) {
        return new SeedSearchCriteria(this.village, this.lavaPool, this.ruinedPortal, this.ocean, this.goodNether, this.spawnRadius, this.villageRadius, this.structureRadius, this.lavaRadius, this.netherRadius, timeoutSeconds);
    }

    public boolean hasAnyCriterion() {
        return this.village || this.lavaPool || this.ruinedPortal || this.ocean || this.goodNether;
    }

    public SeedSearchCriteria clamped(SeedFinderConfig config) {
        return new SeedSearchCriteria(
            this.village,
            this.lavaPool,
            this.ruinedPortal,
            this.ocean,
            this.goodNether,
            clamp(this.spawnRadius, 16, config.spawnRadius()),
            clamp(this.villageRadius, 16, config.villageRadius()),
            clamp(this.structureRadius, 16, config.structureRadius()),
            clamp(this.lavaRadius, 16, config.lavaRadius()),
            clamp(this.netherRadius, 16, config.netherRadius()),
            clamp(this.timeoutSeconds, 1, config.maxTimeoutSeconds())
        );
    }

    public String activeSummary() {
        List<String> active = new ArrayList<>();
        if (this.village) {
            active.add("Village <= " + this.villageRadius + "m");
        }
        if (this.lavaPool) {
            active.add("Lava");
        }
        if (this.ruinedPortal) {
            active.add("Portal");
        }
        if (this.ocean) {
            active.add("Ocean");
        }
        if (this.goodNether) {
            active.add("Good Nether");
        }
        return active.isEmpty() ? "-" : String.join(", ", active);
    }

    public String toMetadataString() {
        return "village=" + this.village
            + ",lavaPool=" + this.lavaPool
            + ",ruinedPortal=" + this.ruinedPortal
            + ",ocean=" + this.ocean
            + ",goodNether=" + this.goodNether
            + ",spawnRadius=" + this.spawnRadius
            + ",villageRadius=" + this.villageRadius
            + ",structureRadius=" + this.structureRadius
            + ",lavaRadius=" + this.lavaRadius
            + ",netherRadius=" + this.netherRadius
            + ",timeoutSeconds=" + this.timeoutSeconds;
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }
}
