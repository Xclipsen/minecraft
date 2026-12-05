package io.github.la.pvp.gui;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;

public final class DuelPlayerMenu implements InventoryHolder {
    private final Inventory inventory = Bukkit.createInventory(this, 54, PvpMenu.title("Choose Duel Opponent", NamedTextColor.DARK_AQUA));
    private final Map<Integer, UUID> targets = new HashMap<>();
    public DuelPlayerMenu(Player viewer) {
        for (int slot = 0; slot < 54; slot++) this.inventory.setItem(slot, PvpMenu.pane(Material.BLACK_STAINED_GLASS_PANE));
        int slot = 0;
        for (Player target : Bukkit.getOnlinePlayers().stream().filter(player -> !player.getUniqueId().equals(viewer.getUniqueId())).limit(45).toList()) {
            ItemStack head = new ItemStack(Material.PLAYER_HEAD); SkullMeta meta = (SkullMeta) head.getItemMeta(); meta.setOwningPlayer(target);
            meta.displayName(PvpMenu.title(target.getName(), NamedTextColor.AQUA)); meta.lore(List.of(PvpMenu.title("Click to choose a kit", NamedTextColor.YELLOW))); head.setItemMeta(meta);
            this.inventory.setItem(slot, head); this.targets.put(slot, target.getUniqueId()); slot++;
        }
        this.inventory.setItem(49, PvpMenu.item(Material.ARROW, "Back", NamedTextColor.GRAY, List.of("Return to PvP Practice")));
    }
    public UUID target(int slot) { return this.targets.get(slot); }
    public Inventory inventory() { return this.inventory; }
    @Override public Inventory getInventory() { return this.inventory; }
}
