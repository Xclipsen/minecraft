package io.github.la.seedvalidator;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.Levelled;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

public final class LaSeedValidatorPlugin extends JavaPlugin {
    private BukkitTask scanTask;
    private BukkitTask timeoutTask;

    @Override
    public void onEnable() {
        Path output = Path.of(System.getProperty("la.seedvalidator.output", "result.json")).toAbsolutePath().normalize();
        int radius = intProperty("la.seedvalidator.radius", 256, 16, 2048);
        int timeoutSeconds = intProperty("la.seedvalidator.timeoutSeconds", 90, 5, 600);

        this.timeoutTask = getServer().getScheduler().runTaskLater(this, () -> finish(output, false, null, "timeout"), timeoutSeconds * 20L);
        getServer().getScheduler().runTask(this, () -> startScan(output, radius));
    }

    @Override
    public void onDisable() {
        if (this.scanTask != null) {
            this.scanTask.cancel();
        }
        if (this.timeoutTask != null) {
            this.timeoutTask.cancel();
        }
    }

    private void startScan(Path output, int radius) {
        World world = Bukkit.getWorld("world");
        if (world == null && !Bukkit.getWorlds().isEmpty()) {
            world = Bukkit.getWorlds().get(0);
        }
        if (world == null) {
            finish(output, false, null, "world unavailable");
            return;
        }

        world.setAutoSave(false);
        LavaScan scan = new LavaScan(world, world.getSpawnLocation(), radius, output);
        this.scanTask = getServer().getScheduler().runTaskTimer(this, scan, 1L, 1L);
    }

    private void finish(Path output, boolean success, LavaMatch match, String message) {
        if (this.scanTask != null) {
            this.scanTask.cancel();
            this.scanTask = null;
        }
        if (this.timeoutTask != null) {
            this.timeoutTask.cancel();
            this.timeoutTask = null;
        }
        try {
            Files.createDirectories(output.getParent());
            Files.writeString(output, json(success, match, message));
        } catch (IOException exception) {
            getLogger().warning("Could not write validator result: " + exception.getMessage());
        }
        getServer().getScheduler().runTaskLater(this, Bukkit::shutdown, 20L);
    }

    private static String json(boolean success, LavaMatch match, String message) {
        if (!success || match == null) {
            return "{\"success\":false,\"message\":\"" + escape(message == null ? "no match" : message) + "\"}\n";
        }
        return "{\"success\":true,\"x\":" + match.x()
            + ",\"y\":" + match.y()
            + ",\"z\":" + match.z()
            + ",\"distance\":" + String.format(java.util.Locale.ROOT, "%.2f", match.distance())
            + ",\"clusterSize\":" + match.clusterSize()
            + "}\n";
    }

