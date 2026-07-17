package io.github.la.pvp.arena;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EnderCrystal;
import org.bukkit.entity.Item;
import org.bukkit.entity.Projectile;
import org.bukkit.plugin.java.JavaPlugin;

public final class ArenaManager {
    private final JavaPlugin plugin;
    private final World world;
    private final GeneratedArenaBuilder builder;
    private final List<Arena> arenas = new ArrayList<>();

    public ArenaManager(JavaPlugin plugin, World world, GeneratedArenaBuilder builder) {
        this.plugin = plugin;
        this.world = world;
        this.builder = builder;
    }

    public void loadFromConfig() {
        this.arenas.clear();
        List<?> configured = this.plugin.getConfig().getList("arenas", List.of());
        for (Object value : configured) {
            if (value instanceof java.util.Map<?, ?> map) {
                Arena arena = arenaFromMap(map);
                if (arena != null) {
                    this.arenas.add(arena);
                }
            }
        }
        this.arenas.sort(Comparator.comparing(Arena::id));
        if (this.plugin.getConfig().getBoolean("world.generate-default-arenas", true)) {
            for (Arena arena : this.arenas) {
                this.builder.build(arena);
            }
        }
    }

    public List<Arena> arenas() {
        return List.copyOf(this.arenas);
    }

    public Optional<Arena> reserve(ArenaType type) {
        for (Arena arena : this.arenas) {
            if (arena.type() == type && !arena.reserved()) {
                arena.reserved(true);
                snapshot(arena);
                return Optional.of(arena);
            }
        }
        return Optional.empty();
    }

    public void release(Arena arena) {
        reset(arena);
        arena.reserved(false);
    }

    public Optional<Arena> arenaAt(Location location) {
        return this.arenas.stream().filter(arena -> arena.contains(location)).findFirst();
    }

    public void trackBlock(Arena arena, Location location) {
        arena.trackBlock(location);
    }

    public void trackEntity(Arena arena, Entity entity) {
        arena.trackEntity(entity);
    }

    private void snapshot(Arena arena) {
        arena.snapshot().clear();
        int centerX = arena.center().getBlockX();
        int centerY = arena.center().getBlockY();
        int centerZ = arena.center().getBlockZ();
        int radius = arena.radius() + 4;
        int top = arena.type() == ArenaType.MACE ? 36 : 20;
        for (int x = centerX - radius; x <= centerX + radius; x++) {
            for (int y = centerY - 2; y <= centerY + top; y++) {
                for (int z = centerZ - radius; z <= centerZ + radius; z++) {
                    Location location = new Location(this.world, x, y, z);
                    if (arena.contains(location)) {
                        Block block = this.world.getBlockAt(x, y, z);
                        arena.snapshot().put(Arena.blockLocation(location), block.getState());
                    }
                }
            }
        }
    }

    private void reset(Arena arena) {
        for (Entity entity : new ArrayList<>(arena.trackedEntities())) {
            if (entity.isValid()) {
                entity.remove();
            }
        }
        for (Entity entity : this.world.getEntities()) {
            if ((entity instanceof Item || entity instanceof Projectile || entity instanceof EnderCrystal) && arena.contains(entity.getLocation())) {
                entity.remove();
            }
        }
        for (Location location : arena.touchedBlocks()) {
            if (!arena.snapshot().containsKey(location)) {
                location.getBlock().setType(org.bukkit.Material.AIR, false);
            }
        }
        for (var entry : arena.snapshot().entrySet()) {
            entry.getValue().update(true, false);
        }
        arena.clearRuntimeTracking();
    }

    private Arena arenaFromMap(java.util.Map<?, ?> map) {
        String id = String.valueOf(map.containsKey("id") ? map.get("id") : "");
        if (id.isBlank()) {
            this.plugin.getLogger().warning("Skipping PvP arena without id.");
            return null;
        }
        ArenaType type;
        try {
            type = ArenaType.valueOf(String.valueOf(map.containsKey("type") ? map.get("type") : "GENERAL").toUpperCase(java.util.Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            this.plugin.getLogger().warning("Skipping PvP arena with invalid type: " + id);
            return null;
        }
        Location center = location(map.get("center"), 0.0F, 0.0F);
        Location spawnA = location(map.get("spawn-a"), -90.0F, 0.0F);
        Location spawnB = location(map.get("spawn-b"), 90.0F, 0.0F);
        int radius = number(map.get("radius"), 28).intValue();
        return new Arena(id, type, center, radius, spawnA, spawnB);
    }

    private Location location(Object raw, float fallbackYaw, float fallbackPitch) {
        if (raw instanceof ConfigurationSection section) {
            return new Location(
                this.world,
                section.getDouble("x", 0.5D),
                section.getDouble("y", 80.0D),
                section.getDouble("z", 0.5D),
                (float) section.getDouble("yaw", fallbackYaw),
                (float) section.getDouble("pitch", fallbackPitch)
            );
        }
        if (!(raw instanceof java.util.Map<?, ?> map)) {
            return new Location(this.world, 0.5D, 80.0D, 0.5D, fallbackYaw, fallbackPitch);
        }
        return new Location(
            this.world,
            number(map.get("x"), 0.5D).doubleValue(),
            number(map.get("y"), 80.0D).doubleValue(),
            number(map.get("z"), 0.5D).doubleValue(),
            number(map.get("yaw"), fallbackYaw).floatValue(),
            number(map.get("pitch"), fallbackPitch).floatValue()
        );
    }

    private static Number number(Object value, Number fallback) {
        if (value instanceof Number number) {
            return number;
        }
        if (value instanceof String text) {
            try {
                return Double.parseDouble(text);
            } catch (NumberFormatException ignored) {
                return fallback;
            }
        }
        return fallback;
    }
}
