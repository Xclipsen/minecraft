package io.github.la.challenge.gui;

import io.github.la.challenge.challenge.Challenge;
import io.github.la.challenge.challenge.ChallengeManager;
import java.util.ArrayList;
import java.util.List;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;

public final class ChallengeMenuListener implements Listener {
    private final ChallengeManager manager;

    public ChallengeMenuListener(ChallengeManager manager) {
        this.manager = manager;
    }

    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getInventory().getHolder() instanceof ChallengeMenu menu)) {
            return;
        }
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player)) {
            return;
        }
        int slot = event.getRawSlot();
        if (slot < 18) {
            return;
        }
        if (this.manager.settingsLocked()) {
            player.sendMessage("Challenge settings are locked on this server.");
            menu.render();
            return;
        }
        List<Challenge> challenges = new ArrayList<>(this.manager.challenges());
        int challengeIndex = slot - 18;
        if (challengeIndex < 0 || challengeIndex >= challenges.size()) {
            return;
        }
        Challenge challenge = challenges.get(challengeIndex);
        this.manager.toggle(challenge.id());
        menu.render();
        player.sendMessage("Challenge " + challenge.displayName() + " is now " + (this.manager.isEnabled(challenge.id()) ? "enabled" : "disabled") + ".");
    }
}
