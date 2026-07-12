package io.github.la.challengehub;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.world.WorldLoadEvent;
import org.bukkit.plugin.java.JavaPlugin;

public final class VoidLobbyListener implements Listener {
    private static final String LOBBY_WORLD = "world";
    private static final int SPAWN_Y = 64;

    private final JavaPlugin plugin;

    public VoidLobbyListener(JavaPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onWorldLoad(WorldLoadEvent event) {
        if (isLobbyWorld(event.getWorld())) {
            ensureVoidSpawn(event.getWorld());
        }
    }

    @EventHandler
    public void onPlayerJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        this.plugin.getServer().getScheduler().runTaskLater(this.plugin, () -> {
            World world = this.plugin.getServer().getWorld(LOBBY_WORLD);
            if (world == null) {
                return;
            }
            ensureVoidSpawn(world);
            if (isLobbyWorld(player.getWorld())) {
                player.teleport(spawn(world));
            }
        }, 2L);
    }

    @EventHandler
    public void onRespawn(PlayerRespawnEvent event) {
        World world = this.plugin.getServer().getWorld(LOBBY_WORLD);
        if (world == null) {
            return;
        }
        ensureVoidSpawn(world);
        event.setRespawnLocation(spawn(world));
    }

    private static boolean isLobbyWorld(World world) {
        return LOBBY_WORLD.equals(world.getName());
    }

    public static boolean ensureVoidSpawn(World world) {
        if (world == null) {
            return false;
        }
        world.setSpawnLocation(0, SPAWN_Y, 0);
        for (int x = -3; x <= 3; x++) {
            for (int z = -3; z <= 3; z++) {
                world.getBlockAt(x, SPAWN_Y - 1, z).setType(Material.GLASS, false);
            }
        }
        return true;
    }

    private static Location spawn(World world) {
        return new Location(world, 0.5D, SPAWN_Y, 0.5D, 0.0F, 0.0F);
    }
}
