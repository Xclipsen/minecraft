package io.github.la.challengehub.gui;

import io.github.la.challengehub.controller.InstanceDescriptor;
import io.github.la.challengehub.controller.WhitelistEntry;
import java.util.List;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

public final class WhitelistRemoveConfirmMenu implements InventoryHolder {
    private final InstanceDescriptor instance;
    private final WhitelistEntry entry;
    private final Inventory inventory;
    public WhitelistRemoveConfirmMenu(InstanceDescriptor instance, WhitelistEntry entry) {
        this.instance = instance; this.entry = entry;
        this.inventory = Bukkit.createInventory(this, 27, GuiText.title("Remove " + entry.name() + "?", NamedTextColor.RED));
        for (int slot = 0; slot < 27; slot++) this.inventory.setItem(slot, item(Material.BLACK_STAINED_GLASS_PANE, "", NamedTextColor.BLACK, List.of()));
        this.inventory.setItem(11, item(Material.LIME_CONCRETE, "Cancel", NamedTextColor.GREEN, List.of("Keep access")));
        this.inventory.setItem(15, item(Material.RED_CONCRETE, "Remove", NamedTextColor.RED, List.of("Access is revoked immediately", "Online player returns to lobby")));
    }
    public InstanceDescriptor instance() { return this.instance; }
    public WhitelistEntry entry() { return this.entry; }
    public Inventory inventory() { return this.inventory; }
    @Override public Inventory getInventory() { return this.inventory; }
    private static ItemStack item(Material material, String name, NamedTextColor color, List<String> lore) {
        ItemStack stack = new ItemStack(material); ItemMeta meta = stack.getItemMeta(); meta.displayName(GuiText.title(name, color)); meta.lore(GuiText.lore(lore)); stack.setItemMeta(meta); return stack;
    }
}
