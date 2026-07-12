package io.github.la.pvp.queue;

import io.github.la.pvp.kit.KitManager;
import io.github.la.pvp.kit.PvpKit;
import io.github.la.pvp.match.MatchManager;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Queue;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

public final class QueueService {
    private final JavaPlugin plugin;
    private final KitManager kitManager;
    private final MatchManager matchManager;
    private final boolean enabled;
    private final Map<String, ArrayDeque<UUID>> queues = new LinkedHashMap<>();
    private final Map<UUID, String> queuedPlayers = new HashMap<>();
    private final Map<String, Long> noArenaNoticeAt = new HashMap<>();
    private BukkitTask retryTask;

    public QueueService(JavaPlugin plugin, KitManager kitManager, MatchManager matchManager) {
        this.plugin = plugin;
        this.kitManager = kitManager;
        this.matchManager = matchManager;
        this.enabled = plugin.getConfig().getBoolean("queue.enabled", true);
        for (PvpKit kit : kitManager.kits()) {
            this.queues.put(kit.id(), new ArrayDeque<>());
        }
        this.retryTask = plugin.getServer().getScheduler().runTaskTimer(plugin, this::tryStartAll, 100L, 100L);
    }

    public boolean isQueued(UUID uuid) {
        return this.queuedPlayers.containsKey(uuid);
    }

    public Optional<String> queuedKit(UUID uuid) {
        return Optional.ofNullable(this.queuedPlayers.get(uuid));
    }

    public int queuedCount(String kitId) {
        Queue<UUID> queue = this.queues.get(kitId);
        return queue == null ? 0 : queue.size();
    }

    public void toggleQueue(Player player, String kitId) {
        if (!this.enabled) {
            player.sendMessage("Queue is disabled.");
            return;
        }
        Optional<PvpKit> optionalKit = this.kitManager.kit(kitId);
        if (optionalKit.isEmpty()) {
            player.sendMessage("Unknown kit: " + kitId);
            return;
        }
        if (this.matchManager.isBusy(player.getUniqueId())) {
            player.sendMessage("You are already in a match.");
            return;
        }
        String currentKit = this.queuedPlayers.get(player.getUniqueId());
        if (optionalKit.get().id().equals(currentKit)) {
            leaveQueue(player, true);
            return;
        }
        if (currentKit != null) {
            removeQueued(player.getUniqueId());
        }
        this.queues.computeIfAbsent(optionalKit.get().id(), ignored -> new ArrayDeque<>()).add(player.getUniqueId());
        this.queuedPlayers.put(player.getUniqueId(), optionalKit.get().id());
        player.sendMessage("Queued for " + optionalKit.get().displayName() + ".");
        tryStart(optionalKit.get().id(), true);
    }

    public boolean leaveQueue(Player player, boolean message) {
        boolean removed = removeQueued(player.getUniqueId());
        if (message) {
            player.sendMessage(removed ? "Left the queue." : "You are not queued.");
        }
        return removed;
    }

    public void clear() {
        if (this.retryTask != null) {
            this.retryTask.cancel();
        }
        this.queues.clear();
        this.queuedPlayers.clear();
    }

    private void tryStartAll() {
        for (String kitId : this.queues.keySet()) {
            tryStart(kitId, false);
        }
    }

    private void tryStart(String kitId, boolean notifyNoArena) {
        Optional<PvpKit> optionalKit = this.kitManager.kit(kitId);
        if (optionalKit.isEmpty()) {
            return;
        }
        ArrayDeque<UUID> queue = this.queues.get(kitId);
        if (queue == null) {
            return;
        }
        while (queue.size() >= 2) {
            Player first = nextAvailable(queue);
            Player second = nextAvailable(queue);
            if (first == null || second == null) {
                return;
            }
            this.queuedPlayers.remove(first.getUniqueId());
            this.queuedPlayers.remove(second.getUniqueId());
            boolean started = this.matchManager.startMatch(first, second, optionalKit.get());
            if (!started) {
                queue.addFirst(second.getUniqueId());
                queue.addFirst(first.getUniqueId());
                this.queuedPlayers.put(first.getUniqueId(), kitId);
                this.queuedPlayers.put(second.getUniqueId(), kitId);
                if (notifyNoArena || shouldNoticeNoArena(kitId)) {
                    first.sendMessage("No free arena for " + optionalKit.get().displayName() + " right now. You stay queued.");
                    second.sendMessage("No free arena for " + optionalKit.get().displayName() + " right now. You stay queued.");
                }
                return;
            }
        }
    }

    private Player nextAvailable(ArrayDeque<UUID> queue) {
        while (!queue.isEmpty()) {
            UUID uuid = queue.poll();
            Player player = Bukkit.getPlayer(uuid);
            if (player == null || !player.isOnline() || this.matchManager.isBusy(uuid)) {
                this.queuedPlayers.remove(uuid);
                continue;
            }
            return player;
        }
        return null;
    }

    private boolean removeQueued(UUID uuid) {
        String kitId = this.queuedPlayers.remove(uuid);
        if (kitId == null) {
            return false;
        }
        Queue<UUID> queue = this.queues.get(kitId);
        if (queue != null) {
            queue.remove(uuid);
        }
        return true;
    }

    private boolean shouldNoticeNoArena(String kitId) {
        long now = System.currentTimeMillis();
        long previous = this.noArenaNoticeAt.getOrDefault(kitId, 0L);
        if (now - previous < 20_000L) {
            return false;
        }
        this.noArenaNoticeAt.put(kitId, now);
        return true;
    }
}
