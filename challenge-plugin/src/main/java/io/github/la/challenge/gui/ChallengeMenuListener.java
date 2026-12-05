package io.github.la.challenge.gui;

import io.github.la.challenge.challenge.Challenge;
import io.github.la.challenge.challenge.ChallengeManager;
import io.github.la.challenge.timer.TimerService;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.plugin.java.JavaPlugin;

public final class ChallengeMenuListener implements Listener {
    private final JavaPlugin plugin;
    private final ChallengeManager manager;
    private final TimerService timer;
    private final Map<UUID, Long> clickDebounce = new ConcurrentHashMap<>();

    public ChallengeMenuListener(JavaPlugin plugin, ChallengeManager manager, TimerService timer) {
        this.plugin = plugin; this.manager = manager; this.timer = timer;
    }

    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        if (event.getInventory().getHolder() instanceof ChallengeTimerResetMenu confirm) {
            event.setCancelled(true);
            if (!(event.getWhoClicked() instanceof Player player) || !canManage(player) || !acceptClick(player)) return;
            if (event.getRawSlot() == 11) player.openInventory(new ChallengeMenu(this.manager, this.timer).inventory());
            if (event.getRawSlot() == 15) {
                this.timer.reset();
                Bukkit.broadcastMessage("Timer reset by " + player.getName() + ".");
                player.openInventory(new ChallengeMenu(this.manager, this.timer).inventory());
            }
            return;
        }
        if (!(event.getInventory().getHolder() instanceof ChallengeMenu menu)) return;
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player)) return;
        ChallengeMenu.Action action = menu.action(event.getRawSlot());
        if (action == null || !acceptClick(player)) return;
        if (!canManage(player)) {
            player.sendMessage("Only this server's owner can change challenge controls.");
            return;
        }
        boolean timerReadOnly = this.plugin.getConfig().getBoolean("management.timer-read-only", false);
        switch (action.type()) {
            case TIMER_START -> { if (timerReadOnly) readOnly(player); else { this.timer.start(); broadcast("Timer started."); } }
            case TIMER_PAUSE -> { if (timerReadOnly) readOnly(player); else { this.timer.pause(); broadcast("Timer paused."); } }
            case TIMER_RESUME -> {
                if (timerReadOnly) readOnly(player); else {
                    if (player.getGameMode() == GameMode.SPECTATOR) player.setGameMode(GameMode.SURVIVAL);
                    this.timer.resume(); broadcast("Timer resumed.");
                }
            }
            case TIMER_STOP -> { if (timerReadOnly) readOnly(player); else { this.timer.stop(); broadcast("Timer stopped."); } }
            case TIMER_RESET -> { if (timerReadOnly) readOnly(player); else { player.openInventory(new ChallengeTimerResetMenu().inventory()); return; } }
            case TOGGLE_CHALLENGE -> {
                if (this.manager.settingsLocked()) { player.sendMessage("Challenge settings are locked on this server."); break; }
                this.manager.toggle(action.value());
                Challenge challenge = this.manager.challenge(action.value());
                player.sendMessage(challenge.displayName() + " is now " + (this.manager.isEnabled(action.value()) ? "enabled" : "disabled") + ".");
            }
            case TOGGLE_EXCLUDED -> {
                if (this.manager.settingsLocked()) { player.sendMessage("Player exclusions are locked on this server."); break; }
                OfflinePlayer target = Bukkit.getOfflinePlayer(UUID.fromString(action.value()));
                boolean excluded = this.manager.toggleExcluded(target);
                player.sendMessage((target.getName() == null ? target.getUniqueId() : target.getName()) + " is now " + (excluded ? "excluded" : "included") + ".");
            }
        }
        menu.render();
    }

    private boolean canManage(Player player) {
        String rawOwner = this.plugin.getConfig().getString("management.owner-uuid", "");
        return player.isOp() || player.getUniqueId().toString().equalsIgnoreCase(rawOwner);
    }
    private boolean acceptClick(Player player) {
        long now = System.currentTimeMillis(); Long previous = this.clickDebounce.put(player.getUniqueId(), now); return previous == null || now - previous >= 500L;
    }
    private static void broadcast(String message) { Bukkit.broadcastMessage(message); }
    private static void readOnly(Player player) { player.sendMessage("The Normal Survival timer is automatic and cannot be changed."); }
}
