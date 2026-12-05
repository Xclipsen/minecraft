package io.github.la.challenge.run;

import io.github.la.challenge.timer.TimerService;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.title.Title;
import org.bukkit.GameMode;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.plugin.java.JavaPlugin;

public final class DeathSpectatorListener implements Listener {
    private final JavaPlugin plugin;
    private final TimerService timer;

    public DeathSpectatorListener(JavaPlugin plugin, TimerService timer) {
        this.plugin = plugin;
        this.timer = timer;
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onLethalDamage(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player player) || player.getGameMode() == GameMode.SPECTATOR) {
            return;
        }
        if (!this.plugin.getConfig().getBoolean("death.spectator-on-lethal-damage", true)) {
            return;
        }
        if (player.getHealth() - event.getFinalDamage() > 0.0D) {
            return;
        }

        event.setCancelled(true);
        if (this.timer.isRunning()) {
            this.timer.stop();
        }
        player.setFireTicks(0);
        if (event.getCause() == EntityDamageEvent.DamageCause.VOID) {
            player.teleport(player.getWorld().getSpawnLocation());
        }
        player.setGameMode(GameMode.SPECTATOR);
        player.showTitle(Title.title(
            Component.text(this.plugin.getConfig().getString("death.title", "You died")),
            Component.empty(),
            Title.Times.times(Duration.ofMillis(250L), Duration.ofSeconds(2L), Duration.ofMillis(750L))
        ));
    }

    @EventHandler
    public void restoreSurvivalOnJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        List<String> pending = new ArrayList<>(this.plugin.getConfig().getStringList("death.restore-survival-players"));
        if (!pending.remove(player.getUniqueId().toString())) {
            return;
        }
        player.setGameMode(GameMode.SURVIVAL);
        this.plugin.getConfig().set("death.restore-survival-players", pending);
        this.plugin.saveConfig();
    }
}
