package io.github.la.challengehub;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.block.BlockFace;
import org.bukkit.block.Biome;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.MultipleFacing;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.world.WorldLoadEvent;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

public final class SakuraLobbyBuilder implements Listener {
    static final int DEFAULT_BUILD_VERSION = 1;
    private static final int MAX_PLACEMENTS = 250_000;

    private final JavaPlugin plugin;
    private final String worldName;
    private final boolean enabled;
    private final int buildVersion;
    private final int blocksPerTick;
    private final NamespacedKey buildVersionKey;
    private final Consumer<World> onComplete;
    private boolean building;
    private boolean completionNotified;

    public SakuraLobbyBuilder(JavaPlugin plugin, Consumer<World> onComplete) {
        this.plugin = plugin;
        this.worldName = plugin.getConfig().getString("lobby.world", "world");
        this.enabled = plugin.getConfig().getBoolean("lobby.build.enabled", false);
        this.buildVersion = Math.max(1, plugin.getConfig().getInt("lobby.build.version", DEFAULT_BUILD_VERSION));
        this.blocksPerTick = Math.min(8000, Math.max(250, plugin.getConfig().getInt("lobby.build.blocks-per-tick", 6000)));
        this.buildVersionKey = new NamespacedKey(plugin, "lobby_build_version");
        this.onComplete = onComplete;
    }

    @EventHandler
    public void onWorldLoad(WorldLoadEvent event) {
        if (isLobbyWorld(event.getWorld())) {
            this.plugin.getServer().getScheduler().runTaskLater(this.plugin, () -> startIfNeeded(event.getWorld()), 1L);
        }
    }

    public void startForLoadedWorld() {
        this.plugin.getServer().getScheduler().runTaskLater(this.plugin, () -> {
            World world = this.plugin.getServer().getWorld(this.worldName);
            if (world != null) {
                startIfNeeded(world);
            }
        }, 20L);
    }

    private void startIfNeeded(World world) {
        Integer installedVersion = world.getPersistentDataContainer().get(this.buildVersionKey, PersistentDataType.INTEGER);
        if (installedVersion != null && installedVersion == this.buildVersion) {
            notifyComplete(world);
            return;
        }
        if (!this.enabled || this.building) {
            return;
        }

        this.building = true;
        this.plugin.getLogger().info("Planning Sakura lobby build version " + this.buildVersion + "...");
        this.plugin.getServer().getScheduler().runTaskAsynchronously(this.plugin, () -> {
            try {
                BuildPlan plan = createPlan();
                if (plan.blocks().size() > MAX_PLACEMENTS) {
                    throw new IllegalStateException("Sakura lobby plan exceeds " + MAX_PLACEMENTS + " placements: " + plan.blocks().size());
                }
                this.plugin.getServer().getScheduler().runTask(this.plugin, () -> apply(world, plan));
            } catch (RuntimeException exception) {
                this.building = false;
                this.plugin.getLogger().severe("Could not plan Sakura lobby: " + exception.getMessage());
            }
        });
    }

    private void apply(World world, BuildPlan plan) {
        Iterator<Map.Entry<BlockPos, BlockSpec>> iterator = plan.blocks().entrySet().iterator();
        Map<BlockSpec, BlockData> blockData = new HashMap<>();
        int total = plan.blocks().size();
        int[] applied = {0};

        try {
            for (BlockSpec spec : plan.blocks().values()) {
                blockData.computeIfAbsent(spec, SakuraLobbyBuilder::createBlockData);
            }
            for (int chunkX = -4; chunkX <= 3; chunkX++) {
                for (int chunkZ = -4; chunkZ <= 3; chunkZ++) {
                    world.getChunkAt(chunkX, chunkZ);
                }
            }
        } catch (RuntimeException exception) {
            this.building = false;
            this.plugin.getLogger().severe("Could not prepare Sakura lobby blocks: " + exception.getMessage());
            return;
        }

        this.plugin.getServer().getScheduler().runTaskTimer(this.plugin, task -> {
            try {
                if (!isLobbyWorld(world)) {
                    task.cancel();
                    this.building = false;
                    return;
                }
                int batch = 0;
                long deadline = System.nanoTime() + 30_000_000L;
                while (iterator.hasNext() && batch < this.blocksPerTick && System.nanoTime() < deadline) {
                    Map.Entry<BlockPos, BlockSpec> entry = iterator.next();
                    BlockPos pos = entry.getKey();
                    BlockSpec spec = entry.getValue();
                    BlockData data = connectedBlockData(plan, pos, spec, blockData.get(spec));
                    world.getBlockAt(pos.x(), pos.y(), pos.z()).setBlockData(data, false);
                    batch++;
                    applied[0]++;
                }
                if (iterator.hasNext()) {
                    if (applied[0] % 50_000 < this.blocksPerTick) {
                        this.plugin.getLogger().info("Sakura lobby build: " + applied[0] + "/" + total + " blocks");
                    }
                    return;
                }

                task.cancel();
                applyCherryBiome(world);
                world.getPersistentDataContainer().set(this.buildVersionKey, PersistentDataType.INTEGER, this.buildVersion);
                world.save();
                this.building = false;
                notifyComplete(world);
                this.plugin.getLogger().info("Sakura lobby build complete: " + total + " blocks, version " + this.buildVersion + ".");
            } catch (RuntimeException exception) {
                task.cancel();
                this.building = false;
                this.plugin.getLogger().severe("Sakura lobby build stopped after " + applied[0] + " blocks: " + exception.getMessage());
            }
        }, 1L, 1L);
    }

    private void notifyComplete(World world) {
        if (this.completionNotified) {
            return;
        }
        this.completionNotified = true;
        this.onComplete.accept(world);
    }

    private static void applyCherryBiome(World world) {
        for (int x = -64; x <= 60; x += 4) {
            for (int y = 36; y <= 100; y += 4) {
                for (int z = -56; z <= 56; z += 4) {
                    world.setBiome(x, y, z, Biome.CHERRY_GROVE);
                }
            }
        }
    }

