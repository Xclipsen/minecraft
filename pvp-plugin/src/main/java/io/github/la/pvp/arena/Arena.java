package io.github.la.pvp.arena;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import org.bukkit.Location;
import org.bukkit.block.BlockState;
import org.bukkit.entity.Entity;

public final class Arena {
    private final String id;
    private final ArenaType type;
    private final Location center;
    private final int radius;
    private final Location spawnA;
    private final Location spawnB;
    private boolean reserved;
    private final Map<Location, BlockState> snapshot = new HashMap<>();
    private final Set<Location> touchedBlocks = new HashSet<>();
    private final Set<Entity> trackedEntities = new HashSet<>();

    public Arena(String id, ArenaType type, Location center, int radius, Location spawnA, Location spawnB) {
        this.id = id;
        this.type = type;
        this.center = center;
        this.radius = radius;
        this.spawnA = spawnA;
        this.spawnB = spawnB;
    }

    public String id() {
        return this.id;
    }

    public ArenaType type() {
        return this.type;
    }

    public Location center() {
        return this.center.clone();
    }

    public int radius() {
        return this.radius;
    }

    public Location spawnA() {
        return this.spawnA.clone();
    }

    public Location spawnB() {
        return this.spawnB.clone();
    }

    public boolean reserved() {
        return this.reserved;
    }

    public void reserved(boolean reserved) {
        this.reserved = reserved;
    }

    public Map<Location, BlockState> snapshot() {
        return this.snapshot;
    }

    public void trackBlock(Location location) {
        this.touchedBlocks.add(blockLocation(location));
    }

    public Set<Location> touchedBlocks() {
        return this.touchedBlocks;
    }

    public void trackEntity(Entity entity) {
        this.trackedEntities.add(entity);
    }

    public Set<Entity> trackedEntities() {
        return this.trackedEntities;
    }

    public void clearRuntimeTracking() {
        this.snapshot.clear();
        this.touchedBlocks.clear();
        this.trackedEntities.removeIf(entity -> !entity.isValid());
        this.trackedEntities.clear();
    }

    public boolean contains(Location location) {
        if (location == null || location.getWorld() == null || !location.getWorld().equals(this.center.getWorld())) {
            return false;
        }
        double dx = location.getX() - this.center.getX();
        double dz = location.getZ() - this.center.getZ();
        double horizontal = Math.sqrt(dx * dx + dz * dz);
        return horizontal <= this.radius + 8.0D
            && location.getY() >= this.center.getY() - 12.0D
            && location.getY() <= this.center.getY() + 48.0D;
    }

    public boolean isOutOfBounds(Location location) {
        return !contains(location);
    }

    public boolean containsAction(Location location) {
        if (location == null || location.getWorld() == null || !location.getWorld().equals(this.center.getWorld())) {
            return false;
        }
        double dx = location.getX() - this.center.getX();
        double dz = location.getZ() - this.center.getZ();
        return Math.sqrt(dx * dx + dz * dz) <= this.radius + 1.5D
            && location.getY() >= this.center.getY() - 2.0D
            && location.getY() <= this.center.getY() + 36.0D;
    }

    public boolean isTouchedBlock(Location location) {
        return this.touchedBlocks.contains(blockLocation(location));
    }

    public static Location blockLocation(Location location) {
        return new Location(location.getWorld(), location.getBlockX(), location.getBlockY(), location.getBlockZ());
    }
}
