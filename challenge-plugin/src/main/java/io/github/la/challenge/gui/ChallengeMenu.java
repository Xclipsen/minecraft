package io.github.la.challenge.gui;

import io.github.la.challenge.challenge.Challenge;
import io.github.la.challenge.challenge.ChallengeManager;
import io.github.la.challenge.timer.TimerService;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;

public final class ChallengeMenu implements InventoryHolder {
    public enum ActionType { TIMER_START, TIMER_PAUSE, TIMER_RESUME, TIMER_STOP, TIMER_RESET, TOGGLE_CHALLENGE, TOGGLE_EXCLUDED }
    public record Action(ActionType type, String value) {}

    private final ChallengeManager manager;
    private final TimerService timer;
    private final Inventory inventory;
    private final Map<Integer, Action> actions = new HashMap<>();

    public ChallengeMenu(ChallengeManager manager, TimerService timer) {
        this.manager = manager;
        this.timer = timer;
        this.inventory = Bukkit.createInventory(this, 54, text("Challenge Control", NamedTextColor.DARK_GREEN));
        render();
    }

    @Override public Inventory getInventory() { return this.inventory; }
    public Inventory inventory() { return this.inventory; }
    public Action action(int slot) { return this.actions.get(slot); }

    public void render() {
        this.inventory.clear();
        this.actions.clear();
        for (int slot = 0; slot < this.inventory.getSize(); slot++) this.inventory.setItem(slot, pane());
        this.inventory.setItem(4, item(Material.CLOCK, "Timer: " + this.timer.displayText(), NamedTextColor.AQUA, List.of(
            text(this.timer.isRunning() ? (this.timer.isFrozen() ? "State: Frozen (server empty)" : "State: Running") : "State: Paused", NamedTextColor.WHITE),
            text(this.manager.settingsLocked() ? "Challenge settings: Locked" : "Challenge settings: Owner editable", NamedTextColor.GRAY)
        )));
        put(9, Material.LIME_CONCRETE, "Start", NamedTextColor.GREEN, ActionType.TIMER_START, "");
        put(10, Material.YELLOW_CONCRETE, "Pause", NamedTextColor.YELLOW, ActionType.TIMER_PAUSE, "");
        put(11, Material.CLOCK, "Resume", NamedTextColor.AQUA, ActionType.TIMER_RESUME, "");
        put(12, Material.RED_CONCRETE, "Stop", NamedTextColor.RED, ActionType.TIMER_STOP, "");
        put(13, Material.TNT, "Reset Timer", NamedTextColor.RED, ActionType.TIMER_RESET, "");

        int slot = 18;
        for (Challenge challenge : this.manager.challenges()) {
            if (slot >= 27) break;
            boolean enabled = this.manager.isEnabled(challenge.id());
            this.inventory.setItem(slot, item(challenge.icon(), challenge.displayName(), enabled ? NamedTextColor.GREEN : NamedTextColor.RED, List.of(
                text("ID: " + challenge.id(), NamedTextColor.WHITE),
                text("Status: " + (enabled ? "Enabled" : "Disabled"), enabled ? NamedTextColor.GREEN : NamedTextColor.RED),
                text(this.manager.settingsLocked() ? "Locked" : "Click to toggle", NamedTextColor.YELLOW)
            )));
            this.actions.put(slot, new Action(ActionType.TOGGLE_CHALLENGE, challenge.id()));
            slot++;
        }

        slot = 36;
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (slot >= 45) break;
            boolean excluded = this.manager.isExcluded(player);
            ItemStack head = new ItemStack(Material.PLAYER_HEAD);
            SkullMeta meta = (SkullMeta) head.getItemMeta();
            meta.setOwningPlayer(player);
            meta.displayName(text(player.getName(), excluded ? NamedTextColor.RED : NamedTextColor.GREEN));
            meta.lore(List.of(text(excluded ? "Excluded from challenge rules" : "Included in challenge rules", NamedTextColor.GRAY), text("Click to toggle", NamedTextColor.YELLOW)));
            head.setItemMeta(meta);
            this.inventory.setItem(slot, head);
            this.actions.put(slot, new Action(ActionType.TOGGLE_EXCLUDED, player.getUniqueId().toString()));
            slot++;
        }
    }

    private void put(int slot, Material material, String name, NamedTextColor color, ActionType action, String value) {
        this.inventory.setItem(slot, item(material, name, color, List.of(text("Owner action", NamedTextColor.GRAY))));
        this.actions.put(slot, new Action(action, value));
    }
    private static ItemStack pane() { return item(Material.BLACK_STAINED_GLASS_PANE, "", NamedTextColor.BLACK, List.of()); }
    private static ItemStack item(Material material, String name, NamedTextColor color, List<Component> lore) {
        ItemStack item = new ItemStack(material); ItemMeta meta = item.getItemMeta(); meta.displayName(text(name, color)); meta.lore(lore); item.setItemMeta(meta); return item;
    }
    private static Component text(String value, NamedTextColor color) { return Component.text(value, color).decoration(TextDecoration.ITALIC, false); }
}
