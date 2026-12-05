package io.github.la.challengehub.gui;

import io.github.la.challengehub.controller.InstanceDescriptor;
import java.util.List;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

public final class TextInputMenu implements InventoryHolder {
    public enum Purpose { SERVER_NAME, WHITELIST_NAME }
    private final Purpose purpose;
    private final InstanceDescriptor instance;
    private final Inventory inventory;

    public TextInputMenu(Purpose purpose, InstanceDescriptor instance, String initialText) {
        this.purpose = purpose;
        this.instance = instance;
        this.inventory = Bukkit.createInventory(this, InventoryType.ANVIL, GuiText.title(purpose == Purpose.SERVER_NAME ? "Server Name" : "Minecraft Name", NamedTextColor.YELLOW));
        ItemStack input = new ItemStack(Material.PAPER);
        ItemMeta meta = input.getItemMeta();
        meta.displayName(GuiText.title(initialText == null || initialText.isBlank() ? "Enter name" : initialText, NamedTextColor.WHITE));
        meta.lore(GuiText.lore(List.of("Rename and click the result")));
        input.setItemMeta(meta);
        this.inventory.setItem(0, input);
    }
    public Purpose purpose() { return this.purpose; }
    public InstanceDescriptor instance() { return this.instance; }
    public Inventory inventory() { return this.inventory; }
    @Override public Inventory getInventory() { return this.inventory; }
}
