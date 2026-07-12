package io.github.la.challenge.run;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import java.util.Properties;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.java.JavaPlugin;

public final class ServerFreezeService implements Listener {
    private static final String CONFIG_PATH = "presence-freeze.";

    private final JavaPlugin plugin;
    private final Optional<UUID> ownerUuid;
    private boolean serverFrozen;
    private boolean warnedTickCommand;

    public ServerFreezeService(JavaPlugin plugin) {
        this.plugin = plugin;
        this.ownerUuid = loadOwnerUuid(plugin);
    }

    public void start() {
        this.plugin.getServer().getScheduler().runTask(this.plugin, this::refreshServerFreeze);
    }

    public boolean isFrozen() {
        if (!this.plugin.getConfig().getBoolean(CONFIG_PATH + "enabled", true)) {
            return false;
        }
        if (this.ownerUuid.isPresent()) {
            return Bukkit.getPlayer(this.ownerUuid.get()) == null;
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
        boolean hasPlayers = !Bukkit.getOnlinePlayers().isEmpty();
        setServerFrozen(hasPlayers && isFrozen());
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

    private static Optional<UUID> loadOwnerUuid(JavaPlugin plugin) {
        Path metadataFile = plugin.getServer().getWorldContainer().toPath().resolve("instance.properties");
        if (!Files.isRegularFile(metadataFile)) {
            return Optional.empty();
        }

        Properties properties = new Properties();
        try (InputStream input = Files.newInputStream(metadataFile)) {
            properties.load(input);
        } catch (IOException ex) {
            plugin.getLogger().warning("Could not read instance.properties for presence freeze: " + ex.getMessage());
            return Optional.empty();
        }

        String rawUuid = properties.getProperty("ownerUuid");
        if (rawUuid == null || rawUuid.isBlank()) {
            return Optional.empty();
        }
        try {
            return Optional.of(UUID.fromString(rawUuid));
        } catch (IllegalArgumentException ex) {
            plugin.getLogger().warning("Ignoring invalid ownerUuid in instance.properties: " + rawUuid);
            return Optional.empty();
        }
    }
}
