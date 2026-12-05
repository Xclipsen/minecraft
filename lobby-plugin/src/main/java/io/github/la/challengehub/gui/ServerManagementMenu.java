package io.github.la.challengehub.gui;

import io.github.la.challengehub.controller.ChallengeServerController;
import io.github.la.challengehub.controller.InstanceDescriptor;
import io.github.la.challengehub.controller.InstanceStatus;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

public final class ServerManagementMenu implements InventoryHolder {
    public enum Action { JOIN_OR_START, STOP, RESTART, WHITELIST, START_TESTING, RESET, DELETE, BACK }

    private final InstanceDescriptor instance;
    private final Inventory inventory;
    private final Map<Integer, Action> actions = new HashMap<>();

    public ServerManagementMenu(InstanceDescriptor instance) {
        this.instance = instance;
        this.inventory = Bukkit.createInventory(this, 27, GuiText.title("Manage " + instance.displayName(), NamedTextColor.DARK_AQUA));
        render();
    }

    public InstanceDescriptor instance() { return this.instance; }
    public Action action(int slot) { return this.actions.get(slot); }
    public Inventory inventory() { return this.inventory; }
    @Override public Inventory getInventory() { return this.inventory; }

    private void render() {
        for (int slot = 0; slot < this.inventory.getSize(); slot++) {
            this.inventory.setItem(slot, pane());
        }
        put(4, statusItem(), null);
        put(10, item(Material.LIME_CONCRETE, "Join / Start", NamedTextColor.GREEN, List.of("Starts when needed", "Connects when Paper is ready")), Action.JOIN_OR_START);
        put(11, item(Material.RED_CONCRETE, "Stop", NamedTextColor.RED, List.of("Stop this server", "Protected against repeated clicks")), Action.STOP);
        put(12, item(Material.ORANGE_CONCRETE, "Restart", NamedTextColor.GOLD, List.of("Restart this server", "Only one operation can run")), Action.RESTART);
        put(14, item(Material.PLAYER_HEAD, "Whitelist", NamedTextColor.AQUA, List.of("List, add or remove players", "Changes apply immediately")), Action.WHITELIST);
        if (ChallengeServerController.HARDCORE_INSTANCE_ID.equalsIgnoreCase(this.instance.id())) {
            put(15, item(Material.TNT, "Reset Hardcore World", NamedTextColor.RED, List.of("World data is recreated", "Whitelist is preserved", "Confirmation required")), Action.RESET);
            put(16, item(Material.STRUCTURE_VOID, "Start Testing Copy", NamedTextColor.LIGHT_PURPLE, List.of("Creates an isolated copy", "Original world remains unchanged", "Progress and transfer are automatic")), Action.START_TESTING);
        } else if (!ChallengeServerController.NORMAL_INSTANCE_ID.equalsIgnoreCase(this.instance.id())
            && !ChallengeServerController.PVP_INSTANCE_ID.equalsIgnoreCase(this.instance.id())) {
            put(15, item(Material.BARRIER, "Delete Server", NamedTextColor.RED, List.of("Deletes this dynamic instance", "Confirmation required")), Action.DELETE);
        }
        put(22, item(Material.ARROW, "Back", NamedTextColor.GRAY, List.of("Return to Challenge Hub")), Action.BACK);
    }

    private ItemStack statusItem() {
        NamedTextColor color = this.instance.status() == InstanceStatus.ONLINE ? NamedTextColor.GREEN : NamedTextColor.YELLOW;
        return item(Material.RECOVERY_COMPASS, this.instance.displayName(), color, List.of(
            "ID: " + this.instance.id(),
            "Status: " + this.instance.status().label(),
            "Detail: " + this.instance.status().detail()
        ));
    }

    private void put(int slot, ItemStack item, Action action) {
        this.inventory.setItem(slot, item);
        if (action != null) this.actions.put(slot, action);
    }

    private static ItemStack item(Material material, String name, NamedTextColor color, List<String> lore) {
        ItemStack stack = new ItemStack(material);
        ItemMeta meta = stack.getItemMeta();
        meta.displayName(GuiText.title(name, color));
        meta.lore(GuiText.lore(lore));
        stack.setItemMeta(meta);
        return stack;
    }

    private static ItemStack pane() {
        ItemStack stack = new ItemStack(Material.BLACK_STAINED_GLASS_PANE);
        ItemMeta meta = stack.getItemMeta();
        meta.displayName(GuiText.blank());
        stack.setItemMeta(meta);
        return stack;
    }
}
