package io.github.la.pvp.kit;

import io.github.la.pvp.arena.ArenaType;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.bukkit.Color;
import org.bukkit.Material;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.PotionMeta;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

public final class KitManager {
    private final Map<String, PvpKit> kits = new LinkedHashMap<>();

    public KitManager() {
        registerDefaults();
    }

    public Collection<PvpKit> kits() {
        return List.copyOf(this.kits.values());
    }

    public Optional<PvpKit> kit(String id) {
        if (id == null) {
            return Optional.empty();
        }
        return Optional.ofNullable(this.kits.get(id.toLowerCase(java.util.Locale.ROOT)));
    }

    private void registerDefaults() {
        register(axeShield());
        register(swordPot());
        register(uhc());
        register(mace());
        register(bowCrossbow());
        register(crystal());
        register(smpOp());
    }

    private void register(PvpKit kit) {
        if (this.kits.putIfAbsent(kit.id(), kit) != null) {
            throw new IllegalArgumentException("Duplicate kit id: " + kit.id());
        }
    }

    private static PvpKit axeShield() {
        Map<Integer, ItemStack> items = new LinkedHashMap<>();
        items.put(0, new ItemStack(Material.DIAMOND_SWORD));
        items.put(1, new ItemStack(Material.DIAMOND_AXE));
        items.put(2, new ItemStack(Material.CROSSBOW));
        items.put(3, new ItemStack(Material.BOW));
        items.put(4, new ItemStack(Material.COOKED_BEEF, 16));
        items.put(9, new ItemStack(Material.ARROW, 16));
        return kit("axe_shield", "Axe Shield", ArenaType.GENERAL, Material.DIAMOND_AXE, items, diamondArmor(), new ItemStack(Material.SHIELD), KitRules.standard(), List.of(
            "Focus: Shield disables and weapon switching",
            "Loadout: Standard diamond axe practice",
            "Utility: Sword, bow and crossbow"
        ));
    }

    private static PvpKit swordPot() {
        Map<Integer, ItemStack> items = new LinkedHashMap<>();
        items.put(0, item(Material.NETHERITE_SWORD, 1, ench(Enchantment.SHARPNESS, 5), ench(Enchantment.KNOCKBACK, 1), ench(Enchantment.UNBREAKING, 3)));
        items.put(1, new ItemStack(Material.COOKED_BEEF, 16));
        items.put(2, potion(Material.POTION, "Speed II", PotionEffectType.SPEED, 90 * 20, 1, Color.AQUA));
        items.put(3, potion(Material.POTION, "Strength II", PotionEffectType.STRENGTH, 90 * 20, 1, Color.fromRGB(147, 36, 35)));
        putRepeated(items, 4, 35, () -> potion(Material.SPLASH_POTION, "Healing II", PotionEffectType.INSTANT_HEALTH, 1, 1, Color.RED));
        return kit("sword_pot", "Netherite Pot", ArenaType.GENERAL, Material.NETHERITE_SWORD, items, enchantedNetheriteArmor(), null, KitRules.standard(), List.of(
            "Focus: P-crits, spacing and potion efficiency",
            "Loadout: Standard Netherite Pot profile",
            "Utility: Strength II, Speed II and individual heals"
        ));
    }

    private static PvpKit uhc() {
        Map<Integer, ItemStack> items = new LinkedHashMap<>();
        items.put(0, item(Material.DIAMOND_SWORD, 1, ench(Enchantment.SHARPNESS, 1)));
        items.put(1, item(Material.DIAMOND_AXE, 1, ench(Enchantment.SHARPNESS, 1)));
        items.put(2, item(Material.BOW, 1, ench(Enchantment.POWER, 1)));
        items.put(3, item(Material.CROSSBOW, 1, ench(Enchantment.PIERCING, 1)));
        items.put(4, new ItemStack(Material.WATER_BUCKET));
        items.put(5, new ItemStack(Material.LAVA_BUCKET));
        items.put(6, new ItemStack(Material.COBWEB, 12));
        items.put(7, new ItemStack(Material.OAK_LOG, 16));
        items.put(8, new ItemStack(Material.GOLDEN_APPLE, 6));
        items.put(9, new ItemStack(Material.ARROW, 32));
        items.put(10, new ItemStack(Material.COOKED_BEEF, 16));
        items.put(11, item(Material.DIAMOND_PICKAXE, 1, ench(Enchantment.EFFICIENCY, 5)));
        return kit("uhc", "UHC", ArenaType.UHC, Material.GOLDEN_APPLE, items, protectionDiamondArmor(2), new ItemStack(Material.SHIELD), KitRules.uhc(), List.of(
            "Focus: Terrain control without natural regeneration",
            "Loadout: Standard diamond UHC profile",
            "Rules: Match-placed logs and webs can be broken"
        ));
    }

