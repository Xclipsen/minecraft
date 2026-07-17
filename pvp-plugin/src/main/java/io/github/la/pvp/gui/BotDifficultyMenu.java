package io.github.la.pvp.gui;

import io.github.la.pvp.bot.BotDifficulty;
import io.github.la.pvp.kit.PvpKit;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;

public final class BotDifficultyMenu implements InventoryHolder {
    private final PvpKit kit;
    private final Inventory inventory;
    private final Map<Integer, BotDifficulty> actions = new java.util.HashMap<>();

    public BotDifficultyMenu(PvpKit kit) {
        this.kit = kit;
        this.inventory = Bukkit.createInventory(this, 27, PvpMenu.title("Bot: " + kit.displayName(), NamedTextColor.GOLD));
        render();
    }

    @Override
    public Inventory getInventory() {
        return this.inventory;
    }

    public Inventory inventory() {
        return this.inventory;
    }

    public PvpKit kit() {
        return this.kit;
    }

    public BotDifficulty difficulty(int slot) {
        return this.actions.get(slot);
    }

    private void render() {
        for (int slot = 0; slot < this.inventory.getSize(); slot++) {
            this.inventory.setItem(slot, PvpMenu.pane(Material.BLACK_STAINED_GLASS_PANE));
        }
        Map<BotDifficulty, Integer> slots = new EnumMap<>(BotDifficulty.class);
        slots.put(BotDifficulty.EASY, 11);
        slots.put(BotDifficulty.NORMAL, 13);
        slots.put(BotDifficulty.HARD, 15);
        for (var entry : slots.entrySet()) {
            BotDifficulty difficulty = entry.getKey();
            int slot = entry.getValue();
            this.inventory.setItem(slot, PvpMenu.item(difficulty.icon(), difficulty.displayName(), color(difficulty), List.of(
                "Mode: " + this.kit.id(),
                "Reaction: " + difficulty.reactionTicks() + " ticks",
                "Aim error: " + difficulty.aimErrorDegrees() + " degrees",
                "Resources: Exact finite kit loadout",
                "",
                "Action: Start training now"
            )));
            this.actions.put(slot, difficulty);
        }
    }

    private static NamedTextColor color(BotDifficulty difficulty) {
        return switch (difficulty) {
            case EASY -> NamedTextColor.GREEN;
            case NORMAL -> NamedTextColor.YELLOW;
            case HARD -> NamedTextColor.RED;
        };
    }
}
