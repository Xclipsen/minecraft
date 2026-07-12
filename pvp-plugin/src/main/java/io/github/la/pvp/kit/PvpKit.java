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
        List<PotionEffect> effects,
        List<String> description
    ) {
        this.id = id;
        this.displayName = displayName;
        this.arenaType = arenaType;
        this.icon = icon;
        this.items = new LinkedHashMap<>(items);
        this.armor = cloneArray(armor);
        this.offhand = cloneOrNull(offhand);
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

    private static ItemStack cloneOrNull(ItemStack item) {
        return item == null ? null : item.clone();
    }
}
