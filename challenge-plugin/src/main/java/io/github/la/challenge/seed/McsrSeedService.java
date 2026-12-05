package io.github.la.challenge.seed;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import org.bukkit.Bukkit;
import org.bukkit.HeightMap;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.PortalType;
import org.bukkit.World;
import org.bukkit.WorldCreator;
import org.bukkit.block.Block;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityPortalEvent;
import org.bukkit.event.player.PlayerPortalEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

public final class McsrSeedService implements Listener {
    private static final int[][] POOL_OFFSETS = {
        {24, 4},
        {-22, 20},
        {4, -30}
    };
    private static final int POOL_RADIUS = 4;
    private static final int SITE_SEARCH_RADIUS = 12;

    private final JavaPlugin plugin;
    private final NamespacedKey lavaGeneratedKey;
    private World overworld;
    private World nether;

    public McsrSeedService(JavaPlugin plugin) {
        this.plugin = plugin;
        this.lavaGeneratedKey = new NamespacedKey(plugin, "mcsr_lava_generated");
    }

    public void start() {
        if (!this.plugin.getConfig().getBoolean("mcsr-seed.enabled", false)) {
            return;
        }
        this.overworld = Bukkit.getWorlds().stream()
            .filter(world -> world.getEnvironment() == World.Environment.NORMAL)
            .findFirst()
            .orElse(null);
        if (this.overworld == null) {
            this.plugin.getLogger().severe("MCSR seed setup could not find the Overworld.");
            return;
        }

        if (this.plugin.getConfig().getBoolean("mcsr-seed.nether.enabled", false)) {
            this.nether = ensureIndependentNether();
        }
        if (this.plugin.getConfig().getBoolean("mcsr-seed.artificial-lava.enabled", false)) {
            scheduleArtificialLava();
        }
    }

    private World ensureIndependentNether() {
        String worldName = this.plugin.getConfig().getString("mcsr-seed.nether.world-name", "mcsr_nether");
        long seed = this.plugin.getConfig().getLong("mcsr-seed.nether.seed");
        World existing = Bukkit.getWorld(worldName);
        if (existing != null) {
            if (existing.getEnvironment() != World.Environment.NETHER) {
                this.plugin.getLogger().severe("MCSR Nether world exists with the wrong environment: " + worldName);
                return null;
            }
            if (existing.getSeed() != seed) {
                this.plugin.getLogger().severe("MCSR Nether world has seed " + existing.getSeed() + " but config requires " + seed + ".");
                return null;
            }
            return existing;
        }

        World created = new WorldCreator(worldName)
            .environment(World.Environment.NETHER)
            .seed(seed)
            .generateStructures(true)
            .createWorld();
        if (created == null) {
            this.plugin.getLogger().severe("Could not create independent MCSR Nether world: " + worldName);
            return null;
        }
        this.plugin.getLogger().info("Independent MCSR Nether ready as " + created.getKey() + " with seed " + created.getSeed() + ".");
        return created;
    }

