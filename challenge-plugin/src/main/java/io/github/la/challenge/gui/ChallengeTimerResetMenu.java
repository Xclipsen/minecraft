package io.github.la.challenge.gui;

import java.util.List;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

public final class ChallengeTimerResetMenu implements InventoryHolder {
    private final Inventory inventory = Bukkit.createInventory(this, 27, text("Reset timer?", NamedTextColor.RED));
    public ChallengeTimerResetMenu() {
        for (int slot = 0; slot < 27; slot++) this.inventory.setItem(slot, item(Material.BLACK_STAINED_GLASS_PANE, "", NamedTextColor.BLACK));
        this.inventory.setItem(11, item(Material.LIME_CONCRETE, "Cancel", NamedTextColor.GREEN));
        this.inventory.setItem(15, item(Material.TNT, "Reset Permanently", NamedTextColor.RED));
    }
    public Inventory inventory() { return this.inventory; }
    @Override public Inventory getInventory() { return this.inventory; }
    private static ItemStack item(Material material, String name, NamedTextColor color) { ItemStack item = new ItemStack(material); ItemMeta meta = item.getItemMeta(); meta.displayName(text(name, color)); meta.lore(List.of()); item.setItemMeta(meta); return item; }
    private static Component text(String value, NamedTextColor color) { return Component.text(value, color).decoration(TextDecoration.ITALIC, false); }
}
