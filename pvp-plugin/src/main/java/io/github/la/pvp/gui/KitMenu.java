package io.github.la.pvp.gui;

import io.github.la.pvp.kit.KitManager;
import io.github.la.pvp.kit.PvpKit;
import io.github.la.pvp.queue.QueueService;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;

public final class KitMenu implements InventoryHolder {
    private final KitManager kitManager;
    private final QueueService queueService;
    private final PvpKit previewKit;
    private final Inventory inventory;
    private final Map<Integer, Action> actions = new HashMap<>();

    public KitMenu(KitManager kitManager, QueueService queueService, Player viewer) {
        this(kitManager, queueService, viewer, null);
    }

    public KitMenu(KitManager kitManager, QueueService queueService, Player viewer, PvpKit previewKit) {
        this.kitManager = kitManager;
        this.queueService = queueService;
        this.previewKit = previewKit;
        this.inventory = Bukkit.createInventory(this, 54, PvpMenu.title(previewKit == null ? "PvP Kits" : previewKit.displayName(), NamedTextColor.AQUA));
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

    public PvpKit previewKit() {
        return this.previewKit;
    }

    public void render(Player viewer) {
        this.inventory.clear();
        this.actions.clear();
        for (int slot = 0; slot < this.inventory.getSize(); slot++) {
            this.inventory.setItem(slot, PvpMenu.pane(Material.BLACK_STAINED_GLASS_PANE));
        }
        if (this.previewKit == null) {
            renderList(viewer);
        } else {
            renderPreview();
        }
    }

    private void renderList(Player viewer) {
        int[] slots = {10, 11, 12, 13, 14, 15, 16};
        int index = 0;
        for (PvpKit kit : this.kitManager.kits()) {
            if (index >= slots.length) {
                break;
            }
            boolean queued = this.queueService.queuedKit(viewer.getUniqueId()).map(kit.id()::equals).orElse(false);
            java.util.ArrayList<String> lore = new java.util.ArrayList<>();
            lore.add("Mode: " + kit.id());
            lore.add("Arena: " + kit.arenaType());
            lore.add("Queue: " + this.queueService.queuedCount(kit.id()) + " waiting");
            lore.add("");
            lore.addAll(kit.description());
            lore.add("");
            lore.add(queued ? "Status: You are queued" : "Status: Ready to queue");
            lore.add("");
            lore.add("Left-click: Queue this kit");
            lore.add("Right-click: Preview contents");
            lore.add("Shift-click: Fight a training bot");
            this.inventory.setItem(slots[index], PvpMenu.item(kit.icon(), kit.displayName(), queued ? NamedTextColor.GREEN : NamedTextColor.YELLOW, lore));
            this.actions.put(slots[index], new Action(ActionType.QUEUE, kit.id()));
            index++;
        }
        this.inventory.setItem(49, PvpMenu.item(Material.ARROW, "Back", NamedTextColor.GRAY, List.of("Action: Return to PvP menu")));
        this.actions.put(49, new Action(ActionType.BACK, ""));
    }

    private void renderPreview() {
        java.util.ArrayList<String> summary = new java.util.ArrayList<>();
        summary.add("Mode: " + this.previewKit.id());
        summary.add("Arena: " + this.previewKit.arenaType());
        summary.add("");
        summary.addAll(this.previewKit.description());
        summary.add("");
        summary.add("Left-click: Queue this kit");
        summary.add("Shift-click: Fight a training bot");
        this.inventory.setItem(4, PvpMenu.item(this.previewKit.icon(), this.previewKit.displayName(), NamedTextColor.YELLOW, summary));
        this.actions.put(4, new Action(ActionType.QUEUE, this.previewKit.id()));
        int slot = 10;
        for (org.bukkit.inventory.ItemStack item : this.previewKit.previewItems()) {
            while (slot < 44 && this.inventory.getItem(slot) != null && this.inventory.getItem(slot).getType() != Material.BLACK_STAINED_GLASS_PANE) {
                slot++;
            }
            if (slot >= 44) {
                break;
            }
            this.inventory.setItem(slot, item);
            slot++;
            if (slot % 9 == 8) {
                slot += 2;
            }
        }
        this.inventory.setItem(45, PvpMenu.item(Material.ARROW, "Back", NamedTextColor.GRAY, List.of("Action: Return to kit list")));
        this.actions.put(45, new Action(ActionType.BACK_TO_KITS, ""));
        this.inventory.setItem(53, PvpMenu.item(Material.LIME_CONCRETE, "Queue Kit", NamedTextColor.GREEN, List.of(
            "Mode: " + this.previewKit.id(),
            "Action: Enter the 1v1 queue"
        )));
        this.actions.put(53, new Action(ActionType.QUEUE, this.previewKit.id()));
    }

    public record Action(ActionType type, String kitId) {
    }

    public enum ActionType {
        QUEUE,
        BACK,
        BACK_TO_KITS
    }
}
