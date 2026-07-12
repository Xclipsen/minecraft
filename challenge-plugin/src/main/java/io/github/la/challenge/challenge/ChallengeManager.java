package io.github.la.challenge.challenge;

import io.github.la.challenge.timer.TimerService;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

public final class ChallengeManager {
    private final JavaPlugin plugin;
    private final TimerService timer;
    private final Map<String, Challenge> challenges = new LinkedHashMap<>();
    private final Set<String> enabled = new LinkedHashSet<>();
    private final Set<UUID> excluded = new LinkedHashSet<>();

    public ChallengeManager(JavaPlugin plugin, TimerService timer) {
        this.plugin = plugin;
        this.timer = timer;
        for (String rawUuid : plugin.getConfig().getStringList("excluded-players")) {
            try {
                this.excluded.add(UUID.fromString(rawUuid));
            } catch (IllegalArgumentException ignored) {
                plugin.getLogger().warning("Ignoring invalid excluded player UUID: " + rawUuid);
            }
        }
    }

    public void register(Challenge challenge) {
        challenge.bind(new ChallengeContext(this.plugin, this, this.timer));
        this.challenges.put(challenge.id(), challenge);
        this.plugin.getServer().getPluginManager().registerEvents(challenge, this.plugin);
        if (this.plugin.getConfig().getBoolean("challenges." + challenge.id() + ".enabled", false)) {
            this.enabled.add(challenge.id());
            challenge.onActivated();
        }
    }

    public Collection<Challenge> challenges() {
        return this.challenges.values();
    }

    public Challenge challenge(String id) {
        return this.challenges.get(id);
    }

    public boolean isEnabled(String id) {
        return this.enabled.contains(id);
    }

    public boolean settingsLocked() {
        return this.plugin.getConfig().getBoolean("commands.settings-locked", true);
    }

    public boolean toggle(String id) {
        Challenge challenge = this.challenges.get(id);
        if (challenge == null) {
            return false;
        }
        if (this.enabled.remove(id)) {
            challenge.onDeactivated();
        } else {
            this.enabled.add(id);
            challenge.onActivated();
        }
        saveState();
        return true;
    }

    public boolean isExcluded(Player player) {
        return this.excluded.contains(player.getUniqueId());
    }

    public boolean toggleExcluded(OfflinePlayer player) {
        UUID uuid = player.getUniqueId();
        boolean excludedNow;
        if (this.excluded.remove(uuid)) {
            excludedNow = false;
        } else {
            this.excluded.add(uuid);
            excludedNow = true;
        }
        saveState();
        return excludedNow;
    }

    public void disableAll() {
        for (String id : new ArrayList<>(this.enabled)) {
            Challenge challenge = this.challenges.get(id);
            if (challenge != null) {
                challenge.onDeactivated();
            }
        }
        saveState();
    }

    public void saveState() {
        for (Challenge challenge : this.challenges.values()) {
            this.plugin.getConfig().set("challenges." + challenge.id() + ".enabled", this.enabled.contains(challenge.id()));
        }
        List<String> excludedPlayers = this.excluded.stream().map(UUID::toString).toList();
        this.plugin.getConfig().set("excluded-players", excludedPlayers);
        this.plugin.saveConfig();
    }

    public Player onlinePlayer(String name) {
        return Bukkit.getPlayerExact(name);
    }
}
