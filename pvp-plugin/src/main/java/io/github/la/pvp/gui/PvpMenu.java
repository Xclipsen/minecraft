package io.github.la.pvp.gui;

import io.github.la.pvp.kit.KitManager;
import io.github.la.pvp.kit.PvpKit;
import io.github.la.pvp.queue.QueueService;
import io.github.la.pvp.stats.PlayerStats;
import io.github.la.pvp.stats.StatsService;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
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

public final class PvpMenu implements InventoryHolder {
    private final QueueService queueService;
    private final KitManager kitManager;
    private final StatsService statsService;
    private final Inventory inventory;
    private final Map<Integer, Action> actions = new HashMap<>();

    public PvpMenu(QueueService queueService, KitManager kitManager, StatsService statsService, Player viewer) {
        this.queueService = queueService;
        this.kitManager = kitManager;
        this.statsService = statsService;
        this.inventory = Bukkit.createInventory(this, 45, title("PvP Practice", NamedTextColor.GOLD));
        render(viewer);
    }

    @Override
    public Inventory getInventory() {
        return this.inventory;
    }

    public Inventory inventory() {
        return this.inventory;
    }

    public Action action(int slot) {
        return this.actions.get(slot);
    }

    public void render(Player viewer) {
        this.inventory.clear();
        this.actions.clear();
        for (int slot = 0; slot < this.inventory.getSize(); slot++) {
            this.inventory.setItem(slot, pane(Material.BLACK_STAINED_GLASS_PANE));
        }
        PlayerStats stats = this.statsService.stats(viewer);
        this.inventory.setItem(4, item(Material.NETHER_STAR, "PvP Practice", NamedTextColor.GOLD, List.of(
            "Status: " + this.queueService.queuedKit(viewer.getUniqueId()).map(kit -> "Queued for " + kit).orElse("Ready"),
            "Record: " + stats.wins() + "W / " + stats.losses() + "L",
            "Kills: " + stats.kills() + " / Deaths: " + stats.deaths(),
            "Streak: " + stats.streak() + " current / " + stats.bestStreak() + " best",
            "Training: " + stats.trainingWins() + "W / " + stats.trainingLosses() + "L",
            "",
            "Action: Pick a kit and start practicing"
        )));

        this.inventory.setItem(19, item(Material.DIAMOND_SWORD, "1v1 Queue", NamedTextColor.GREEN, queueLore()));
        this.actions.put(19, new Action(ActionType.OPEN_KITS, ""));

        this.inventory.setItem(21, item(Material.BOOK, "Kit Browser", NamedTextColor.AQUA, List.of(
            "Action: Inspect all practice modes",
            "Preview: Armor, weapons and utility",
            "Tip: Right-click a kit for contents"
        )));
        this.actions.put(21, new Action(ActionType.OPEN_KITS, ""));

        this.inventory.setItem(23, item(Material.PAPER, "Stats", NamedTextColor.YELLOW, List.of(
            "Record: " + stats.wins() + " wins / " + stats.losses() + " losses",
            "Combat: " + stats.kills() + " kills / " + stats.deaths() + " deaths",
            "Streak: " + stats.streak() + " current",
            "Best: " + stats.bestStreak() + " wins in a row",
            "Training: " + stats.trainingWins() + " wins / " + stats.trainingLosses() + " losses",
            "",
            "Action: Print stats in chat"
        )));
        this.actions.put(23, new Action(ActionType.SHOW_STATS, ""));

        this.inventory.setItem(25, item(Material.BARRIER, "Leave Match", NamedTextColor.RED, List.of(
            "Action: Leave queue or forfeit",
            "Queue: Removes you safely",
            "Match: Counts as a loss"
        )));
        this.actions.put(25, new Action(ActionType.LEAVE, ""));

        this.inventory.setItem(27, item(Material.PLAYER_HEAD, "Direct Duel", NamedTextColor.LIGHT_PURPLE, List.of(
            "Action: Choose an online player",
            "Then choose one of the seven mirror kits",
            "Opponent accepts or denies in a GUI"
        )));
        this.actions.put(27, new Action(ActionType.OPEN_DUELS, ""));
    }

    private List<String> queueLore() {
        java.util.ArrayList<String> lore = new java.util.ArrayList<>();
        lore.add("Action: Choose a kit queue");
        lore.add("Matchmaking: FIFO per kit");
        lore.add("Start: Two players in the same kit");
        lore.add("");
        lore.add("Queue counts:");
        for (PvpKit kit : this.kitManager.kits()) {
            lore.add(kit.displayName() + ": " + this.queueService.queuedCount(kit.id()));
        }
        return lore;
    }

    static Component title(String text, NamedTextColor color) {
        return Component.text(text, color).decoration(TextDecoration.ITALIC, false);
    }

    static ItemStack item(Material material, String name, NamedTextColor color, List<String> loreLines) {
        ItemStack stack = new ItemStack(material);
        ItemMeta meta = stack.getItemMeta();
        meta.displayName(title(name, color));
        meta.lore(loreLines.stream().map(PvpMenu::loreLine).toList());
        stack.setItemMeta(meta);
        return stack;
    }

    static ItemStack pane(Material material) {
        ItemStack stack = new ItemStack(material);
        ItemMeta meta = stack.getItemMeta();
        meta.displayName(Component.empty().decoration(TextDecoration.ITALIC, false));
        stack.setItemMeta(meta);
        return stack;
    }

    private static Component loreLine(String line) {
        if (line == null || line.isBlank()) {
            return Component.empty().decoration(TextDecoration.ITALIC, false);
        }
        return Component.text(line, loreColor(line)).decoration(TextDecoration.ITALIC, false);
    }

    private static NamedTextColor loreColor(String line) {
        if (line.startsWith("Action:") || line.startsWith("Left-click:") || line.startsWith("Right-click:")
            || line.startsWith("Shift-click:") || line.startsWith("Shift-left-click:") || line.startsWith("Tip:")) {
            return NamedTextColor.YELLOW;
        }
        if (line.startsWith("Status:") || line.startsWith("Record:") || line.startsWith("Streak:")
            || line.startsWith("Best:") || line.startsWith("Queue:") || line.startsWith("Match:")
            || line.startsWith("Arena:") || line.startsWith("Mode:") || line.startsWith("Loadout:")
            || line.startsWith("Utility:") || line.startsWith("Rules:") || line.startsWith("Focus:")
            || line.startsWith("Combat:") || line.startsWith("Start:") || line.startsWith("Matchmaking:")
            || line.startsWith("Preview:") || line.startsWith("Training:") || line.startsWith("Reaction:")
            || line.startsWith("Aim error:") || line.startsWith("Resources:")) {
            return NamedTextColor.WHITE;
        }
        if (line.startsWith("Crystal:") || line.startsWith("Warning:")) {
            return NamedTextColor.RED;
        }
        if (line.endsWith(":")) {
            return NamedTextColor.AQUA;
        }
        return NamedTextColor.GRAY;
    }

    public record Action(ActionType type, String value) {
    }

    public enum ActionType {
        OPEN_KITS,
        SHOW_STATS,
        LEAVE,
        OPEN_DUELS
    }
}
