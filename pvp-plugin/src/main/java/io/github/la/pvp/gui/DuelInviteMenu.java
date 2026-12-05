package io.github.la.pvp.gui;

import java.util.List;
import java.util.UUID;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;

public final class DuelInviteMenu implements InventoryHolder {
    private final UUID senderUuid;
    private final String kitId;
    private final Inventory inventory;
    public DuelInviteMenu(UUID senderUuid, String senderName, String kitId, String kitName) {
        this.senderUuid = senderUuid; this.kitId = kitId;
        this.inventory = Bukkit.createInventory(this, 27, PvpMenu.title("Duel from " + senderName, NamedTextColor.GOLD));
        for (int slot = 0; slot < 27; slot++) this.inventory.setItem(slot, PvpMenu.pane(Material.BLACK_STAINED_GLASS_PANE));
        this.inventory.setItem(4, PvpMenu.item(Material.DIAMOND_SWORD, "Duel Invitation", NamedTextColor.GOLD, List.of("From: " + senderName, "Kit: " + kitName, "Invite expires automatically")));
        this.inventory.setItem(11, PvpMenu.item(Material.LIME_CONCRETE, "Accept", NamedTextColor.GREEN, List.of("Start duel")));
        this.inventory.setItem(15, PvpMenu.item(Material.RED_CONCRETE, "Deny", NamedTextColor.RED, List.of("Decline invite")));
    }
    public UUID senderUuid() { return this.senderUuid; }
    public String kitId() { return this.kitId; }
    public Inventory inventory() { return this.inventory; }
    @Override public Inventory getInventory() { return this.inventory; }
}
