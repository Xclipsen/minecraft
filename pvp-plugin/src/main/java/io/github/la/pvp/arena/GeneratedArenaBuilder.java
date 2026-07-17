package io.github.la.pvp.arena;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.plugin.java.JavaPlugin;

public final class GeneratedArenaBuilder {
    private final JavaPlugin plugin;

    public GeneratedArenaBuilder(JavaPlugin plugin) {
        this.plugin = plugin;
    }

    public void ensureSpawnPlatform(Location spawn) {
        World world = spawn.getWorld();
        if (world == null) {
            return;
        }
        int floorY = spawn.getBlockY() - 1;
        for (int x = -8; x <= 8; x++) {
            for (int z = -8; z <= 8; z++) {
                Material material = Math.abs(x) == 8 || Math.abs(z) == 8 ? Material.LIGHT_BLUE_STAINED_GLASS : Material.WHITE_STAINED_GLASS;
                world.getBlockAt(x, floorY, z).setType(material, false);
            }
        }
        world.getBlockAt(0, floorY + 1, 0).setType(Material.AIR, false);
        world.setSpawnLocation(spawn);
    }

    public void build(Arena arena) {
        World world = arena.center().getWorld();
        if (world == null) {
            this.plugin.getLogger().warning("Cannot build arena without world: " + arena.id());
            return;
        }
        int centerX = arena.center().getBlockX();
        int centerY = arena.center().getBlockY();
        int centerZ = arena.center().getBlockZ();
        int radius = arena.radius();
        Material floor = floorMaterial(arena.type());
        Material accent = accentMaterial(arena.type());
        Material border = borderMaterial(arena.type());

        for (int x = -radius - 2; x <= radius + 2; x++) {
            for (int z = -radius - 2; z <= radius + 2; z++) {
                double distance = Math.sqrt((double) x * x + (double) z * z);
                Block floorBlock = world.getBlockAt(centerX + x, centerY, centerZ + z);
                if (distance <= radius) {
                    floorBlock.setType((Math.abs(x) % 7 == 0 || Math.abs(z) % 7 == 0) ? accent : floor, false);
                    clearColumn(world, centerX + x, centerY + 1, centerZ + z, arena.type() == ArenaType.MACE ? 34 : 18);
                } else if (distance <= radius + 1.5D) {
                    floorBlock.setType(border, false);
                    world.getBlockAt(centerX + x, centerY + 1, centerZ + z).setType(border, false);
                } else {
                    floorBlock.setType(Material.AIR, false);
                }
            }
        }

        if (arena.type() == ArenaType.MACE) {
            buildMacePillars(world, centerX, centerY, centerZ, radius);
        }
        if (arena.type() == ArenaType.UHC) {
            buildUhcCover(world, centerX, centerY, centerZ);
        }
        if (arena.type() == ArenaType.RANGED) {
            buildRangedCover(world, centerX, centerY, centerZ);
        }
        if (arena.type() == ArenaType.CRYSTAL) {
            buildCrystalPads(world, centerX, centerY, centerZ);
        }
    }

    private static void clearColumn(World world, int x, int y, int z, int height) {
        for (int offset = 0; offset <= height; offset++) {
            world.getBlockAt(x, y + offset, z).setType(Material.AIR, false);
        }
    }

    private static void buildMacePillars(World world, int centerX, int centerY, int centerZ, int radius) {
        for (int[] offset : new int[][] {{-radius / 2, -radius / 2}, {radius / 2, radius / 2}, {-radius / 2, radius / 2}, {radius / 2, -radius / 2}}) {
            for (int y = 1; y <= 9; y++) {
                world.getBlockAt(centerX + offset[0], centerY + y, centerZ + offset[1]).setType(Material.POLISHED_ANDESITE, false);
            }
            world.getBlockAt(centerX + offset[0], centerY + 10, centerZ + offset[1]).setType(Material.SLIME_BLOCK, false);
        }
        for (int[] pillar : new int[][] {{0, 0, 4}, {-7, 0, 7}, {7, 0, 7}, {0, -7, 10}, {0, 7, 10}}) {
            for (int y = 1; y <= pillar[2]; y++) {
                world.getBlockAt(centerX + pillar[0], centerY + y, centerZ + pillar[1]).setType(Material.POLISHED_ANDESITE, false);
            }
            world.getBlockAt(centerX + pillar[0], centerY + pillar[2] + 1, centerZ + pillar[1]).setType(Material.SLIME_BLOCK, false);
        }
    }

    private static void buildUhcCover(World world, int centerX, int centerY, int centerZ) {
        for (int[] offset : new int[][] {{-9, -6}, {-9, 6}, {9, -6}, {9, 6}}) {
            for (int y = 1; y <= 2; y++) {
                world.getBlockAt(centerX + offset[0], centerY + y, centerZ + offset[1]).setType(Material.COBBLESTONE, false);
            }
        }
    }

    private static void buildRangedCover(World world, int centerX, int centerY, int centerZ) {
        for (int[] cover : new int[][] {{-10, -5, 0}, {-10, 5, 0}, {10, -5, 0}, {10, 5, 0}, {0, -9, 1}, {0, 9, 1}}) {
            for (int width = -2; width <= 2; width++) {
                for (int y = 1; y <= 3; y++) {
                    int x = cover[2] == 0 ? cover[0] : cover[0] + width;
                    int z = cover[2] == 0 ? cover[1] + width : cover[1];
                    Material material = y == 3 ? Material.SMOOTH_STONE_SLAB : Material.POLISHED_DEEPSLATE;
                    world.getBlockAt(centerX + x, centerY + y, centerZ + z).setType(material, false);
                }
            }
        }
    }

    private static void buildCrystalPads(World world, int centerX, int centerY, int centerZ) {
        for (int[] offset : new int[][] {{-10, 0}, {10, 0}, {0, -10}, {0, 10}, {-6, -6}, {-6, 6}, {6, -6}, {6, 6}}) {
            world.getBlockAt(centerX + offset[0], centerY, centerZ + offset[1]).setType(Material.OBSIDIAN, false);
        }
    }

    private static Material floorMaterial(ArenaType type) {
        return switch (type) {
            case GENERAL -> Material.SMOOTH_STONE;
            case UHC -> Material.STONE;
            case RANGED -> Material.SMOOTH_STONE;
            case MACE -> Material.POLISHED_ANDESITE;
            case CRYSTAL -> Material.POLISHED_BLACKSTONE;
        };
    }

    private static Material accentMaterial(ArenaType type) {
        return switch (type) {
            case GENERAL -> Material.POLISHED_DEEPSLATE;
            case UHC -> Material.MOSSY_COBBLESTONE;
            case RANGED -> Material.TUFF_BRICKS;
            case MACE -> Material.CUT_COPPER;
            case CRYSTAL -> Material.CRYING_OBSIDIAN;
        };
    }

    private static Material borderMaterial(ArenaType type) {
        return switch (type) {
            case GENERAL -> Material.LIGHT_GRAY_STAINED_GLASS;
            case UHC -> Material.GREEN_STAINED_GLASS;
            case RANGED -> Material.CYAN_STAINED_GLASS;
            case MACE -> Material.YELLOW_STAINED_GLASS;
            case CRYSTAL -> Material.PURPLE_STAINED_GLASS;
        };
    }
}
