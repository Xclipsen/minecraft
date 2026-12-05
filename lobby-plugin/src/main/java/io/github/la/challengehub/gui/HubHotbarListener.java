package io.github.la.challengehub.gui;

import java.io.IOException;
import java.util.Map;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

public final class HubHotbarListener implements Listener {
    private static final int HOTBAR_SLOT = 0;

    private final JavaPlugin plugin;
    private final HubMenuListener menuListener;
    private final NamespacedKey key;

    public HubHotbarListener(JavaPlugin plugin, HubMenuListener menuListener) {
        this.plugin = plugin;
        this.menuListener = menuListener;
        this.key = new NamespacedKey(plugin, "hub_item");
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        giveLater(event.getPlayer());
    }

    @EventHandler
    public void onRespawn(PlayerRespawnEvent event) {
        giveLater(event.getPlayer());
    }

    @EventHandler
    public void onInteract(PlayerInteractEvent event) {
        Action action = event.getAction();
        if (action != Action.RIGHT_CLICK_AIR && action != Action.RIGHT_CLICK_BLOCK && action != Action.LEFT_CLICK_AIR && action != Action.LEFT_CLICK_BLOCK) {
            return;
        }
        if (!isHubItem(event.getItem())) {
            return;
        }
        event.setCancelled(true);
        openHub(event.getPlayer());
    }

    @EventHandler
    public void onDrop(PlayerDropItemEvent event) {
        if (isHubItem(event.getItemDrop().getItemStack())) {
            event.setCancelled(true);
            giveLater(event.getPlayer());
        }
    }

    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        boolean movesHubItemFromHotbar = event.getHotbarButton() >= 0
            && event.getWhoClicked() instanceof Player player
            && isHubItem(player.getInventory().getItem(event.getHotbarButton()));
        if (isHubItem(event.getCurrentItem()) || isHubItem(event.getCursor()) || movesHubItemFromHotbar) {
            event.setCancelled(true);
            if (event.getWhoClicked() instanceof Player player) {
                giveLater(player);
            }
        }
    }

    @EventHandler
    public void onInventoryDrag(InventoryDragEvent event) {
        for (Map.Entry<Integer, ItemStack> entry : event.getNewItems().entrySet()) {
            if (isHubItem(entry.getValue())) {
                event.setCancelled(true);
                return;
            }
        }
    }

    @EventHandler
    public void onSwap(PlayerSwapHandItemsEvent event) {
        if (isHubItem(event.getMainHandItem()) || isHubItem(event.getOffHandItem())) {
            event.setCancelled(true);
            giveLater(event.getPlayer());
        }
    }

    private void giveLater(Player player) {
        this.plugin.getServer().getScheduler().runTaskLater(this.plugin, () -> {
            Player onlinePlayer = this.plugin.getServer().getPlayer(player.getUniqueId());
            if (onlinePlayer == null || !onlinePlayer.isOnline()) {
                return;
            }
            give(onlinePlayer);
        }, 2L);
    }

    private void give(Player player) {
        if (!player.hasPermission("challengehub.user")) {
            return;
        }
        removeHubItems(player);
        player.getInventory().setItem(HOTBAR_SLOT, hubItem());
    }

    private void openHub(Player player) {
        try {
            this.menuListener.openHub(player);
        } catch (IOException exception) {
            player.sendMessage("ChallengeHub: " + exception.getMessage());
        }
    }

    private void removeHubItems(Player player) {
        for (int slot = 0; slot < player.getInventory().getSize(); slot++) {
            if (isHubItem(player.getInventory().getItem(slot))) {
                player.getInventory().setItem(slot, null);
            }
        }
        if (isHubItem(player.getItemOnCursor())) {
            player.setItemOnCursor(null);
        }
    }

    private ItemStack hubItem() {
        ItemStack stack = new ItemStack(Material.NETHER_STAR);
        ItemMeta meta = stack.getItemMeta();
        meta.displayName(GuiText.title("Challenge Hub", NamedTextColor.AQUA));
        meta.lore(GuiText.lore(java.util.List.of(
            "Action: Right-click to open",
            "Access: Servers and creator"
        )));
        meta.getPersistentDataContainer().set(this.key, PersistentDataType.BYTE, (byte) 1);
        stack.setItemMeta(meta);
        return stack;
    }

    private boolean isHubItem(ItemStack stack) {
        if (stack == null || stack.getType() != Material.NETHER_STAR || !stack.hasItemMeta()) {
            return false;
        }
        PersistentDataContainer container = stack.getItemMeta().getPersistentDataContainer();
        return container.has(this.key, PersistentDataType.BYTE);
    }
}