    private static PvpKit mace() {
        Map<Integer, ItemStack> items = new LinkedHashMap<>();
        items.put(0, item(Material.MACE, 1, ench(Enchantment.DENSITY, 5), ench(Enchantment.WIND_BURST, 1), ench(Enchantment.UNBREAKING, 3)));
        items.put(1, item(Material.MACE, 1, ench(Enchantment.BREACH, 4), ench(Enchantment.UNBREAKING, 3)));
        items.put(2, item(Material.NETHERITE_SWORD, 1, ench(Enchantment.SHARPNESS, 5), ench(Enchantment.KNOCKBACK, 1)));
        items.put(3, item(Material.NETHERITE_AXE, 1, ench(Enchantment.SHARPNESS, 5)));
        items.put(4, new ItemStack(Material.WIND_CHARGE, 16));
        items.put(5, new ItemStack(Material.ENDER_PEARL, 4));
        items.put(6, new ItemStack(Material.GOLDEN_APPLE, 8));
        items.put(7, new ItemStack(Material.TOTEM_OF_UNDYING));
        items.put(8, new ItemStack(Material.TOTEM_OF_UNDYING));
        return kit("mace", "Mace", ArenaType.MACE, Material.MACE, items, enchantedNetheriteArmor(), new ItemStack(Material.SHIELD), KitRules.standard(), List.of(
            "Focus: Vertical smash chains and breach swaps",
            "Loadout: Density and Breach maces",
            "Utility: Wind charges, pearls, shield and totems"
        ));
    }

    private static PvpKit bowCrossbow() {
        Map<Integer, ItemStack> items = new LinkedHashMap<>();
        items.put(0, item(Material.BOW, 1, ench(Enchantment.POWER, 5)));
        items.put(1, item(Material.CROSSBOW, 1, ench(Enchantment.QUICK_CHARGE, 3), ench(Enchantment.PIERCING, 4)));
        items.put(2, item(Material.NETHERITE_SWORD, 1, ench(Enchantment.SHARPNESS, 3)));
        items.put(3, new ItemStack(Material.ARROW, 32));
        items.put(4, potion(Material.TIPPED_ARROW, "Slowness Arrow", PotionEffectType.SLOWNESS, 6 * 20, 0, Color.GRAY, 6));
        items.put(5, new ItemStack(Material.GOLDEN_APPLE, 4));
        return kit("bow_crossbow", "Ranged Practice", ArenaType.RANGED, Material.BOW, items, enchantedNetheriteArmor(), new ItemStack(Material.SHIELD), KitRules.standard(), List.of(
            "Focus: Sightlines, reload windows and spacing",
            "Loadout: Server-specific ranged practice",
            "Utility: Piercing, slowness and sword backup"
        ));
    }