    private void scheduleArtificialLava() {
        if (this.overworld.getPersistentDataContainer().has(this.lavaGeneratedKey, PersistentDataType.BYTE)) {
            return;
        }

        int anchorX = this.plugin.getConfig().getInt("mcsr-seed.artificial-lava.anchor-x");
        int anchorZ = this.plugin.getConfig().getInt("mcsr-seed.artificial-lava.anchor-z");
        int poolCount = Math.clamp(this.plugin.getConfig().getInt("mcsr-seed.artificial-lava.pool-count", 3), 1, POOL_OFFSETS.length);
        List<HorizontalPosition> targets = poolTargets(anchorX, anchorZ, this.overworld.getSeed(), poolCount);

        Set<Long> chunks = new LinkedHashSet<>();
        for (HorizontalPosition target : targets) {
            int minChunkX = Math.floorDiv(target.x() - SITE_SEARCH_RADIUS - POOL_RADIUS, 16);
            int maxChunkX = Math.floorDiv(target.x() + SITE_SEARCH_RADIUS + POOL_RADIUS, 16);
            int minChunkZ = Math.floorDiv(target.z() - SITE_SEARCH_RADIUS - POOL_RADIUS, 16);
            int maxChunkZ = Math.floorDiv(target.z() + SITE_SEARCH_RADIUS + POOL_RADIUS, 16);
            for (int chunkX = minChunkX; chunkX <= maxChunkX; chunkX++) {
                for (int chunkZ = minChunkZ; chunkZ <= maxChunkZ; chunkZ++) {
                    chunks.add(chunkKey(chunkX, chunkZ));
                }
            }
        }

        CompletableFuture<?>[] loads = chunks.stream()
            .map(key -> this.overworld.getChunkAtAsync(chunkX(key), chunkZ(key), true))
            .toArray(CompletableFuture[]::new);
        CompletableFuture.allOf(loads).whenComplete((ignored, throwable) -> {
            if (!this.plugin.isEnabled()) {
                return;
            }
            this.plugin.getServer().getScheduler().runTask(this.plugin, () -> {
                if (throwable != null) {
                    this.plugin.getLogger().severe("Could not load chunks for artificial lava: " + throwable.getMessage());
                    return;
                }
                generateArtificialLava(targets);
            });
        });
    }

    private void generateArtificialLava(List<HorizontalPosition> targets) {
        if (this.overworld.getPersistentDataContainer().has(this.lavaGeneratedKey, PersistentDataType.BYTE)) {
            return;
        }
        List<String> generated = new ArrayList<>();
        for (int index = 0; index < targets.size(); index++) {
            PoolSite site = findPoolSite(targets.get(index));
            buildPool(site, index);
            generated.add(site.x() + "," + site.y() + "," + site.z());
        }
        this.overworld.getPersistentDataContainer().set(this.lavaGeneratedKey, PersistentDataType.BYTE, (byte) 1);
        this.overworld.save();
        this.plugin.getLogger().info("Generated guaranteed MCSR lava pools at " + String.join(" | ", generated) + ".");
    }

    private PoolSite findPoolSite(HorizontalPosition target) {
        PoolSite best = null;
        int bestRoughness = Integer.MAX_VALUE;
        for (int dz = -SITE_SEARCH_RADIUS; dz <= SITE_SEARCH_RADIUS; dz += 4) {
            for (int dx = -SITE_SEARCH_RADIUS; dx <= SITE_SEARCH_RADIUS; dx += 4) {
                int x = target.x() + dx;
                int z = target.z() + dz;
                int minY = Integer.MAX_VALUE;
                int maxY = Integer.MIN_VALUE;
                int totalY = 0;
                boolean unsuitable = false;
                for (int sampleZ = -3; sampleZ <= 3; sampleZ += 3) {
                    for (int sampleX = -3; sampleX <= 3; sampleX += 3) {
                        Block top = this.overworld.getHighestBlockAt(x + sampleX, z + sampleZ, HeightMap.MOTION_BLOCKING_NO_LEAVES);
                        Material material = top.getType();
                        if (material.isAir() || material == Material.WATER || material == Material.LAVA || material == Material.BEDROCK) {
                            unsuitable = true;
                            break;
                        }
                        minY = Math.min(minY, top.getY());
                        maxY = Math.max(maxY, top.getY());
                        totalY += top.getY();
                    }
                    if (unsuitable) {
                        break;
                    }
                }
                if (unsuitable) {
                    continue;
                }
                int roughness = maxY - minY;
                if (roughness < bestRoughness) {
                    bestRoughness = roughness;
                    best = new PoolSite(x, Math.round(totalY / 9.0F), z);
                }
            }
        }
        if (best != null) {
            return best;
        }
        Block top = this.overworld.getHighestBlockAt(target.x(), target.z(), HeightMap.MOTION_BLOCKING_NO_LEAVES);
        return new PoolSite(target.x(), top.getY(), target.z());
    }

