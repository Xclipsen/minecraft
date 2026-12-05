package io.github.la.challenge.run;

import org.bukkit.Bukkit;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.java.JavaPlugin;

public final class ServerFreezeService implements Listener {
    private static final String CONFIG_PATH = "presence-freeze.";

    private final JavaPlugin plugin;
    private boolean serverFrozen;
    private boolean warnedTickCommand;

    public ServerFreezeService(JavaPlugin plugin) {
        this.plugin = plugin;
    }

    public void start() {
        this.plugin.getServer().getScheduler().runTask(this.plugin, this::refreshServerFreeze);
    }

    public boolean isFrozen() {
        if (!this.plugin.getConfig().getBoolean(CONFIG_PATH + "enabled", true)) {
            return false;
        }
        return Bukkit.getOnlinePlayers().isEmpty();
    }

    public void shutdown() {
        setServerFrozen(false);
    }

    @EventHandler
    public void onPlayerJoin(PlayerJoinEvent event) {
        this.plugin.getServer().getScheduler().runTask(this.plugin, this::refreshServerFreeze);
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        this.plugin.getServer().getScheduler().runTask(this.plugin, this::refreshServerFreeze);
    }

    private void refreshServerFreeze() {
        setServerFrozen(isFrozen());
    }

    private void setServerFrozen(boolean frozen) {
        if (!this.plugin.getConfig().getBoolean(CONFIG_PATH + "freeze-server-ticks", true)) {
            frozen = false;
        }
        if (this.serverFrozen == frozen) {
            return;
        }
        String command = frozen ? "tick freeze" : "tick unfreeze";
        boolean dispatched = Bukkit.dispatchCommand(Bukkit.getConsoleSender(), command);
        if (!dispatched && !this.warnedTickCommand) {
            this.warnedTickCommand = true;
            this.plugin.getLogger().warning("Could not run server tick freeze command. Timer freeze still works.");
        }
        this.serverFrozen = frozen;
    }

}