    private boolean isLobbyWorld(World world) {
        return world != null && this.worldName.equals(world.getName());
    }

    private static BlockData createBlockData(BlockSpec spec) {
        return spec.data() == null ? spec.material().createBlockData() : Bukkit.createBlockData(spec.data());
    }

    private static BlockData connectedBlockData(BuildPlan plan, BlockPos pos, BlockSpec spec, BlockData base) {
        BlockData data = base.clone();
        if (!(data instanceof MultipleFacing facing)) {
            return data;
        }
        setConnectedFace(plan, pos, spec.material(), facing, BlockFace.NORTH, 0, -1);
        setConnectedFace(plan, pos, spec.material(), facing, BlockFace.SOUTH, 0, 1);
        setConnectedFace(plan, pos, spec.material(), facing, BlockFace.WEST, -1, 0);
        setConnectedFace(plan, pos, spec.material(), facing, BlockFace.EAST, 1, 0);
        return facing;
    }

    private static void setConnectedFace(BuildPlan plan, BlockPos pos, Material material, MultipleFacing facing, BlockFace face, int dx, int dz) {
        if (!facing.getAllowedFaces().contains(face)) {
            return;
        }
        BlockSpec neighbor = plan.block(pos.x() + dx, pos.y(), pos.z() + dz);
        boolean connected = neighbor != null
            && neighbor.material() != Material.AIR
            && neighbor.material() != Material.WATER
            && (neighbor.material() == material || neighbor.material().isSolid());
        facing.setFace(face, connected);
    }

    static BuildPlan createPlan() {
        BuildPlan plan = new BuildPlan();
        buildTerrain(plan);
        buildSatelliteRocks(plan);
        gradeTerraces(plan);
        buildPaths(plan);
        buildPonds(plan);
        buildBridges(plan);
        buildTorii(plan);
        buildPagoda(plan);
        buildDojo(plan);
        buildCreatorShrine(plan);
        buildStationPedestals(plan);
        buildAncientCherry(plan);
        buildGardenDetails(plan);
        clearNavigation(plan);
        return plan;
    }

    private static void buildTerrain(BuildPlan plan) {
        for (int x = -59; x <= 59; x++) {
            for (int z = -54; z <= 54; z++) {
                TerrainColumn column = terrainColumn(x, z);
                if (column == null) {
                    continue;
                }
                for (int y = column.bottom(); y <= column.top(); y++) {
                    int depth = column.top() - y;
                    plan.set(x, y, z, terrainMaterial(x, y, z, depth));
                }
            }
        }

        addCrag(plan, -4, 1, 38, 59, 8, 7);
        addCrag(plan, 27, 5, 44, 59, 6, 7);
        addCrag(plan, -31, 6, 43, 59, 7, 6);
        addCrag(plan, 2, -31, 42, 59, 7, 6);
        addCrag(plan, 1, 31, 46, 59, 5, 6);
    }

    private static TerrainColumn terrainColumn(int x, int z) {
        Lobe[] lobes = {
            new Lobe(-2, 0, 39, 38, 71, 4, 0.08, 0x101),
            new Lobe(0, 31, 23, 23, 69, 3, 0.11, 0x102),
            new Lobe(1, -31, 27, 23, 70, 3, 0.09, 0x103),
            new Lobe(31, 3, 26, 27, 69, 3, 0.12, 0x104),
            new Lobe(-31, 4, 27, 25, 69, 3, 0.13, 0x105)
        };
        int top = Integer.MIN_VALUE;
        double strongestCore = 0.0D;
        for (Lobe lobe : lobes) {
            double dx = (x - lobe.x()) / (double) lobe.radiusX();
            double dz = (z - lobe.z()) / (double) lobe.radiusZ();
            double distance = Math.sqrt(dx * dx + dz * dz);
            double edge = 1.0D + lobe.roughness() * noise2(x, z, 11, lobe.salt());
            if (distance > edge) {
                continue;
            }
            double normalized = distance / edge;
            double core = Math.max(0.0D, 1.0D - normalized);
            int candidateTop = lobe.rimY()
                + (int) Math.round(lobe.crown() * (1.0D - normalized * normalized))
                + (int) Math.round(0.7D * noise2(x, z, 7, lobe.salt() + 8));
            top = Math.max(top, candidateTop);
            strongestCore = Math.max(strongestCore, core);
        }
        if (top == Integer.MIN_VALUE) {
            return null;
        }
        int thickness = 4
            + (int) Math.round(18.0D * Math.pow(strongestCore, 1.35D))
            + (int) Math.round(3.0D * Math.max(0.0D, noise2(x, z, 9, 0x700)));
        return new TerrainColumn(top - thickness, top);
    }

    private static Material terrainMaterial(int x, int y, int z, int depth) {
        double random = random01(x, y, z, 0x901);
        if (depth == 0) {
            if (random < 0.58D) {
                return Material.GRASS_BLOCK;
            }
            if (random < 0.82D) {
                return Material.MOSS_BLOCK;
            }
            if (random < 0.91D) {
                return Material.PODZOL;
            }
            return Material.COARSE_DIRT;
        }
        if (depth <= 3) {
            if (random < 0.72D) {
                return Material.DIRT;
            }
            return random < 0.91D ? Material.ROOTED_DIRT : Material.COARSE_DIRT;
        }
        if (random < 0.49D) {
            return Material.STONE;
        }
        if (random < 0.72D) {
            return Material.ANDESITE;
        }
        if (random < 0.91D) {
            return Material.TUFF;
        }
        return Material.CALCITE;
    }