    private static PvpKit crystal() {
        Map<Integer, ItemStack> items = new LinkedHashMap<>();
        items.put(0, item(Material.NETHERITE_SWORD, 1, ench(Enchantment.SHARPNESS, 5), ench(Enchantment.KNOCKBACK, 1)));
        items.put(1, item(Material.NETHERITE_AXE, 1, ench(Enchantment.SHARPNESS, 5)));
        items.put(2, new ItemStack(Material.END_CRYSTAL, 32));
        items.put(3, new ItemStack(Material.OBSIDIAN, 32));
        items.put(4, new ItemStack(Material.RESPAWN_ANCHOR, 8));
        items.put(5, new ItemStack(Material.GLOWSTONE, 8));
        items.put(6, new ItemStack(Material.GOLDEN_APPLE, 8));
        items.put(7, new ItemStack(Material.ENDER_PEARL, 6));
        items.put(8, new ItemStack(Material.TOTEM_OF_UNDYING));
        items.put(9, new ItemStack(Material.TOTEM_OF_UNDYING));
        items.put(10, item(Material.NETHERITE_PICKAXE, 1, ench(Enchantment.EFFICIENCY, 5)));
        items.put(11, item(Material.CROSSBOW, 1, ench(Enchantment.QUICK_CHARGE, 3)));
        items.put(12, potion(Material.TIPPED_ARROW, "Slow Falling Arrow", PotionEffectType.SLOW_FALLING, 11 * 20, 0, Color.WHITE, 8));
        items.put(13, new ItemStack(Material.SHIELD));
        items.put(14, potion(Material.POTION, "Speed II", PotionEffectType.SPEED, 90 * 20, 1, Color.AQUA));
        items.put(15, potion(Material.POTION, "Strength II", PotionEffectType.STRENGTH, 90 * 20, 1, Color.fromRGB(147, 36, 35)));
        ItemStack[] armor = armor(
            item(Material.NETHERITE_BOOTS, 1, ench(Enchantment.PROTECTION, 4), ench(Enchantment.FEATHER_FALLING, 4), ench(Enchantment.UNBREAKING, 3)),
            item(Material.NETHERITE_LEGGINGS, 1, ench(Enchantment.BLAST_PROTECTION, 4), ench(Enchantment.UNBREAKING, 3)),
            item(Material.NETHERITE_CHESTPLATE, 1, ench(Enchantment.PROTECTION, 4), ench(Enchantment.UNBREAKING, 3)),
            item(Material.NETHERITE_HELMET, 1, ench(Enchantment.PROTECTION, 4), ench(Enchantment.UNBREAKING, 3))
        );
        return kit("crystal", "Crystal", ArenaType.CRYSTAL, Material.END_CRYSTAL, items, armor, new ItemStack(Material.TOTEM_OF_UNDYING), KitRules.crystal(), List.of(
            "Focus: Crystals, anchors and low-ground control",
            "Loadout: One Blast Protection IV armor piece",
            "Rules: Only match-owned blocks can be mined"
        ));
    }

    private static PvpKit smpOp() {
        Map<Integer, ItemStack> items = new LinkedHashMap<>();
        items.put(0, item(Material.NETHERITE_SWORD, 1, ench(Enchantment.SHARPNESS, 5), ench(Enchantment.KNOCKBACK, 1), ench(Enchantment.FIRE_ASPECT, 2)));
        items.put(1, item(Material.NETHERITE_AXE, 1, ench(Enchantment.SHARPNESS, 5)));
        items.put(2, item(Material.BOW, 1, ench(Enchantment.POWER, 5), ench(Enchantment.PUNCH, 2), ench(Enchantment.FLAME, 1)));
        items.put(3, item(Material.CROSSBOW, 1, ench(Enchantment.QUICK_CHARGE, 3), ench(Enchantment.MULTISHOT, 1)));
        items.put(4, new ItemStack(Material.GOLDEN_APPLE, 12));
        items.put(5, new ItemStack(Material.ENDER_PEARL, 8));
        items.put(6, new ItemStack(Material.TOTEM_OF_UNDYING));
        items.put(7, new ItemStack(Material.TOTEM_OF_UNDYING));
        items.put(8, new ItemStack(Material.ARROW, 16));
        items.put(9, potion(Material.TIPPED_ARROW, "Harming II Arrow", PotionEffectType.INSTANT_DAMAGE, 1, 1, Color.fromRGB(67, 10, 9), 8));
        items.put(10, potion(Material.POTION, "Speed II", PotionEffectType.SPEED, 90 * 20, 1, Color.AQUA));
        items.put(11, potion(Material.POTION, "Strength II", PotionEffectType.STRENGTH, 90 * 20, 1, Color.fromRGB(147, 36, 35)));
        items.put(12, potion(Material.POTION, "Fire Resistance", PotionEffectType.FIRE_RESISTANCE, 180 * 20, 0, Color.ORANGE));
        return kit("smp_op", "SMP", ArenaType.GENERAL, Material.TOTEM_OF_UNDYING, items, enchantedNetheriteArmor(), new ItemStack(Material.SHIELD), KitRules.standard(), List.of(
            "Focus: Standard Netherite SMP weapon switching",
            "Loadout: Sword, axe, shield and ranged pressure",
            "Rules: No maces, crystals or anchors"
        ));
    }

