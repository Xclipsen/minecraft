package io.github.la.pvp.kit;

import io.github.la.pvp.arena.ArenaType;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;

public final class PvpKit {
    private final String id;
    private final String displayName;
    private final ArenaType arenaType;
    private final Material icon;
    private final Map<Integer, ItemStack> items;
    private final ItemStack[] armor;
    private final ItemStack offhand;
    private final KitRules rules;
    private final List<PotionEffect> effects;
    private final List<String> description;

    public PvpKit(
        String id,
        String displayName,
        ArenaType arenaType,
        Material icon,
        Map<Integer, ItemStack> items,
        ItemStack[] armor,
        ItemStack offhand,
        KitRules rules,
        List<PotionEffect> effects,
        List<String> description
    ) {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("Kit id must not be blank");
        }
        this.id = id.toLowerCase(java.util.Locale.ROOT);
        this.displayName = displayName;
        this.arenaType = arenaType;
        this.icon = icon;
        this.items = cloneItems(items);
        this.armor = cloneArray(armor);
        this.offhand = cloneOrNull(offhand);
        this.rules = rules;
        this.effects = List.copyOf(effects);
        this.description = List.copyOf(description);
    }

    public String id() {
        return this.id;
    }

    public String displayName() {
        return this.displayName;
    }

    public ArenaType arenaType() {
        return this.arenaType;
    }

    public Material icon() {
        return this.icon;
    }

    public KitRules rules() {
        return this.rules;
    }

    public List<String> description() {
        return this.description;
    }

    public List<ItemStack> previewItems() {
        java.util.ArrayList<ItemStack> preview = new java.util.ArrayList<>();
        for (ItemStack armorPiece : this.armor) {
            if (armorPiece != null && !armorPiece.getType().isAir()) {
                preview.add(armorPiece.clone());
            }
        }
        if (this.offhand != null && !this.offhand.getType().isAir()) {
            preview.add(this.offhand.clone());
        }
        for (ItemStack item : this.items.values()) {
            if (item != null && !item.getType().isAir()) {
                preview.add(item.clone());
            }
        }
        return preview;
    }

    public void apply(Player player) {
        player.getInventory().clear();
        player.getInventory().setArmorContents(cloneArray(this.armor));
        player.getInventory().setItemInOffHand(cloneOrNull(this.offhand));
        for (var entry : this.items.entrySet()) {
            player.getInventory().setItem(entry.getKey(), cloneOrNull(entry.getValue()));
        }
        for (PotionEffect effect : this.effects) {
            player.addPotionEffect(effect);
        }
        player.updateInventory();
    }

    private static ItemStack[] cloneArray(ItemStack[] source) {
        ItemStack[] clone = new ItemStack[source.length];
        for (int index = 0; index < source.length; index++) {
            clone[index] = cloneOrNull(source[index]);
        }
        return clone;
    }

    private static Map<Integer, ItemStack> cloneItems(Map<Integer, ItemStack> source) {
        Map<Integer, ItemStack> clone = new LinkedHashMap<>();
        for (var entry : source.entrySet()) {
            int slot = entry.getKey();
            ItemStack item = entry.getValue();
            if (slot < 0 || slot > 35) {
                throw new IllegalArgumentException("Kit inventory slot must be between 0 and 35: " + slot);
            }
            if (item != null && item.getAmount() > item.getMaxStackSize()) {
                throw new IllegalArgumentException("Illegal stack size for " + item.getType() + ": " + item.getAmount());
            }
            clone.put(slot, cloneOrNull(item));
        }
        return clone;
    }

    private static ItemStack cloneOrNull(ItemStack item) {
        return item == null ? null : item.clone();
    }
}