    private static void addCrag(BuildPlan plan, int centerX, int centerZ, int tipY, int joinY, int radiusX, int radiusZ) {
        for (int y = tipY; y <= joinY; y++) {
            double progress = (y - tipY + 1.0D) / (joinY - tipY + 1.0D);
            double scale = Math.pow(progress, 0.68D);
            int rx = Math.max(1, (int) Math.ceil(radiusX * scale));
            int rz = Math.max(1, (int) Math.ceil(radiusZ * scale));
            for (int x = centerX - rx; x <= centerX + rx; x++) {
                for (int z = centerZ - rz; z <= centerZ + rz; z++) {
                    double q = square((x - centerX) / (radiusX * scale + 0.35D))
                        + square((z - centerZ) / (radiusZ * scale + 0.35D));
                    if (q <= 1.0D + 0.10D * noise3(x, y, z, 0x702)) {
                        plan.set(x, y, z, rockMaterial(x, y, z));
                    }
                }
            }
        }
    }

    private static void buildSatelliteRocks(BuildPlan plan) {
        addSatellite(plan, -50, -43, 69, 6, 5, 22);
        addSatellite(plan, 53, 31, 66, 6, 7, 18);
        addSatellite(plan, -54, 40, 62, 4, 5, 14);
        addSatellite(plan, 51, -44, 60, 5, 4, 15);
        addSatellite(plan, 33, 50, 58, 3, 3, 11);

        for (int y = 38; y <= 68; y++) {
            plan.set(-50, y, -48, Material.WATER);
            plan.set(-51, y, -48, Material.WATER);
        }
        for (int y = 38; y <= 65; y++) {
            plan.set(59, y, 30, Material.WATER);
            plan.set(59, y, 31, Material.WATER);
        }
    }

    private static void addSatellite(BuildPlan plan, int centerX, int centerZ, int topY, int radiusX, int radiusZ, int depth) {
        for (int y = topY - depth; y <= topY; y++) {
            double down = (topY - y) / (double) depth;
            double scale = Math.pow(Math.max(0.05D, 1.0D - down), 0.60D);
            int rx = Math.max(1, (int) Math.ceil(radiusX * scale));
            int rz = Math.max(1, (int) Math.ceil(radiusZ * scale));
            for (int x = centerX - rx; x <= centerX + rx; x++) {
                for (int z = centerZ - rz; z <= centerZ + rz; z++) {
                    double q = square((x - centerX) / (radiusX * scale + 0.2D))
                        + square((z - centerZ) / (radiusZ * scale + 0.2D));
                    if (q <= 1.0D + 0.08D * noise3(x, y, z, 0xA00 + centerX)) {
                        Material material = y == topY ? Material.MOSS_BLOCK : rockMaterial(x, y, z);
                        plan.set(x, y, z, material);
                    }
                }
            }
        }
    }

    private static Material rockMaterial(int x, int y, int z) {
        double value = random01(x, y, z, 0x777);
        if (value < 0.42D) {
            return Material.STONE;
        }
        if (value < 0.67D) {
            return Material.ANDESITE;
        }
        if (value < 0.88D) {
            return Material.TUFF;
        }
        return value < 0.95D ? Material.COBBLESTONE : Material.MOSSY_COBBLESTONE;
    }

    private static void gradeTerraces(BuildPlan plan) {
        gradeArea(plan, -12, 12, 33, 51, 72, Material.STONE_BRICKS);
        gradeArea(plan, -10, 12, -46, -22, 72, Material.POLISHED_ANDESITE);
        gradeArea(plan, 24, 53, -11, 15, 72, Material.STONE_BRICKS);
        gradeArea(plan, -52, -23, -11, 14, 72, Material.STONE_BRICKS);
    }

    private static void gradeArea(BuildPlan plan, int minX, int maxX, int minZ, int maxZ, int surfaceY, Material floor) {
        for (int x = minX; x <= maxX; x++) {
            for (int z = minZ; z <= maxZ; z++) {
                boolean edge = x == minX || x == maxX || z == minZ || z == maxZ;
                for (int y = surfaceY + 1; y <= 79; y++) {
                    plan.set(x, y, z, Material.AIR);
                }
                plan.set(x, surfaceY, z, edge ? Material.MOSSY_STONE_BRICKS : floor);
                for (int y = surfaceY - 3; y < surfaceY; y++) {
                    plan.set(x, y, z, edge ? Material.STONE_BRICKS : Material.DIRT);
                }
            }
        }
    }

    private static void buildPaths(BuildPlan plan) {
        path(plan, 2.6D, new Node(0, 49, 72), new Node(0, 39, 72), new Node(-1, 30, 73), new Node(-4, 21, 73), new Node(0, 17, 74));
        path(plan, 2.2D, new Node(0, 17, 74), new Node(-10, 14, 74), new Node(-16, 6, 74), new Node(-15, -5, 73), new Node(-9, -14, 73), new Node(0, -18, 72));
        path(plan, 2.2D, new Node(0, 17, 74), new Node(9, 14, 74), new Node(15, 7, 74), new Node(15, -4, 73), new Node(9, -14, 73), new Node(0, -18, 72));
        path(plan, 1.8D, new Node(0, -18, 72), new Node(1, -23, 72));
        path(plan, 1.8D, new Node(15, 7, 74), new Node(20, 5, 73), new Node(29, 3, 73));
        path(plan, 1.8D, new Node(-16, 6, 74), new Node(-21, 5, 73), new Node(-29, 2, 73));
    }

