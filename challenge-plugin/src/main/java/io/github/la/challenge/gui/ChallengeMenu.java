package io.github.la.challenge.gui;

import io.github.la.challenge.challenge.Challenge;
import io.github.la.challenge.challenge.ChallengeManager;
import java.util.ArrayList;
import java.util.List;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

public final class ChallengeMenu implements InventoryHolder {
    private final ChallengeManager manager;
    private final Inventory inventory;

    public ChallengeMenu(ChallengeManager manager) {
        this.manager = manager;
        this.inventory = Bukkit.createInventory(this, 54, text("Challenges", NamedTextColor.DARK_GREEN));
        render();
    }

    @Override
    public Inventory getInventory() {
        return this.inventory;
    }

    public Inventory inventory() {
        return this.inventory;
    }

    public ChallengeManager manager() {
        return this.manager;
    }

    public void render() {
        this.inventory.clear();
        this.inventory.setItem(4, item(
            org.bukkit.Material.NETHER_STAR,
            "LaChallenge",
            NamedTextColor.AQUA,
            List.of(
                text(this.manager.settingsLocked() ? "Status: Settings are locked on this server" : "Action: Toggle challenges for this server", NamedTextColor.WHITE),
                text("Timer: /challenge start|pause|resume|reset", NamedTextColor.GRAY)
            )
        ));
        int slot = 18;
        for (Challenge challenge : this.manager.challenges()) {
            if (slot >= this.inventory.getSize()) {
                break;
            }
            List<Component> lore = new ArrayList<>();
            lore.add(text("ID: " + challenge.id(), NamedTextColor.WHITE));
            lore.add(text("Status: " + (this.manager.isEnabled(challenge.id()) ? "Enabled" : "Disabled"), this.manager.isEnabled(challenge.id()) ? NamedTextColor.GREEN : NamedTextColor.RED));
            lore.add(Component.empty().decoration(TextDecoration.ITALIC, false));
            for (String line : challenge.description()) {
                lore.add(text("Info: " + line, NamedTextColor.GRAY));
            }
            lore.add(Component.empty().decoration(TextDecoration.ITALIC, false));
            lore.add(text(this.manager.settingsLocked() ? "Status: Locked after server creation" : "Action: Click to toggle", NamedTextColor.YELLOW));
            this.inventory.setItem(slot, item(challenge.icon(), challenge.displayName(), this.manager.isEnabled(challenge.id()) ? NamedTextColor.GREEN : NamedTextColor.RED, lore));
            slot++;
        }
    }

    private static ItemStack item(org.bukkit.Material material, String name, NamedTextColor color, List<Component> lore) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(text(name, color));
        meta.lore(lore);
        item.setItemMeta(meta);
        return item;
    }

    private static Component text(String text, NamedTextColor color) {
        return Component.text(text, color).decoration(TextDecoration.ITALIC, false);
    }
}
