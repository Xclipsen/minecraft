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
        this.kits.put(kit.id(), kit);
    }

    private static PvpKit axeShield() {
        Map<Integer, ItemStack> items = new LinkedHashMap<>();
        items.put(0, item(Material.NETHERITE_AXE, 1, ench(Enchantment.SHARPNESS, 5)));
        items.put(1, item(Material.BOW, 1, ench(Enchantment.POWER, 3)));
        items.put(2, new ItemStack(Material.GOLDEN_APPLE, 8));
        items.put(3, new ItemStack(Material.ENDER_PEARL, 4));
        items.put(9, new ItemStack(Material.ARROW, 16));
        return kit("axe_shield", "Axe Shield", ArenaType.GENERAL, Material.NETHERITE_AXE, items, netheriteArmor(Enchantment.PROTECTION), new ItemStack(Material.SHIELD), List.of(
            "Focus: Shield pressure and axe crits",
            "Loadout: Protection IV netherite",
            "Utility: Bow, 4 pearls, 8 golden apples"
        ));
    }

    private static PvpKit swordPot() {
        Map<Integer, ItemStack> items = new LinkedHashMap<>();
        items.put(0, item(Material.NETHERITE_SWORD, 1, ench(Enchantment.SHARPNESS, 5), ench(Enchantment.FIRE_ASPECT, 2)));
        items.put(1, new ItemStack(Material.GOLDEN_APPLE, 12));
        items.put(2, new ItemStack(Material.ENDER_PEARL, 4));
        items.put(3, potion(Material.SPLASH_POTION, "Healing II", PotionEffectType.INSTANT_HEALTH, 1, 1, Color.RED, 8));
        items.put(4, potion(Material.POTION, "Speed II", PotionEffectType.SPEED, 90 * 20, 1, Color.AQUA, 3));
        return kit("sword_pot", "Sword Pot", ArenaType.GENERAL, Material.NETHERITE_SWORD, items, netheriteArmor(Enchantment.PROTECTION), null, List.of(
            "Focus: Fast melee with potion sustain",
            "Loadout: Sharpness V Fire Aspect II sword",
            "Utility: Speed II, heals, pearls and gapples"
        ));
    }

    private static PvpKit uhc() {
        Map<Integer, ItemStack> items = new LinkedHashMap<>();
        items.put(0, item(Material.DIAMOND_SWORD, 1, ench(Enchantment.SHARPNESS, 4)));
        items.put(1, item(Material.BOW, 1, ench(Enchantment.POWER, 3)));
        items.put(2, item(Material.CROSSBOW, 1, ench(Enchantment.QUICK_CHARGE, 2)));
        items.put(3, new ItemStack(Material.WATER_BUCKET));
        items.put(4, new ItemStack(Material.LAVA_BUCKET));
        items.put(5, new ItemStack(Material.COBWEB, 12));
        items.put(6, new ItemStack(Material.OAK_PLANKS, 64));
        items.put(7, new ItemStack(Material.GOLDEN_APPLE, 10));
        items.put(8, new ItemStack(Material.ARROW, 32));
        ItemStack[] armor = armor(
            item(Material.DIAMOND_BOOTS, 1, ench(Enchantment.PROTECTION, 3)),
            item(Material.NETHERITE_LEGGINGS, 1, ench(Enchantment.PROTECTION, 3)),
            item(Material.DIAMOND_CHESTPLATE, 1, ench(Enchantment.PROTECTION, 3)),
            item(Material.NETHERITE_HELMET, 1, ench(Enchantment.PROTECTION, 3))
        );
        return kit("uhc", "UHC", ArenaType.GENERAL, Material.GOLDEN_APPLE, items, armor, null, List.of(
            "Focus: Classic utility PvP",
            "Loadout: Hybrid armor, sword, bow, crossbow",
            "Rules: Temporary water, lava, webs and blocks"
        ));
    }

    private static PvpKit mace() {
        Map<Integer, ItemStack> items = new LinkedHashMap<>();
        items.put(0, item(Material.MACE, 1, ench(Enchantment.BREACH, 4), ench(Enchantment.WIND_BURST, 1), ench(Enchantment.FIRE_ASPECT, 2), ench(Enchantment.UNBREAKING, 3)));
        items.put(1, item(Material.NETHERITE_AXE, 1, ench(Enchantment.SHARPNESS, 4)));
        items.put(2, new ItemStack(Material.WIND_CHARGE, 24));
        items.put(3, new ItemStack(Material.ENDER_PEARL, 6));
        items.put(4, new ItemStack(Material.GOLDEN_APPLE, 8));
        ItemStack[] armor = armor(
            item(Material.NETHERITE_BOOTS, 1, ench(Enchantment.PROTECTION, 4), ench(Enchantment.FEATHER_FALLING, 4)),
            item(Material.NETHERITE_LEGGINGS, 1, ench(Enchantment.PROTECTION, 4)),
            item(Material.NETHERITE_CHESTPLATE, 1, ench(Enchantment.PROTECTION, 4)),
            item(Material.NETHERITE_HELMET, 1, ench(Enchantment.PROTECTION, 4))
        );
        return kit("mace", "Mace", ArenaType.MACE, Material.MACE, items, armor, null, List.of(
            "Focus: Vertical combos and burst hits",
            "Loadout: Breach IV, Wind Burst I mace",
            "Utility: Wind charges, pearls and backup axe"
        ));
    }

    private static PvpKit bowCrossbow() {
        Map<Integer, ItemStack> items = new LinkedHashMap<>();
        items.put(0, item(Material.BOW, 1, ench(Enchantment.POWER, 5), ench(Enchantment.PUNCH, 1)));
        items.put(1, item(Material.CROSSBOW, 1, ench(Enchantment.QUICK_CHARGE, 3), ench(Enchantment.PIERCING, 4)));
        items.put(2, item(Material.NETHERITE_SWORD, 1, ench(Enchantment.SHARPNESS, 3)));
        items.put(3, new ItemStack(Material.ARROW, 64));
        items.put(4, potion(Material.TIPPED_ARROW, "Slowness Arrow", PotionEffectType.SLOWNESS, 6 * 20, 0, Color.GRAY, 8));
        items.put(5, new ItemStack(Material.GOLDEN_APPLE, 6));
        return kit("bow_crossbow", "Bow Crossbow", ArenaType.GENERAL, Material.BOW, items, netheriteArmor(Enchantment.PROTECTION), null, List.of(
            "Focus: Range control and spacing",
            "Loadout: Power V bow, Quick Charge crossbow",
            "Utility: Tipped arrows and sword backup"
        ));
    }

    private static PvpKit crystal() {
        Map<Integer, ItemStack> items = new LinkedHashMap<>();
        items.put(0, item(Material.NETHERITE_SWORD, 1, ench(Enchantment.SHARPNESS, 5)));
        items.put(1, item(Material.NETHERITE_AXE, 1, ench(Enchantment.SHARPNESS, 5)));
        items.put(2, new ItemStack(Material.END_CRYSTAL, 32));
        items.put(3, new ItemStack(Material.OBSIDIAN, 64));
        items.put(4, new ItemStack(Material.RESPAWN_ANCHOR, 16));
        items.put(5, new ItemStack(Material.GLOWSTONE, 32));
        items.put(6, new ItemStack(Material.TOTEM_OF_UNDYING, 3));
        items.put(7, new ItemStack(Material.ENDER_PEARL, 8));
        items.put(8, new ItemStack(Material.GOLDEN_APPLE, 16));
        ItemStack[] armor = armor(
            item(Material.NETHERITE_BOOTS, 1, ench(Enchantment.BLAST_PROTECTION, 4)),
            item(Material.NETHERITE_LEGGINGS, 1, ench(Enchantment.PROTECTION, 4)),
            item(Material.NETHERITE_CHESTPLATE, 1, ench(Enchantment.BLAST_PROTECTION, 4)),
            item(Material.NETHERITE_HELMET, 1, ench(Enchantment.PROTECTION, 4))
        );
        return kit("crystal", "Crystal", ArenaType.CRYSTAL, Material.END_CRYSTAL, items, armor, new ItemStack(Material.TOTEM_OF_UNDYING), List.of(
            "Focus: Dedicated crystal practice",
            "Loadout: Obsidian, crystals, anchors, totems",
            "Rules: Crystal damage only in crystal arenas",
            "Crystal: Block explosion damage is disabled"
        ));
    }

    private static PvpKit smpOp() {
        Map<Integer, ItemStack> items = new LinkedHashMap<>();
        items.put(0, item(Material.NETHERITE_SWORD, 1, ench(Enchantment.SHARPNESS, 5), ench(Enchantment.FIRE_ASPECT, 2)));
        items.put(1, item(Material.NETHERITE_AXE, 1, ench(Enchantment.SHARPNESS, 5)));
        items.put(2, item(Material.MACE, 1, ench(Enchantment.BREACH, 3), ench(Enchantment.UNBREAKING, 3)));
        items.put(3, new ItemStack(Material.GOLDEN_APPLE, 16));
        items.put(4, new ItemStack(Material.TOTEM_OF_UNDYING, 2));
        items.put(5, new ItemStack(Material.ENDER_PEARL, 8));
        items.put(6, potion(Material.POTION, "Speed II", PotionEffectType.SPEED, 90 * 20, 1, Color.AQUA, 2));
        items.put(7, potion(Material.SPLASH_POTION, "Healing II", PotionEffectType.INSTANT_HEALTH, 1, 1, Color.RED, 6));
        return kit("smp_op", "SMP OP", ArenaType.GENERAL, Material.TOTEM_OF_UNDYING, items, netheriteArmor(Enchantment.PROTECTION), new ItemStack(Material.SHIELD), List.of(
            "Focus: Modern SMP endgame fights",
            "Loadout: Sword, axe, mace, shield, totems",
            "Rules: No crystals or anchors in this mode"
        ));
    }

    private static PvpKit kit(String id, String name, ArenaType arenaType, Material icon, Map<Integer, ItemStack> items, ItemStack[] armor, ItemStack offhand, List<String> description) {
        return new PvpKit(id, name, arenaType, icon, items, armor, offhand, List.of(), description);
    }

    private static ItemStack[] netheriteArmor(Enchantment protection) {
        return armor(
            item(Material.NETHERITE_BOOTS, 1, ench(protection, 4)),
            item(Material.NETHERITE_LEGGINGS, 1, ench(protection, 4)),
            item(Material.NETHERITE_CHESTPLATE, 1, ench(protection, 4)),
            item(Material.NETHERITE_HELMET, 1, ench(protection, 4))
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
        meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES, ItemFlag.HIDE_ENCHANTS);
        stack.setItemMeta(meta);
        return stack;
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

    private static Enchant ench(Enchantment enchantment, int level) {
        return new Enchant(enchantment, level);
    }

    private record Enchant(Enchantment enchantment, int level) {
    }
}