    private static void path(BuildPlan plan, double radius, Node... nodes) {
        for (int index = 0; index < nodes.length - 1; index++) {
            Node from = nodes[index];
            Node to = nodes[index + 1];
            int steps = Math.max(Math.abs(to.x() - from.x()), Math.abs(to.z() - from.z())) * 3;
            for (int step = 0; step <= steps; step++) {
                double progress = steps == 0 ? 0.0D : step / (double) steps;
                double centerX = lerp(from.x(), to.x(), progress);
                double centerZ = lerp(from.z(), to.z(), progress);
                int y = (int) Math.round(lerp(from.y(), to.y(), progress));
                int range = (int) Math.ceil(radius);
                for (int x = (int) Math.floor(centerX) - range; x <= (int) Math.ceil(centerX) + range; x++) {
                    for (int z = (int) Math.floor(centerZ) - range; z <= (int) Math.ceil(centerZ) + range; z++) {
                        double distance = Math.hypot(x - centerX, z - centerZ);
                        if (distance > radius) {
                            continue;
                        }
                        Material floor = distance > radius - 0.8D
                            ? (random01(x, y, z, 0xB01) < 0.5D ? Material.GRAVEL : Material.MOSS_BLOCK)
                            : pathMaterial(x, y, z);
                        plan.set(x, y, z, floor);
                        plan.set(x, y - 1, z, Material.DIRT);
                        plan.set(x, y - 2, z, Material.STONE);
                        for (int clearY = y + 1; clearY <= y + 4; clearY++) {
                            plan.set(x, clearY, z, Material.AIR);
                        }
                    }
                }
            }
        }
    }

    private static Material pathMaterial(int x, int y, int z) {
        double value = random01(x, y, z, 0xB02);
        if (value < 0.48D) {
            return Material.STONE_BRICKS;
        }
        if (value < 0.70D) {
            return Material.ANDESITE;
        }
        if (value < 0.88D) {
            return Material.MOSSY_STONE_BRICKS;
        }
        return Material.COBBLESTONE;
    }

    private static void buildPonds(BuildPlan plan) {
        pond(plan, 20, 5, 8, 10, 72, 0xC01);
        pond(plan, 23, 10, 5, 7, 72, 0xC02);
        pond(plan, -21, 4, 7, 9, 71, 0xC03);
        pond(plan, -24, 8, 4, 5, 71, 0xC04);
    }

    private static void pond(BuildPlan plan, int centerX, int centerZ, int radiusX, int radiusZ, int waterY, long salt) {
        for (int x = centerX - radiusX - 1; x <= centerX + radiusX + 1; x++) {
            for (int z = centerZ - radiusZ - 1; z <= centerZ + radiusZ + 1; z++) {
                double q = square((x - centerX) / (double) radiusX) + square((z - centerZ) / (double) radiusZ);
                if (q > 1.0D + 0.08D * noise2(x, z, 4, salt)) {
                    continue;
                }
                int bedY = waterY - 2 - (int) Math.round(2.0D * Math.max(0.0D, 1.0D - Math.sqrt(Math.max(0.0D, q))));
                Material bed = random01(x, bedY, z, salt + 20) < 0.35D ? Material.CLAY
                    : random01(x, bedY, z, salt + 21) < 0.55D ? Material.GRAVEL : Material.MUD;
                plan.set(x, bedY, z, bed);
                for (int y = bedY + 1; y <= waterY; y++) {
                    plan.set(x, y, z, Material.WATER);
                }
                for (int y = waterY + 1; y <= 78; y++) {
                    plan.set(x, y, z, Material.AIR);
                }
                if (random01(x, waterY, z, salt + 22) < 0.06D) {
                    plan.set(x, waterY + 1, z, Material.LILY_PAD);
                }
            }
        }
    }

    private static void buildBridges(BuildPlan plan) {
        for (int x = 12; x <= 29; x++) {
            int y = 73 + (int) Math.round(2.0D * Math.sin(Math.PI * (x - 12) / 17.0D));
            for (int z = 3; z <= 5; z++) {
                plan.set(x, y, z, Material.CHERRY_PLANKS);
                for (int clearY = y + 1; clearY <= y + 3; clearY++) {
                    plan.set(x, clearY, z, Material.AIR);
                }
            }
            if (x % 3 == 0 || x == 12 || x == 29) {
                plan.set(x, y + 1, 2, Material.CHERRY_FENCE);
                plan.set(x, y + 1, 6, Material.CHERRY_FENCE);
            }
            if (x % 4 == 0) {
                for (int supportY = 68; supportY < y; supportY++) {
                    plan.set(x, supportY, 4, Material.DARK_OAK_LOG);
                }
            }
        }

        Node[] west = {new Node(-14, 6, 73), new Node(-20, 5, 74), new Node(-29, 2, 73)};
        for (int index = 0; index < west.length - 1; index++) {
            Node from = west[index];
            Node to = west[index + 1];
            int steps = Math.max(Math.abs(to.x() - from.x()), Math.abs(to.z() - from.z())) * 2;
            for (int step = 0; step <= steps; step++) {
                double progress = step / (double) steps;
                int x = (int) Math.round(lerp(from.x(), to.x(), progress));
                int z = (int) Math.round(lerp(from.z(), to.z(), progress));
                int y = (int) Math.round(lerp(from.y(), to.y(), progress));
                for (int dz = -1; dz <= 1; dz++) {
                    plan.set(x, y, z + dz, Material.DARK_OAK_PLANKS);
                    for (int clearY = y + 1; clearY <= y + 3; clearY++) {
                        plan.set(x, clearY, z + dz, Material.AIR);
                    }
                }
            }
        }
    }

    private static void buildTorii(BuildPlan plan) {
        fill(plan, -8, 8, 79, 80, 38, 39, Material.RED_TERRACOTTA);
        fill(plan, -9, 9, 82, 82, 38, 39, Material.RED_TERRACOTTA);
        fill(plan, -10, 10, 83, 83, 38, 39, Material.POLISHED_BLACKSTONE);
        fill(plan, -6, -5, 73, 82, 38, 39, Material.RED_TERRACOTTA);
        fill(plan, 5, 6, 73, 82, 38, 39, Material.RED_TERRACOTTA);
        fill(plan, -7, -4, 72, 73, 37, 40, Material.POLISHED_BLACKSTONE_BRICKS);
        fill(plan, 4, 7, 72, 73, 37, 40, Material.POLISHED_BLACKSTONE_BRICKS);
        plan.set(-10, 84, 38, Material.POLISHED_BLACKSTONE);
        plan.set(-10, 84, 39, Material.POLISHED_BLACKSTONE);
        plan.set(10, 84, 38, Material.POLISHED_BLACKSTONE);
        plan.set(10, 84, 39, Material.POLISHED_BLACKSTONE);
        fill(plan, -4, 4, 73, 78, 37, 40, Material.AIR);
    }