    private void buildPool(PoolSite site, int poolIndex) {
        for (int dz = -POOL_RADIUS; dz <= POOL_RADIUS; dz++) {
            for (int dx = -POOL_RADIUS; dx <= POOL_RADIUS; dx++) {
                int distanceSquared = dx * dx + dz * dz;
                int edgeNoise = Math.floorMod(hash(site.x() + dx, site.z() + dz, poolIndex), 5);
                boolean inside = distanceSquared <= 10 + edgeNoise;
                boolean rim = !inside && distanceSquared <= 18 + edgeNoise;
                if (!inside && !rim) {
                    continue;
                }
                int x = site.x() + dx;
                int z = site.z() + dz;
                this.overworld.getBlockAt(x, site.y() - 1, z).setType(rimMaterial(x, z, poolIndex), false);
                this.overworld.getBlockAt(x, site.y(), z).setType(inside ? Material.LAVA : rimMaterial(z, x, poolIndex), false);
                this.overworld.getBlockAt(x, site.y() + 1, z).setType(Material.AIR, false);
                this.overworld.getBlockAt(x, site.y() + 2, z).setType(Material.AIR, false);
            }
        }
    }

    private static Material rimMaterial(int x, int z, int salt) {
        return switch (Math.floorMod(hash(x, z, salt), 5)) {
            case 0 -> Material.COBBLESTONE;
            case 1 -> Material.ANDESITE;
            default -> Material.STONE;
        };
    }

    static List<HorizontalPosition> poolTargets(int anchorX, int anchorZ, long seed, int poolCount) {
        int rotations = (int) (seed & 3L);
        boolean mirror = (seed & 4L) != 0L;
        List<HorizontalPosition> result = new ArrayList<>(poolCount);
        for (int index = 0; index < poolCount; index++) {
            int x = POOL_OFFSETS[index][0];
            int z = mirror ? -POOL_OFFSETS[index][1] : POOL_OFFSETS[index][1];
            for (int rotation = 0; rotation < rotations; rotation++) {
                int previousX = x;
                x = -z;
                z = previousX;
            }
            result.add(new HorizontalPosition(anchorX + x, anchorZ + z));
        }
        return List.copyOf(result);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPlayerPortal(PlayerPortalEvent event) {
        if (event.getCause() != PlayerTeleportEvent.TeleportCause.NETHER_PORTAL || this.nether == null || this.overworld == null) {
            return;
        }
        Location target = portalTarget(event.getFrom());
        if (target != null) {
            event.setTo(target);
            event.setCanCreatePortal(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onEntityPortal(EntityPortalEvent event) {
        if (event.getPortalType() != PortalType.NETHER || this.nether == null || this.overworld == null) {
            return;
        }
        Location target = portalTarget(event.getFrom());
        if (target != null) {
            event.setTo(target);
            event.setCanCreatePortal(true);
        }
    }

    private Location portalTarget(Location from) {
        if (from.getWorld() == this.overworld) {
            return scaledLocation(from, this.nether, 1.0D / 8.0D);
        }
        if (from.getWorld() == this.nether) {
            return scaledLocation(from, this.overworld, 8.0D);
        }
        return null;
    }

    private static Location scaledLocation(Location from, World targetWorld, double scale) {
        return new Location(
            targetWorld,
            from.getX() * scale,
            from.getY(),
            from.getZ() * scale,
            from.getYaw(),
            from.getPitch()
        );
    }

    private static int hash(int x, int z, int salt) {
        int value = x * 73428767 ^ z * 912931 ^ salt * 19937;
        value ^= value >>> 16;
        return value;
    }

    private static long chunkKey(int x, int z) {
        return ((long) x << 32) | (z & 0xffffffffL);
    }

    private static int chunkX(long key) {
        return (int) (key >> 32);
    }

    private static int chunkZ(long key) {
        return (int) key;
    }

    record HorizontalPosition(int x, int z) {
    }

    private record PoolSite(int x, int y, int z) {
    }
}
