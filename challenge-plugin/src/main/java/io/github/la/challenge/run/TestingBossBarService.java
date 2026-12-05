package io.github.la.challenge.run;

import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.java.JavaPlugin;

public final class TestingBossBarService implements Listener {
    private static final String CONFIG_PATH = "testing.enabled";
    private static final Component MESSAGE = Component.text("TESTING - CHANGES WILL NOT BE SAVED");

    private final JavaPlugin plugin;
    private final BossBar bossBar = BossBar.bossBar(MESSAGE, 1.0f, BossBar.Color.RED, BossBar.Overlay.PROGRESS);

    public TestingBossBarService(JavaPlugin plugin) {
        this.plugin = plugin;
    }

    public void start() {
        if (!isEnabled()) {
            return;
        }
        Bukkit.getOnlinePlayers().forEach(player -> player.showBossBar(this.bossBar));
    }

    public void shutdown() {
        Bukkit.getOnlinePlayers().forEach(player -> player.hideBossBar(this.bossBar));
    }

    @EventHandler
    public void onPlayerJoin(PlayerJoinEvent event) {
        if (isEnabled()) {
            event.getPlayer().showBossBar(this.bossBar);
        }
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        event.getPlayer().hideBossBar(this.bossBar);
    }

    private boolean isEnabled() {
        return this.plugin.getConfig().getBoolean(CONFIG_PATH, false);
    }
}
