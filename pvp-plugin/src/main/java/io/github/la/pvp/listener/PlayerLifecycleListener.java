package io.github.la.pvp.listener;

import io.github.la.pvp.duel.DuelInviteService;
import io.github.la.pvp.match.MatchManager;
import io.github.la.pvp.queue.QueueService;
import io.github.la.pvp.stats.StatsService;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.plugin.java.JavaPlugin;

public final class PlayerLifecycleListener implements Listener {
    private final JavaPlugin plugin;
    private final MatchManager matchManager;
    private final QueueService queueService;
    private final DuelInviteService duelInviteService;
    private final StatsService statsService;
    private final Location spawn;

    public PlayerLifecycleListener(
        JavaPlugin plugin,
        MatchManager matchManager,
        QueueService queueService,
        DuelInviteService duelInviteService,
        StatsService statsService,
        Location spawn
    ) {
        this.plugin = plugin;
        this.matchManager = matchManager;
        this.queueService = queueService;
        this.duelInviteService = duelInviteService;
        this.statsService = statsService;
        this.spawn = spawn.clone();
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        this.statsService.stats(player);
        this.plugin.getServer().getScheduler().runTaskLater(this.plugin, () -> this.matchManager.moveToSpawn(player), 1L);
    }

    @EventHandler
    public void onRespawn(PlayerRespawnEvent event) {
        Player player = event.getPlayer();
        if (this.matchManager.isPostMatch(player.getUniqueId())) {
            this.matchManager.postMatchRespawnLocation(player).ifPresent(event::setRespawnLocation);
            this.plugin.getServer().getScheduler().runTaskLater(this.plugin, () -> this.matchManager.restorePostMatchState(player), 1L);
            return;
        }
        event.setRespawnLocation(this.spawn);
        this.plugin.getServer().getScheduler().runTaskLater(this.plugin, () -> this.matchManager.moveToSpawn(player), 1L);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();
        this.queueService.leaveQueue(player, false);
        this.duelInviteService.clearPlayer(player.getUniqueId());
        this.matchManager.handleQuit(player);
        this.statsService.save();
    }
}
