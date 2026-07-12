package io.github.la.pvp.stats;

import java.io.File;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

public final class StatsService {
    private final JavaPlugin plugin;
    private final boolean enabled;
    private final File file;
    private final Map<UUID, PlayerStats> stats = new LinkedHashMap<>();

    public StatsService(JavaPlugin plugin) {
        this.plugin = plugin;
        this.enabled = plugin.getConfig().getBoolean("stats.enabled", true);
        this.file = new File(plugin.getDataFolder(), plugin.getConfig().getString("stats.file", "stats.yml"));
        load();
    }

    public PlayerStats stats(Player player) {
        PlayerStats playerStats = stats(player.getUniqueId(), player.getName());
        playerStats.name(player.getName());
        return playerStats;
    }

    public PlayerStats stats(UUID uuid, String name) {
        return this.stats.computeIfAbsent(uuid, ignored -> new PlayerStats(name == null || name.isBlank() ? "Unknown" : name));
    }

    public Optional<Map.Entry<UUID, PlayerStats>> findByName(String name) {
        if (name == null || name.isBlank()) {
            return Optional.empty();
        }
        return this.stats.entrySet().stream()
            .filter(entry -> entry.getValue().name().equalsIgnoreCase(name))
            .findFirst();
    }

    public void recordResult(Player winner, Player loser, boolean killAndDeath) {
        if (!this.enabled) {
            return;
        }
        stats(winner).recordWin(killAndDeath);
        stats(loser).recordLoss(killAndDeath);
        save();
    }

    public void load() {
        this.stats.clear();
        if (!this.enabled || !this.file.isFile()) {
            return;
        }
        YamlConfiguration config = YamlConfiguration.loadConfiguration(this.file);
        ConfigurationSection players = config.getConfigurationSection("players");
        if (players == null) {
            return;
        }
        for (String key : players.getKeys(false)) {
            try {
                UUID uuid = UUID.fromString(key);
                PlayerStats playerStats = new PlayerStats(players.getString(key + ".name", "Unknown"));
                playerStats.wins(players.getInt(key + ".wins", 0));
                playerStats.losses(players.getInt(key + ".losses", 0));
                playerStats.kills(players.getInt(key + ".kills", 0));
                playerStats.deaths(players.getInt(key + ".deaths", 0));
                playerStats.streak(players.getInt(key + ".streak", 0));
                playerStats.bestStreak(players.getInt(key + ".best-streak", 0));
                this.stats.put(uuid, playerStats);
            } catch (IllegalArgumentException ignored) {
                this.plugin.getLogger().warning("Skipping invalid PvP stats UUID: " + key);
            }
        }
    }

    public void save() {
        if (!this.enabled) {
            return;
        }
        YamlConfiguration config = new YamlConfiguration();
        for (var entry : this.stats.entrySet()) {
            String path = "players." + entry.getKey();
            PlayerStats playerStats = entry.getValue();
            config.set(path + ".name", playerStats.name());
            config.set(path + ".wins", playerStats.wins());
            config.set(path + ".losses", playerStats.losses());
            config.set(path + ".kills", playerStats.kills());
            config.set(path + ".deaths", playerStats.deaths());
            config.set(path + ".streak", playerStats.streak());
            config.set(path + ".best-streak", playerStats.bestStreak());
        }
        try {
            if (!this.plugin.getDataFolder().isDirectory() && !this.plugin.getDataFolder().mkdirs()) {
                this.plugin.getLogger().warning("Could not create PvP data folder: " + this.plugin.getDataFolder());
            }
            config.save(this.file);
        } catch (IOException exception) {
            this.plugin.getLogger().warning("Could not save PvP stats: " + exception.getMessage());
        }
    }
}
