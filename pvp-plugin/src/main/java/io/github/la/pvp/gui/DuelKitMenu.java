package io.github.la.pvp.gui;

import io.github.la.pvp.kit.KitManager;
import io.github.la.pvp.kit.PvpKit;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;

public final class DuelKitMenu implements InventoryHolder {
    private final UUID targetUuid;
    private final Inventory inventory = Bukkit.createInventory(this, 45, PvpMenu.title("Choose Duel Kit", NamedTextColor.GOLD));
    private final Map<Integer, String> kits = new HashMap<>();
    public DuelKitMenu(UUID targetUuid, KitManager kitManager) {
        this.targetUuid = targetUuid;
        for (int slot = 0; slot < 45; slot++) this.inventory.setItem(slot, PvpMenu.pane(Material.BLACK_STAINED_GLASS_PANE));
        int slot = 10;
        for (PvpKit kit : kitManager.kits()) {
            this.inventory.setItem(slot, PvpMenu.item(kit.icon(), kit.displayName(), NamedTextColor.AQUA, List.of("Kit: " + kit.id(), "Click to send invite")));
            this.kits.put(slot, kit.id()); slot++;
            if (slot == 17) break;
        }
        this.inventory.setItem(40, PvpMenu.item(Material.ARROW, "Back", NamedTextColor.GRAY, List.of("Choose another player")));
    }
    public UUID targetUuid() { return this.targetUuid; }
    public String kitId(int slot) { return this.kits.get(slot); }
    public Inventory inventory() { return this.inventory; }
    @Override public Inventory getInventory() { return this.inventory; }
}