    private static void buildPagoda(BuildPlan plan) {
        fill(plan, -9, 11, 73, 73, -44, -24, Material.POLISHED_ANDESITE);
        pagodaTier(plan, 1, -34, 6, 73, 78, 79, 9);
        pagodaTier(plan, 1, -34, 4, 82, 86, 87, 7);
        pagodaTier(plan, 1, -34, 3, 90, 92, 93, 5);
        fill(plan, 0, 2, 74, 95, -35, -33, Material.RED_TERRACOTTA);
        plan.set(1, 96, -34, Material.LIGHTNING_ROD);
    }

    private static void pagodaTier(BuildPlan plan, int centerX, int centerZ, int halfWidth, int floorY, int wallTop, int eaveY, int roofRadius) {
        fill(plan, centerX - halfWidth, centerX + halfWidth, floorY, floorY, centerZ - halfWidth, centerZ + halfWidth, Material.DARK_OAK_PLANKS);
        for (int y = floorY + 1; y <= wallTop; y++) {
            for (int x = centerX - halfWidth; x <= centerX + halfWidth; x++) {
                for (int z = centerZ - halfWidth; z <= centerZ + halfWidth; z++) {
                    boolean perimeter = x == centerX - halfWidth || x == centerX + halfWidth || z == centerZ - halfWidth || z == centerZ + halfWidth;
                    if (!perimeter) {
                        continue;
                    }
                    boolean post = (x == centerX - halfWidth || x == centerX + halfWidth)
                        && (z == centerZ - halfWidth || z == centerZ + halfWidth);
                    boolean entrance = z == centerZ + halfWidth && Math.abs(x - centerX) <= 1 && y <= floorY + 4;
                    if (entrance) {
                        plan.set(x, y, z, Material.AIR);
                    } else {
                        plan.set(x, y, z, post ? Material.RED_TERRACOTTA : Material.WHITE_TERRACOTTA);
                    }
                }
            }
        }
        for (int x = centerX - roofRadius; x <= centerX + roofRadius; x++) {
            for (int z = centerZ - roofRadius; z <= centerZ + roofRadius; z++) {
                int edgeDistance = roofRadius - Math.max(Math.abs(x - centerX), Math.abs(z - centerZ));
                if (edgeDistance < 0) {
                    continue;
                }
                int roofY = eaveY + Math.min(2, Math.max(0, (edgeDistance + 1) / 3));
                boolean outer = edgeDistance == 0;
                plan.set(x, roofY, z, outer ? Material.POLISHED_BLACKSTONE : Material.DEEPSLATE_TILES);
            }
        }
        int lanternY = eaveY - 1;
        plan.set(centerX - halfWidth, lanternY, centerZ + halfWidth, Material.LANTERN);
        plan.set(centerX + halfWidth, lanternY, centerZ + halfWidth, Material.LANTERN);
    }

    private static void buildDojo(BuildPlan plan) {
        fill(plan, 26, 51, 73, 73, -9, 13, Material.POLISHED_ANDESITE);
        fill(plan, 27, 50, 74, 74, -8, 12, Material.CHERRY_PLANKS);
        fill(plan, 31, 46, 75, 75, -4, 8, Material.BAMBOO_MOSAIC);
        for (int y = 75; y <= 81; y++) {
            for (int x = 29; x <= 48; x++) {
                for (int z = -6; z <= 10; z++) {
                    boolean perimeter = x == 29 || x == 48 || z == -6 || z == 10;
                    if (!perimeter) {
                        continue;
                    }
                    boolean post = (x == 29 || x == 48) && (z == -6 || z == 10);
                    boolean entrance = x == 29 && z >= 0 && z <= 4 && y <= 79;
                    if (entrance) {
                        plan.set(x, y, z, Material.AIR);
                    } else if (post) {
                        plan.set(x, y, z, Material.STRIPPED_DARK_OAK_LOG);
                    } else if (y == 78 || y == 79) {
                        plan.set(x, y, z, Material.WHITE_STAINED_GLASS_PANE);
                    } else {
                        plan.set(x, y, z, y <= 77 ? Material.CHERRY_PLANKS : Material.WHITE_TERRACOTTA);
                    }
                }
            }
        }
        for (int x = 26; x <= 51; x++) {
            for (int z = -9; z <= 13; z++) {
                int rise = Math.max(0, Math.min(5, (11 - Math.abs(z - 2)) / 2));
                plan.set(x, 82 + rise, z, Material.DEEPSLATE_TILES);
            }
        }
        fill(plan, 26, 51, 88, 88, 2, 2, Material.POLISHED_BLACKSTONE);
        plan.set(30, 80, -5, Material.LANTERN);
        plan.set(30, 80, 9, Material.LANTERN);
    }

