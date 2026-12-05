package io.github.la.challengehub;

import io.papermc.paper.event.player.PlayerItemGroupCooldownEvent;
import java.util.List;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityExhaustionEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerItemDamageEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.EquipmentSlotGroup;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

public final class LobbyLungeSpearListener implements Listener {
    private static final int PREFERRED_SLOT = 1;
    private static final double ATTACK_SPEED_BONUS = 1024.0D;

    private final JavaPlugin plugin;
    private final NamespacedKey spearKey;
    private final NamespacedKey attackSpeedKey;

    public LobbyLungeSpearListener(JavaPlugin plugin) {
        this.plugin = plugin;
        this.spearKey = new NamespacedKey(plugin, "lobby_lunge_spear");
        this.attackSpeedKey = new NamespacedKey(plugin, "lobby_lunge_spear_speed");
    }

    public void giveToOnlinePlayers() {
        for (Player player : this.plugin.getServer().getOnlinePlayers()) {
            giveLater(player);
        }
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        giveLater(event.getPlayer());
    }

    @EventHandler
    public void onRespawn(PlayerRespawnEvent event) {
        giveLater(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onDrop(PlayerDropItemEvent event) {
        if (isLobbySpear(event.getItemDrop().getItemStack())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onItemDamage(PlayerItemDamageEvent event) {
        if (isLobbySpear(event.getItem())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onExhaustion(EntityExhaustionEvent event) {
        if (event.getEntity() instanceof Player player
            && event.getExhaustionReason() == EntityExhaustionEvent.ExhaustionReason.ENCHANTMENT_EFFECT
            && isHoldingLobbySpear(player)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onCooldown(PlayerItemGroupCooldownEvent event) {
        if (isHoldingLobbySpear(event.getPlayer())) {
            event.setCancelled(true);
            event.setCooldown(0);
        }
    }

    private void giveLater(Player player) {
        this.plugin.getServer().getScheduler().runTaskLater(this.plugin, () -> {
            Player onlinePlayer = this.plugin.getServer().getPlayer(player.getUniqueId());
            if (onlinePlayer != null && onlinePlayer.isOnline() && !hasLobbySpear(onlinePlayer)) {
                give(onlinePlayer);
            }
        }, 3L);
    }

    private void give(Player player) {
        ItemStack spear = createSpear();
        ItemStack preferred = player.getInventory().getItem(PREFERRED_SLOT);
        if (preferred == null || preferred.getType().isAir()) {
            player.getInventory().setItem(PREFERRED_SLOT, spear);
            return;
        }
        player.getInventory().addItem(spear);
    }

    private ItemStack createSpear() {
        ItemStack spear = new ItemStack(Material.NETHERITE_SPEAR);
        ItemMeta meta = spear.getItemMeta();
        meta.displayName(Component.text("Lunge X Spear", NamedTextColor.AQUA));
        meta.lore(List.of(
            Component.text("Unbreakable", NamedTextColor.GRAY),
            Component.text("No hunger cost or cooldown", NamedTextColor.GRAY),
            Component.text("Cannot be dropped", NamedTextColor.DARK_GRAY)
        ));
        meta.addEnchant(Enchantment.LUNGE, 10, true);
        meta.setUnbreakable(true);
        meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES, ItemFlag.HIDE_UNBREAKABLE);
        meta.setAttributeModifiers(Material.NETHERITE_SPEAR.getDefaultAttributeModifiers(EquipmentSlot.HAND));
        meta.addAttributeModifier(Attribute.ATTACK_SPEED, new AttributeModifier(
            this.attackSpeedKey,
            ATTACK_SPEED_BONUS,
            AttributeModifier.Operation.ADD_NUMBER,
            EquipmentSlotGroup.MAINHAND
        ));
        meta.getPersistentDataContainer().set(this.spearKey, PersistentDataType.BYTE, (byte) 1);
        spear.setItemMeta(meta);
        return spear;
    }

    private boolean hasLobbySpear(Player player) {
        for (ItemStack stack : player.getInventory().getContents()) {
            if (isLobbySpear(stack)) {
                return true;
            }
        }
        return false;
    }

    private boolean isHoldingLobbySpear(Player player) {
        return isLobbySpear(player.getInventory().getItemInMainHand())
            || isLobbySpear(player.getInventory().getItemInOffHand());
    }

    private boolean isLobbySpear(ItemStack stack) {
        return isLobbySpear(this.plugin, stack);
    }

    static boolean isLobbySpear(JavaPlugin plugin, ItemStack stack) {
        return stack != null
            && stack.getType() == Material.NETHERITE_SPEAR
            && stack.hasItemMeta()
            && stack.getItemMeta().getPersistentDataContainer().has(
                new NamespacedKey(plugin, "lobby_lunge_spear"),
                PersistentDataType.BYTE
            );
    }
}
