package io.github.la.challengehub.gui;

import io.github.la.challengehub.controller.InstanceDescriptor;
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

public final class DeleteConfirmMenu implements InventoryHolder {
    private final Inventory inventory;
    private final Map<Integer, HubMenuAction> actions = new HashMap<>();

    public DeleteConfirmMenu(InstanceDescriptor instance) {
        this.inventory = Bukkit.createInventory(this, 27, GuiText.title("Delete Server", NamedTextColor.DARK_RED));
        render(instance);
    }

    @Override
    public Inventory getInventory() {
        return this.inventory;
    }

    public Inventory inventory() {
        return this.inventory;
    }

    public HubMenuAction action(int slot) {
        return this.actions.get(slot);
    }

    private void render(InstanceDescriptor instance) {
        this.inventory.setItem(4, item(Material.TNT, "Delete server?", NamedTextColor.RED, List.of(
            "ID: " + instance.id(),
            "Name: " + instance.displayName(),
            "Status: " + instance.status().label()
        )));

        this.inventory.setItem(11, item(Material.RED_CONCRETE, "Delete Permanently", NamedTextColor.RED, List.of(
            "Effect: Stops the instance",
            "Effect: Deletes the server folder",
            "This cannot be undone"
        )));
        this.actions.put(11, HubMenuAction.confirmDelete(instance.id()));

        this.inventory.setItem(15, item(Material.ARROW, "Cancel", NamedTextColor.GRAY, List.of("Action: Return to hub")));
        this.actions.put(15, HubMenuAction.cancelDelete());
    }

    private static ItemStack item(Material material, String name, NamedTextColor color, List<String> loreLines) {
        ItemStack stack = new ItemStack(material);
        ItemMeta meta = stack.getItemMeta();
        meta.displayName(GuiText.title(name, color));
        meta.lore(GuiText.lore(loreLines));
        stack.setItemMeta(meta);
        return stack;
    }
}