    private static void buildCreatorShrine(BuildPlan plan) {
        fill(plan, -51, -25, 73, 73, -10, 13, Material.POLISHED_ANDESITE);
        fill(plan, -49, -27, 74, 74, -8, 11, Material.CHERRY_PLANKS);
        for (int y = 75; y <= 80; y++) {
            for (int x = -47; x <= -30; x++) {
                for (int z = -6; z <= 9; z++) {
                    boolean perimeter = x == -47 || x == -30 || z == -6 || z == 9;
                    if (!perimeter) {
                        continue;
                    }
                    boolean post = (x == -47 || x == -30) && (z == -6 || z == 9);
                    boolean entrance = x == -30 && z >= 0 && z <= 4 && y <= 79;
                    if (entrance) {
                        plan.set(x, y, z, Material.AIR);
                    } else if (post) {
                        plan.set(x, y, z, Material.STRIPPED_DARK_OAK_LOG);
                    } else if (y == 78) {
                        plan.set(x, y, z, Material.CHERRY_TRAPDOOR);
                    } else {
                        plan.set(x, y, z, Material.WHITE_TERRACOTTA);
                    }
                }
            }
        }
        fill(plan, -46, -44, 75, 76, 0, 4, Material.CHERRY_PLANKS);
        plan.set(-45, 77, 2, Material.LECTERN);
        plan.set(-46, 77, 1, Material.CHISELED_BOOKSHELF);
        plan.set(-46, 77, 3, Material.CHISELED_BOOKSHELF);
        for (int x = -50; x <= -26; x++) {
            for (int z = -9; z <= 12; z++) {
                int rise = Math.max(0, Math.min(4, (10 - Math.abs(z - 1)) / 2));
                plan.set(x, 81 + rise, z, Material.DEEPSLATE_TILES);
            }
        }
        fill(plan, -50, -26, 86, 86, 1, 2, Material.POLISHED_BLACKSTONE);
        plan.set(-31, 79, -5, Material.LANTERN);
        plan.set(-31, 79, 8, Material.LANTERN);
    }

    private static void buildStationPedestals(BuildPlan plan) {
        fill(plan, -2, 2, 74, 74, 20, 24, Material.POLISHED_DIORITE);
        fill(plan, -1, 1, 75, 75, 21, 23, Material.AMETHYST_BLOCK);
        plan.set(0, 75, 22, Material.SEA_LANTERN);

        fill(plan, -30, -28, 74, 74, 1, 3, Material.POLISHED_DIORITE);
        plan.set(-29, 75, 2, Material.EMERALD_BLOCK);
        fill(plan, 28, 30, 74, 74, 1, 3, Material.POLISHED_BLACKSTONE);
        plan.set(29, 75, 2, Material.GOLD_BLOCK);
    }

    private static void buildAncientCherry(BuildPlan plan) {
        capsule(plan, new Branch(-2, 74, -1, 3.2D, -3, 79, 0, 3.0D));
        capsule(plan, new Branch(-3, 79, 0, 3.0D, -1, 83, -1, 2.5D));
        capsule(plan, new Branch(-1, 83, -1, 2.5D, 0, 86, -1, 1.8D));
        capsule(plan, new Branch(0, 86, -1, 1.8D, -1, 90, 0, 1.0D));

        branchChain(plan, new Branch(-2, 81, 0, 2.2D, -8, 85, -4, 1.5D), new Branch(-8, 85, -4, 1.5D, -15, 88, -8, 0.8D));
        branchChain(plan, new Branch(-1, 83, -1, 2.1D, 6, 86, -6, 1.4D), new Branch(6, 86, -6, 1.4D, 13, 90, -9, 0.7D));
        branchChain(plan, new Branch(0, 85, -1, 1.9D, 8, 87, 4, 1.3D), new Branch(8, 87, 4, 1.3D, 14, 89, 9, 0.7D));
        branchChain(plan, new Branch(-1, 84, 0, 1.8D, -8, 87, 6, 1.2D), new Branch(-8, 87, 6, 1.2D, -14, 90, 11, 0.7D));
        branchChain(plan, new Branch(0, 86, -1, 1.7D, 1, 91, 1, 1.0D), new Branch(1, 91, 1, 1.0D, -2, 94, 2, 0.6D));

        int[][] roots = {{-14, 2}, {-10, -10}, {8, -9}, {12, 5}, {2, 12}, {-9, 10}};
        for (int[] root : roots) {
            capsule(plan, new Branch(-2, 76, -1, 2.0D, root[0], 73, root[1], 0.6D));
        }

        int[][] canopies = {
            {-14, 88, -7, 7, 4, 6}, {-7, 91, -8, 8, 4, 7}, {3, 92, -8, 9, 4, 7},
            {11, 89, -5, 7, 4, 6}, {13, 88, 5, 7, 4, 7}, {7, 91, 8, 9, 4, 7},
            {-3, 92, 8, 9, 4, 8}, {-12, 89, 8, 8, 4, 7}, {-17, 87, 1, 6, 3, 7}, {-2, 94, 0, 7, 2, 6}
        };
        for (int[] canopy : canopies) {
            leaves(plan, canopy[0], canopy[1], canopy[2], canopy[3], canopy[4], canopy[5]);
        }
    }

    private static void branchChain(BuildPlan plan, Branch... branches) {
        for (Branch branch : branches) {
            capsule(plan, branch);
        }
    }

    private static void capsule(BuildPlan plan, Branch branch) {
        int minX = (int) Math.floor(Math.min(branch.x1(), branch.x2()) - Math.max(branch.radius1(), branch.radius2()) - 1);
        int maxX = (int) Math.ceil(Math.max(branch.x1(), branch.x2()) + Math.max(branch.radius1(), branch.radius2()) + 1);
        int minY = (int) Math.floor(Math.min(branch.y1(), branch.y2()) - Math.max(branch.radius1(), branch.radius2()) - 1);
        int maxY = (int) Math.ceil(Math.max(branch.y1(), branch.y2()) + Math.max(branch.radius1(), branch.radius2()) + 1);
        int minZ = (int) Math.floor(Math.min(branch.z1(), branch.z2()) - Math.max(branch.radius1(), branch.radius2()) - 1);
        int maxZ = (int) Math.ceil(Math.max(branch.z1(), branch.z2()) + Math.max(branch.radius1(), branch.radius2()) + 1);
        double dx = branch.x2() - branch.x1();
        double dy = branch.y2() - branch.y1();
        double dz = branch.z2() - branch.z1();
        double lengthSquared = dx * dx + dy * dy + dz * dz;
        for (int x = minX; x <= maxX; x++) {
            for (int y = minY; y <= maxY; y++) {
                for (int z = minZ; z <= maxZ; z++) {
                    double progress = ((x - branch.x1()) * dx + (y - branch.y1()) * dy + (z - branch.z1()) * dz) / lengthSquared;
                    progress = Math.max(0.0D, Math.min(1.0D, progress));
                    double closestX = branch.x1() + dx * progress;
                    double closestY = branch.y1() + dy * progress;
                    double closestZ = branch.z1() + dz * progress;
                    double radius = lerp(branch.radius1(), branch.radius2(), progress);
                    double distance = Math.sqrt(square(x - closestX) + square(y - closestY) + square(z - closestZ));
                    if (distance <= radius + 0.13D * noise3(x, y, z, 0xD01)) {
                        double value = random01(x, y, z, 0xD02);
                        Material material = value < 0.62D ? Material.DARK_OAK_WOOD
                            : value < 0.87D ? Material.STRIPPED_DARK_OAK_WOOD : Material.MANGROVE_WOOD;
                        plan.set(x, y, z, material);
                    }
                }
            }
        }
    }