    private static PvpKit kit(String id, String name, ArenaType arenaType, Material icon, Map<Integer, ItemStack> items, ItemStack[] armor, ItemStack offhand, KitRules rules, List<String> description) {
        return new PvpKit(id, name, arenaType, icon, items, armor, offhand, rules, List.of(), description);
    }

    private static ItemStack[] diamondArmor() {
        return armor(new ItemStack(Material.DIAMOND_BOOTS), new ItemStack(Material.DIAMOND_LEGGINGS), new ItemStack(Material.DIAMOND_CHESTPLATE), new ItemStack(Material.DIAMOND_HELMET));
    }

    private static ItemStack[] protectionDiamondArmor(int level) {
        return armor(
            item(Material.DIAMOND_BOOTS, 1, ench(Enchantment.PROTECTION, level)),
            item(Material.DIAMOND_LEGGINGS, 1, ench(Enchantment.PROTECTION, level)),
            item(Material.DIAMOND_CHESTPLATE, 1, ench(Enchantment.PROTECTION, level)),
            item(Material.DIAMOND_HELMET, 1, ench(Enchantment.PROTECTION, level))
        );
    }

    private static ItemStack[] enchantedNetheriteArmor() {
        return armor(
            item(Material.NETHERITE_BOOTS, 1, ench(Enchantment.PROTECTION, 4), ench(Enchantment.FEATHER_FALLING, 4), ench(Enchantment.UNBREAKING, 3)),
            item(Material.NETHERITE_LEGGINGS, 1, ench(Enchantment.PROTECTION, 4), ench(Enchantment.UNBREAKING, 3)),
            item(Material.NETHERITE_CHESTPLATE, 1, ench(Enchantment.PROTECTION, 4), ench(Enchantment.UNBREAKING, 3)),
            item(Material.NETHERITE_HELMET, 1, ench(Enchantment.PROTECTION, 4), ench(Enchantment.UNBREAKING, 3))
        );
    }

    private static ItemStack[] armor(ItemStack boots, ItemStack leggings, ItemStack chestplate, ItemStack helmet) {
        return new ItemStack[] {boots, leggings, chestplate, helmet};
    }

    private static ItemStack item(Material material, int amount, Enchant... enchants) {
        ItemStack stack = new ItemStack(material, amount);
        ItemMeta meta = stack.getItemMeta();
        for (Enchant enchant : enchants) {
            meta.addEnchant(enchant.enchantment(), enchant.level(), true);
        }
        meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES);
        stack.setItemMeta(meta);
        return stack;
    }

    private static ItemStack potion(Material material, String name, PotionEffectType type, int durationTicks, int amplifier, Color color) {
        return potion(material, name, type, durationTicks, amplifier, color, 1);
    }

    private static ItemStack potion(Material material, String name, PotionEffectType type, int durationTicks, int amplifier, Color color, int amount) {
        ItemStack stack = new ItemStack(material, amount);
        PotionMeta meta = (PotionMeta) stack.getItemMeta();
        meta.displayName(net.kyori.adventure.text.Component.text(name).decoration(net.kyori.adventure.text.format.TextDecoration.ITALIC, false));
        meta.setColor(color);
        meta.addCustomEffect(new PotionEffect(type, durationTicks, amplifier), true);
        stack.setItemMeta(meta);
        return stack;
    }

    private static void putRepeated(Map<Integer, ItemStack> items, int firstSlot, int lastSlot, java.util.function.Supplier<ItemStack> supplier) {
        for (int slot = firstSlot; slot <= lastSlot; slot++) {
            items.put(slot, supplier.get());
        }
    }

    private static Enchant ench(Enchantment enchantment, int level) {
        return new Enchant(enchantment, level);
    }

    private record Enchant(Enchantment enchantment, int level) {
    }
}
