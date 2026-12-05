package io.github.la.challengehub.gui;

import io.github.la.challengehub.controller.InstanceDescriptor;
import io.github.la.challengehub.controller.WhitelistEntry;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;

public final class AddWhitelistPlayerMenu implements InventoryHolder {
    public enum SpecialAction { SEARCH, BACK, PREVIOUS, NEXT }
    private final InstanceDescriptor instance;
    private final Inventory inventory;
    private final Map<Integer, UUID> players = new HashMap<>();
    private final Map<Integer, SpecialAction> actions = new HashMap<>();
    private final int page;
    private final long candidateCount;

    public AddWhitelistPlayerMenu(InstanceDescriptor instance, List<WhitelistEntry> whitelist) {
        this(instance, whitelist, 0);
    }

    public AddWhitelistPlayerMenu(InstanceDescriptor instance, List<WhitelistEntry> whitelist, int requestedPage) {
        this.instance = instance;
        this.inventory = Bukkit.createInventory(this, 54, GuiText.title("Add to " + instance.displayName(), NamedTextColor.DARK_GREEN));
        this.candidateCount = Arrays.stream(Bukkit.getOfflinePlayers())
            .filter(player -> player.getUniqueId() != null && player.getName() != null)
            .filter(player -> whitelist.stream().noneMatch(entry -> entry.uuid().equals(player.getUniqueId())))
            .count();
        this.page = Math.max(0, Math.min(requestedPage, Math.max(0, (int) ((this.candidateCount - 1L) / 45L))));
        render(whitelist);
    }
    public InstanceDescriptor instance() { return this.instance; }
    public UUID playerUuid(int slot) { return this.players.get(slot); }
    public SpecialAction action(int slot) { return this.actions.get(slot); }
    public int page() { return this.page; }
    public Inventory inventory() { return this.inventory; }
    @Override public Inventory getInventory() { return this.inventory; }

    private void render(List<WhitelistEntry> whitelist) {
        for (int slot = 0; slot < this.inventory.getSize(); slot++) this.inventory.setItem(slot, pane());
        Set<UUID> existing = whitelist.stream().map(WhitelistEntry::uuid).collect(Collectors.toSet());
        List<OfflinePlayer> candidates = Arrays.stream(Bukkit.getOfflinePlayers())
            .filter(player -> player.getUniqueId() != null && player.getName() != null)
            .filter(player -> !existing.contains(player.getUniqueId()))
            .sorted(Comparator.comparing(player -> player.getName().toLowerCase()))
            .skip((long) this.page * 45L)
            .limit(45)
            .toList();
        for (int slot = 0; slot < candidates.size(); slot++) {
            OfflinePlayer player = candidates.get(slot);
            ItemStack head = new ItemStack(Material.PLAYER_HEAD);
            SkullMeta meta = (SkullMeta) head.getItemMeta();
            meta.setOwningPlayer(player);
            meta.displayName(GuiText.title(player.getName(), NamedTextColor.AQUA));
            meta.lore(GuiText.lore(List.of("Click to whitelist")));
            head.setItemMeta(meta);
            this.inventory.setItem(slot, head);
            this.players.put(slot, player.getUniqueId());
        }
        this.inventory.setItem(48, item(Material.ARROW, "Back", NamedTextColor.GRAY, List.of("Return to whitelist")));
        this.actions.put(48, SpecialAction.BACK);
        this.inventory.setItem(50, item(Material.NAME_TAG, "Search Name", NamedTextColor.YELLOW, List.of("Open anvil text input", "Works for offline premium accounts")));
        this.actions.put(50, SpecialAction.SEARCH);
        if (this.page > 0) {
            this.inventory.setItem(47, item(Material.ARROW, "Previous Page", NamedTextColor.YELLOW, List.of("Page " + this.page)));
            this.actions.put(47, SpecialAction.PREVIOUS);
        }
        if ((this.page + 1L) * 45L < this.candidateCount) {
            this.inventory.setItem(51, item(Material.ARROW, "Next Page", NamedTextColor.YELLOW, List.of("Page " + (this.page + 2))));
            this.actions.put(51, SpecialAction.NEXT);
        }
    }
    private static ItemStack item(Material material, String name, NamedTextColor color, List<String> lore) {
        ItemStack stack = new ItemStack(material); ItemMeta meta = stack.getItemMeta();
        meta.displayName(GuiText.title(name, color)); meta.lore(GuiText.lore(lore)); stack.setItemMeta(meta); return stack;
    }
    private static ItemStack pane() { return item(Material.BLACK_STAINED_GLASS_PANE, "", NamedTextColor.BLACK, List.of()); }
}