    private static void leaves(BuildPlan plan, int centerX, int centerY, int centerZ, int radiusX, int radiusY, int radiusZ) {
        for (int x = centerX - radiusX; x <= centerX + radiusX; x++) {
            for (int y = centerY - radiusY; y <= centerY + radiusY; y++) {
                for (int z = centerZ - radiusZ; z <= centerZ + radiusZ; z++) {
                    double q = square((x - centerX) / (double) radiusX)
                        + square((y - centerY) / (double) radiusY)
                        + square((z - centerZ) / (double) radiusZ);
                    if (q > 1.0D + 0.12D * noise3(x, y, z, 0xD03)) {
                        continue;
                    }
                    if (q >= 0.55D && random01(x, y, z, 0xD04) >= 0.78D) {
                        continue;
                    }
                    BlockSpec existing = plan.block(x, y, z);
                    if (existing != null && isWood(existing.material())) {
                        continue;
                    }
                    if (random01(x, y, z, 0xD05) < 0.08D) {
                        plan.set(x, y, z, new BlockSpec(Material.FLOWERING_AZALEA_LEAVES, "minecraft:flowering_azalea_leaves[persistent=true]"));
                    } else {
                        plan.set(x, y, z, new BlockSpec(Material.CHERRY_LEAVES, "minecraft:cherry_leaves[persistent=true]"));
                    }
                }
            }
        }
    }

    private static boolean isWood(Material material) {
        return material.name().endsWith("_LOG") || material.name().endsWith("_WOOD") || material.name().endsWith("_STEM");
    }

    private static void buildGardenDetails(BuildPlan plan) {
        int[][] lanterns = {
            {-6, 34, 72}, {6, 27, 73}, {-8, 18, 73}, {9, 17, 73}, {-7, -20, 72},
            {8, -21, 72}, {27, -2, 72}, {27, 8, 72}, {-28, -2, 72}, {-28, 8, 72}
        };
        for (int[] lantern : lanterns) {
            stoneLantern(plan, lantern[0], lantern[1], lantern[2]);
        }

        smallCherry(plan, -20, 28, topSolid(plan, -20, 28, 76));
        smallCherry(plan, 19, 29, topSolid(plan, 19, 29, 76));
        smallCherry(plan, 51, -44, 60);

        for (int x = -55; x <= -47; x += 2) {
            int z = 20 + Math.floorMod(x, 5);
            int groundY = topSolid(plan, x, z, 76);
            if (groundY > 0) {
                int height = 4 + (int) Math.floor(random01(x, groundY, z, 0xE01) * 4.0D);
                for (int y = groundY + 1; y <= groundY + height; y++) {
                    plan.set(x, y, z, Material.BAMBOO);
                }
            }
        }

        for (int x = -34; x <= 34; x++) {
            for (int z = -20; z <= 34; z++) {
                if (random01(x, 0, z, 0xE02) > 0.035D || Math.hypot(x + 2, z) > 25.0D) {
                    continue;
                }
                int groundY = topSolid(plan, x, z, 78);
                BlockSpec floor = plan.block(x, groundY, z);
                if (groundY <= 0 || floor == null || !supportsPetals(floor.material()) || plan.block(x, groundY + 1, z) != null) {
                    continue;
                }
                int amount = 1 + (int) (random01(x, groundY, z, 0xE03) * 4.0D);
                plan.set(x, groundY + 1, z, new BlockSpec(Material.PINK_PETALS, "minecraft:pink_petals[flower_amount=" + amount + "]"));
            }
        }

        boulder(plan, -12, 72, 24, 3, 2);
        boulder(plan, 13, 72, 23, 2, 2);
        boulder(plan, -18, 72, -17, 3, 2);
        boulder(plan, 20, 71, -15, 2, 2);
    }

    private static boolean supportsPetals(Material material) {
        return material == Material.GRASS_BLOCK || material == Material.MOSS_BLOCK || material == Material.DIRT
            || material == Material.PODZOL || material == Material.COARSE_DIRT;
    }

    private static void stoneLantern(BuildPlan plan, int x, int z, int groundY) {
        plan.set(x, groundY + 1, z, Material.POLISHED_ANDESITE_SLAB);
        plan.set(x, groundY + 2, z, Material.ANDESITE_WALL);
        plan.set(x, groundY + 3, z, Material.OCHRE_FROGLIGHT);
        plan.set(x, groundY + 4, z, Material.POLISHED_BLACKSTONE_SLAB);
        plan.set(x - 1, groundY + 4, z, Material.POLISHED_BLACKSTONE_SLAB);
        plan.set(x + 1, groundY + 4, z, Material.POLISHED_BLACKSTONE_SLAB);
        plan.set(x, groundY + 4, z - 1, Material.POLISHED_BLACKSTONE_SLAB);
        plan.set(x, groundY + 4, z + 1, Material.POLISHED_BLACKSTONE_SLAB);
    }

