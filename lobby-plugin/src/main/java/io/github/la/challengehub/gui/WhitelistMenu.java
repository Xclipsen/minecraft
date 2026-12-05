package io.github.la.challengehub.gui;

import io.github.la.challengehub.controller.InstanceDescriptor;
import io.github.la.challengehub.controller.WhitelistEntry;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;

public final class WhitelistMenu implements InventoryHolder {
    public record Action(Type type, UUID playerUuid) {
        public enum Type { REMOVE, ADD, BACK, PREVIOUS, NEXT }
    }

    private final InstanceDescriptor instance;
    private final Inventory inventory;
    private final Map<Integer, Action> actions = new HashMap<>();
    private final int page;

    public WhitelistMenu(InstanceDescriptor instance, List<WhitelistEntry> entries) {
        this(instance, entries, 0);
    }

    public WhitelistMenu(InstanceDescriptor instance, List<WhitelistEntry> entries, int requestedPage) {
        this.instance = instance;
        this.inventory = Bukkit.createInventory(this, 54, GuiText.title("Whitelist: " + instance.displayName(), NamedTextColor.DARK_AQUA));
        this.page = Math.max(0, Math.min(requestedPage, Math.max(0, (entries.size() - 1) / 45)));
        render(entries);
    }

    public InstanceDescriptor instance() { return this.instance; }
    public Action action(int slot) { return this.actions.get(slot); }
    public int page() { return this.page; }
    public Inventory inventory() { return this.inventory; }
    @Override public Inventory getInventory() { return this.inventory; }

    private void render(List<WhitelistEntry> entries) {
        for (int slot = 0; slot < this.inventory.getSize(); slot++) this.inventory.setItem(slot, pane());
        int slot = 0;
        for (WhitelistEntry entry : entries.stream().skip((long) this.page * 45L).limit(45).toList()) {
            boolean owner = entry.uuid().equals(this.instance.ownerUuid());
            ItemStack head = new ItemStack(Material.PLAYER_HEAD);
            SkullMeta meta = (SkullMeta) head.getItemMeta();
            meta.setOwningPlayer(Bukkit.getOfflinePlayer(entry.uuid()));
            meta.displayName(GuiText.title(entry.name() + (owner ? " [Owner]" : ""), owner ? NamedTextColor.GOLD : NamedTextColor.AQUA));
            meta.lore(GuiText.lore(owner ? List.of("Permanent access", "Cannot be removed") : List.of("Whitelisted", "Click to remove", "Confirmation required")));
            head.setItemMeta(meta);
            this.inventory.setItem(slot, head);
            if (!owner) this.actions.put(slot, new Action(Action.Type.REMOVE, entry.uuid()));
            slot++;
        }
        this.inventory.setItem(48, item(Material.ARROW, "Back", NamedTextColor.GRAY, List.of("Return to server management")));
        this.actions.put(48, new Action(Action.Type.BACK, null));
        this.inventory.setItem(50, item(Material.EMERALD, "Add Player", NamedTextColor.GREEN, List.of("Choose a known player", "or search by Minecraft name")));
        this.actions.put(50, new Action(Action.Type.ADD, null));
        if (this.page > 0) {
            this.inventory.setItem(47, item(Material.ARROW, "Previous Page", NamedTextColor.YELLOW, List.of("Page " + this.page)));
            this.actions.put(47, new Action(Action.Type.PREVIOUS, null));
        }
        if ((this.page + 1L) * 45L < entries.size()) {
            this.inventory.setItem(51, item(Material.ARROW, "Next Page", NamedTextColor.YELLOW, List.of("Page " + (this.page + 2))));
            this.actions.put(51, new Action(Action.Type.NEXT, null));
        }
    }

    private static ItemStack item(Material material, String name, NamedTextColor color, List<String> lore) {
        ItemStack stack = new ItemStack(material);
        ItemMeta meta = stack.getItemMeta();
        meta.displayName(GuiText.title(name, color));
        meta.lore(GuiText.lore(lore));
        stack.setItemMeta(meta);
        return stack;
    }
    private static ItemStack pane() { return item(Material.BLACK_STAINED_GLASS_PANE, "", NamedTextColor.BLACK, List.of()); }
}
