package io.github.la.pvp.listener;

import org.bukkit.advancement.Advancement;
import org.bukkit.advancement.AdvancementProgress;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerAdvancementDoneEvent;
import org.bukkit.plugin.java.JavaPlugin;

public final class AdvancementListener implements Listener {
    private final JavaPlugin plugin;

    public AdvancementListener(JavaPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onAdvancementDone(PlayerAdvancementDoneEvent event) {
        event.message(null);
        Player player = event.getPlayer();
        Advancement advancement = event.getAdvancement();
        this.plugin.getServer().getScheduler().runTask(this.plugin, () -> revoke(player, advancement));
    }

    private static void revoke(Player player, Advancement advancement) {
        AdvancementProgress progress = player.getAdvancementProgress(advancement);
        for (String criteria : progress.getAwardedCriteria()) {
            progress.revokeCriteria(criteria);
        }
    }
}