    private static void smallCherry(BuildPlan plan, int x, int z, int groundY) {
        if (groundY <= 0) {
            return;
        }
        for (int y = groundY + 1; y <= groundY + 7; y++) {
            plan.set(x, y, z, Material.DARK_OAK_LOG);
        }
        capsule(plan, new Branch(x, groundY + 5, z, 1.0D, x - 3, groundY + 8, z - 2, 0.5D));
        capsule(plan, new Branch(x, groundY + 5, z, 1.0D, x + 3, groundY + 8, z + 2, 0.5D));
        leaves(plan, x - 3, groundY + 9, z - 2, 4, 2, 4);
        leaves(plan, x + 3, groundY + 9, z + 2, 4, 2, 4);
        leaves(plan, x, groundY + 11, z, 4, 2, 4);
    }

    private static void boulder(BuildPlan plan, int centerX, int centerY, int centerZ, int radiusX, int radiusY) {
        for (int x = centerX - radiusX; x <= centerX + radiusX; x++) {
            for (int y = centerY; y <= centerY + radiusY; y++) {
                for (int z = centerZ - radiusX; z <= centerZ + radiusX; z++) {
                    double q = square((x - centerX) / (double) radiusX)
                        + square((y - centerY) / (double) radiusY)
                        + square((z - centerZ) / (double) radiusX);
                    if (q <= 1.0D) {
                        plan.set(x, y, z, random01(x, y, z, 0xE04) < 0.65D ? Material.MOSSY_COBBLESTONE : Material.ANDESITE);
                    }
                }
            }
        }
    }

    private static void clearNavigation(BuildPlan plan) {
        clearBox(plan, -3, 3, 73, 77, 45, 51);
        clearBox(plan, -4, 4, 73, 78, 37, 40);
        clearBox(plan, -31, -27, 76, 79, 0, 4);
        clearBox(plan, 27, 31, 76, 79, 0, 4);
        clearBox(plan, -1, 3, 74, 78, -25, -22);
    }

    private static void clearBox(BuildPlan plan, int minX, int maxX, int minY, int maxY, int minZ, int maxZ) {
        fill(plan, minX, maxX, minY, maxY, minZ, maxZ, Material.AIR);
    }

    private static int topSolid(BuildPlan plan, int x, int z, int maximumY) {
        for (int y = maximumY; y >= 35; y--) {
            BlockSpec spec = plan.block(x, y, z);
            if (spec != null && spec.material() != Material.AIR && spec.material() != Material.WATER && spec.material() != Material.LILY_PAD) {
                return y;
            }
        }
        return -1;
    }

    private static void fill(BuildPlan plan, int minX, int maxX, int minY, int maxY, int minZ, int maxZ, Material material) {
        for (int x = minX; x <= maxX; x++) {
            for (int y = minY; y <= maxY; y++) {
                for (int z = minZ; z <= maxZ; z++) {
                    plan.set(x, y, z, material);
                }
            }
        }
    }

    private static double noise2(int x, int z, int scale, long salt) {
        int cellX = Math.floorDiv(x, scale);
        int cellZ = Math.floorDiv(z, scale);
        double localX = Math.floorMod(x, scale) / (double) scale;
        double localZ = Math.floorMod(z, scale) / (double) scale;
        double smoothX = smooth(localX);
        double smoothZ = smooth(localZ);
        double a = random01(cellX, 0, cellZ, salt) * 2.0D - 1.0D;
        double b = random01(cellX + 1, 0, cellZ, salt) * 2.0D - 1.0D;
        double c = random01(cellX, 0, cellZ + 1, salt) * 2.0D - 1.0D;
        double d = random01(cellX + 1, 0, cellZ + 1, salt) * 2.0D - 1.0D;
        return lerp(lerp(a, b, smoothX), lerp(c, d, smoothX), smoothZ);
    }

    private static double noise3(int x, int y, int z, long salt) {
        return 0.6D * noise2(x + 3 * y, z - 2 * y, 11, salt)
            + 0.4D * noise2(x - 2 * y, z + y, 5, salt + 1);
    }

    private static double random01(int x, int y, int z, long salt) {
        long hash = 0x53414B5552413236L ^ salt;
        hash ^= (long) x * 0x9E3779B97F4A7C15L;
        hash ^= (long) y * 0xC2B2AE3D27D4EB4FL;
        hash ^= (long) z * 0x165667B19E3779F9L;
        hash = mix(hash);
        return (hash >>> 11) * 0x1.0p-53;
    }

    private static long mix(long value) {
        value = (value ^ (value >>> 30)) * 0xBF58476D1CE4E5B9L;
        value = (value ^ (value >>> 27)) * 0x94D049BB133111EBL;
        return value ^ (value >>> 31);
    }

    private static double smooth(double value) {
        return value * value * (3.0D - 2.0D * value);
    }

    private static double square(double value) {
        return value * value;
    }

    private static double lerp(double from, double to, double progress) {
        return from + (to - from) * progress;
    }

    static final class BuildPlan {
        private final Map<BlockPos, BlockSpec> blocks = new LinkedHashMap<>();

        Map<BlockPos, BlockSpec> blocks() {
            return this.blocks;
        }

        BlockSpec block(int x, int y, int z) {
            return this.blocks.get(new BlockPos(x, y, z));
        }

        void set(int x, int y, int z, Material material) {
            set(x, y, z, new BlockSpec(material, null));
        }

        void set(int x, int y, int z, BlockSpec spec) {
            this.blocks.put(new BlockPos(x, y, z), spec);
        }
    }

    record BlockPos(int x, int y, int z) {
    }

    record BlockSpec(Material material, String data) {
    }

    private record TerrainColumn(int bottom, int top) {
    }

    private record Lobe(int x, int z, int radiusX, int radiusZ, int rimY, int crown, double roughness, long salt) {
    }

    private record Node(int x, int z, int y) {
    }

    private record Branch(double x1, double y1, double z1, double radius1, double x2, double y2, double z2, double radius2) {
    }
}