    private static String escape(String value) {
        return value.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    private static int intProperty(String key, int fallback, int min, int max) {
        String raw = System.getProperty(key);
        if (raw == null || raw.isBlank()) {
            return fallback;
        }
        try {
            int parsed = Integer.parseInt(raw);
            return Math.max(min, Math.min(max, parsed));
        } catch (NumberFormatException ignored) {
            return fallback;
        }
    }

    private final class LavaScan implements Runnable {
        private static final int CHUNKS_PER_TICK = 96;
        private final World world;
        private final Location spawn;
        private final int radius;
        private final int radiusSquared;
        private final Path output;
        private final List<ChunkPos> chunks;
        private final Set<BlockKey> visited = new HashSet<>();
        private int index;

        private LavaScan(World world, Location spawn, int radius, Path output) {
            this.world = world;
            this.spawn = spawn;
            this.radius = radius;
            this.radiusSquared = radius * radius;
            this.output = output;
            this.chunks = chunksAround(spawn, radius);
        }

        @Override
        public void run() {
            for (int scanned = 0; scanned < CHUNKS_PER_TICK && this.index < this.chunks.size(); scanned++) {
                ChunkPos chunkPos = this.chunks.get(this.index++);
                Chunk chunk = this.world.getChunkAt(chunkPos.x(), chunkPos.z());
                LavaMatch match = scanChunk(chunk);
                if (match != null) {
                    finish(this.output, true, match, null);
                    return;
                }
            }
            if (this.index >= this.chunks.size()) {
                finish(this.output, false, null, "no exposed surface lava pool in radius " + this.radius);
            }
        }

        private LavaMatch scanChunk(Chunk chunk) {
            int minX = chunk.getX() << 4;
            int minZ = chunk.getZ() << 4;
            for (int localX = 0; localX < 16; localX++) {
                int x = minX + localX;
                for (int localZ = 0; localZ < 16; localZ++) {
                    int z = minZ + localZ;
                    if (!withinRadius(x, z)) {
                        continue;
                    }
                    int surfaceY = this.world.getHighestBlockYAt(x, z);
                    int minY = Math.max(this.world.getMinHeight(), surfaceY - 8);
                    int maxY = Math.min(this.world.getMaxHeight() - 1, surfaceY + 1);
                    for (int y = maxY; y >= minY; y--) {
                        BlockKey key = new BlockKey(x, y, z);
                        if (this.visited.contains(key) || !isLavaSource(this.world.getBlockAt(x, y, z))) {
                            continue;
                        }
                        LavaMatch match = scanCluster(key);
                        if (match != null) {
                            return match;
                        }
                    }
                }
            }
            return null;
        }

        private LavaMatch scanCluster(BlockKey start) {
            ArrayDeque<BlockKey> queue = new ArrayDeque<>();
            List<BlockKey> cluster = new ArrayList<>();
            queue.add(start);
            this.visited.add(start);
            BlockKey top = start;

            while (!queue.isEmpty() && cluster.size() <= 256) {
                BlockKey current = queue.removeFirst();
                cluster.add(current);
                if (current.y() > top.y()) {
                    top = current;
                }
                for (BlockKey neighbor : current.neighbors()) {
                    if (neighbor.y() < this.world.getMinHeight() || neighbor.y() >= this.world.getMaxHeight()
                        || this.visited.contains(neighbor) || !withinRadius(neighbor.x(), neighbor.z())) {
                        continue;
                    }
                    this.visited.add(neighbor);
                    if (isLavaSource(this.world.getBlockAt(neighbor.x(), neighbor.y(), neighbor.z()))) {
                        queue.addLast(neighbor);
                    }
                }
            }

            if (cluster.size() < 6) {
                return null;
            }
            if (!hasSkyAccess(top)) {
                return null;
            }
            double distance = distance(top.x(), top.z());
            return new LavaMatch(top.x(), top.y(), top.z(), distance, cluster.size());
        }

        private boolean hasSkyAccess(BlockKey block) {
            for (int y = block.y() + 1; y < this.world.getMaxHeight(); y++) {
                if (!this.world.getBlockAt(block.x(), y, block.z()).getType().isAir()) {
                    return false;
                }
            }
            return true;
        }

        private boolean withinRadius(int x, int z) {
            double dx = x - this.spawn.getX();
            double dz = z - this.spawn.getZ();
            return dx * dx + dz * dz <= this.radiusSquared;
        }

        private double distance(int x, int z) {
            double dx = x - this.spawn.getX();
            double dz = z - this.spawn.getZ();
            return Math.sqrt(dx * dx + dz * dz);
        }

        private static boolean isLavaSource(Block block) {
            if (block.getType() != Material.LAVA) {
                return false;
            }
            return block.getBlockData() instanceof Levelled levelled && levelled.getLevel() == 0;
        }

        private static List<ChunkPos> chunksAround(Location spawn, int radius) {
            int chunkRadius = (int) Math.ceil(radius / 16.0D) + 1;
            int centerX = spawn.getBlockX() >> 4;
            int centerZ = spawn.getBlockZ() >> 4;
            List<ChunkPos> result = new ArrayList<>();
            for (int x = centerX - chunkRadius; x <= centerX + chunkRadius; x++) {
                for (int z = centerZ - chunkRadius; z <= centerZ + chunkRadius; z++) {
                    result.add(new ChunkPos(x, z));
                }
            }
            result.sort((left, right) -> Double.compare(
                chunkDistanceSquared(left, centerX, centerZ),
                chunkDistanceSquared(right, centerX, centerZ)
            ));
            return result;
        }

        private static double chunkDistanceSquared(ChunkPos chunk, int centerX, int centerZ) {
            double dx = chunk.x() - centerX;
            double dz = chunk.z() - centerZ;
            return dx * dx + dz * dz;
        }
    }

    private record ChunkPos(int x, int z) {
    }

    private record BlockKey(int x, int y, int z) {
        List<BlockKey> neighbors() {
            return List.of(
                new BlockKey(this.x + 1, this.y, this.z),
                new BlockKey(this.x - 1, this.y, this.z),
                new BlockKey(this.x, this.y + 1, this.z),
                new BlockKey(this.x, this.y - 1, this.z),
                new BlockKey(this.x, this.y, this.z + 1),
                new BlockKey(this.x, this.y, this.z - 1)
            );
        }
    }

    private record LavaMatch(int x, int y, int z, double distance, int clusterSize) {
    }
}
