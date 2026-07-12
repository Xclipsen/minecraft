package io.github.la.challengehub.gui;

import java.util.List;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

public final class ResetConfirmMenu implements InventoryHolder {
    private final Inventory inventory;
    private final long unlockAtMillis;
    private final java.util.Map<Integer, HubMenuAction> actions = new java.util.HashMap<>();

    public ResetConfirmMenu(long unlockAtMillis) {
        this.unlockAtMillis = unlockAtMillis;
        this.inventory = Bukkit.createInventory(this, 27, GuiText.title("Reset Hardcore", NamedTextColor.DARK_RED));
        render();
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

    public boolean unlocked() {
        return System.currentTimeMillis() >= this.unlockAtMillis;
    }

    public long remainingSeconds() {
        long remainingMillis = Math.max(0L, this.unlockAtMillis - System.currentTimeMillis());
        return (remainingMillis + 999L) / 1000L;
    }

    public void render() {
        this.inventory.clear();
        this.actions.clear();
        for (int slot = 0; slot < this.inventory.getSize(); slot++) {
            this.inventory.setItem(slot, pane(Material.BLACK_STAINED_GLASS_PANE));
        }

        this.inventory.setItem(4, item(Material.TNT, "Reset Hardcore Server?", NamedTextColor.RED, List.of(
            "Effect: Stops the server",
            "Effect: Deletes worlds and player progress",
            "Seed: Fresh on next start"
        )));

        if (unlocked()) {
            this.inventory.setItem(11, item(Material.RED_CONCRETE, "Confirm Reset", NamedTextColor.RED, List.of(
                "Status: Unlocked",
                "This cannot be undone"
            )));
        } else {
            this.inventory.setItem(11, item(Material.CLOCK, "Confirm in " + remainingSeconds() + "s", NamedTextColor.YELLOW, List.of(
                "Status: Locked",
                "Action: Wait before confirming reset"
            )));
        }
        this.actions.put(11, HubMenuAction.confirmReset());

        this.inventory.setItem(15, item(Material.ARROW, "Cancel", NamedTextColor.GRAY, List.of("Action: Return to hub")));
        this.actions.put(15, HubMenuAction.cancelReset());
    }

    private static ItemStack item(Material material, String name, NamedTextColor color, List<String> loreLines) {
        ItemStack stack = new ItemStack(material);
        ItemMeta meta = stack.getItemMeta();
        meta.displayName(GuiText.title(name, color));
        meta.lore(GuiText.lore(loreLines));
        stack.setItemMeta(meta);
        return stack;
    }

    private static ItemStack pane(Material material) {
        ItemStack stack = new ItemStack(material);
        ItemMeta meta = stack.getItemMeta();
        meta.displayName(GuiText.blank());
        stack.setItemMeta(meta);
        return stack;
    }
}
