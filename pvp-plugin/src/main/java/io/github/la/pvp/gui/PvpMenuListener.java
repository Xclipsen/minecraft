package io.github.la.pvp.gui;

import io.github.la.pvp.bot.BotManager;
import io.github.la.pvp.duel.DuelInviteService;
import io.github.la.pvp.kit.KitManager;
import io.github.la.pvp.kit.PvpKit;
import io.github.la.pvp.match.MatchManager;
import io.github.la.pvp.queue.QueueService;
import io.github.la.pvp.stats.PlayerStats;
import io.github.la.pvp.stats.StatsService;
import java.util.Optional;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.bukkit.Bukkit;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;

public final class PvpMenuListener implements Listener {
    private final QueueService queueService;
    private final KitManager kitManager;
    private final StatsService statsService;
    private final MatchManager matchManager;
    private final BotManager botManager;
    private final DuelInviteService duelInviteService;
    private final Map<UUID, Long> clickDebounce = new ConcurrentHashMap<>();

    public PvpMenuListener(QueueService queueService, KitManager kitManager, StatsService statsService, MatchManager matchManager, BotManager botManager, DuelInviteService duelInviteService) {
        this.queueService = queueService;
        this.kitManager = kitManager;
        this.statsService = statsService;
        this.matchManager = matchManager;
        this.botManager = botManager;
        this.duelInviteService = duelInviteService;
    }

    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        if (event.getInventory().getHolder() instanceof PvpMenu menu) {
            handlePvpMenu(event, menu);
            return;
        }
        if (event.getInventory().getHolder() instanceof KitMenu menu) {
            handleKitMenu(event, menu);
            return;
        }
        if (event.getInventory().getHolder() instanceof BotDifficultyMenu menu) {
            handleBotDifficultyMenu(event, menu);
            return;
        }
        if (event.getInventory().getHolder() instanceof DuelPlayerMenu menu) {
            handleDuelPlayerMenu(event, menu);
            return;
        }
        if (event.getInventory().getHolder() instanceof DuelKitMenu menu) {
            handleDuelKitMenu(event, menu);
            return;
        }
        if (event.getInventory().getHolder() instanceof DuelInviteMenu menu) {
            handleDuelInviteMenu(event, menu);
        }
    }

    @EventHandler
    public void onHotbarInteract(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) {
            return;
        }
        if (event.getAction() != Action.RIGHT_CLICK_AIR && event.getAction() != Action.RIGHT_CLICK_BLOCK
            && event.getAction() != Action.LEFT_CLICK_AIR && event.getAction() != Action.LEFT_CLICK_BLOCK) {
            return;
        }
        Player player = event.getPlayer();
        if (!player.hasPermission("lapvp.user")) {
            return;
        }
        ItemStack item = event.getItem();
        if (isNamed(item, Material.NETHER_STAR, "PvP Hub")) {
            event.setCancelled(true);
            player.openInventory(new PvpMenu(this.queueService, this.kitManager, this.statsService, player).inventory());
            playClick(player);
            return;
        }
        if (isNamed(item, Material.DIAMOND_SWORD, "1v1 Queue") || isNamed(item, Material.BOOK, "Kit Browser")) {
            event.setCancelled(true);
            player.openInventory(new KitMenu(this.kitManager, this.queueService, player).inventory());
            playClick(player);
            return;
        }
        if (isNamed(item, Material.BARRIER, "Leave Match")) {
            event.setCancelled(true);
            if (!acceptClick(player)) return;
            if (!this.queueService.leaveQueue(player, false)) {
                this.matchManager.leave(player);
            } else {
                player.sendMessage("Left the queue.");
            }
            playClick(player);
            return;
        }
        if (isNamed(item, Material.BLAZE_ROD, "Rematch")) {
            event.setCancelled(true);
            if (!acceptClick(player)) return;
            this.matchManager.requestRematch(player);
            playClick(player);
            return;
        }
        if (isNamed(item, Material.BARRIER, "Leave Arena")) {
            event.setCancelled(true);
            if (!acceptClick(player)) return;
            this.matchManager.leave(player);
            playClick(player);
        }
    }

    private void handlePvpMenu(InventoryClickEvent event, PvpMenu menu) {
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player)) {
            return;
        }
        if (!player.hasPermission("lapvp.user")) {
            player.closeInventory();
            return;
        }
        PvpMenu.Action action = menu.action(event.getRawSlot());
        if (action == null || !acceptClick(player)) {
            return;
        }
        switch (action.type()) {
            case OPEN_KITS -> {
                playClick(player);
                player.openInventory(new KitMenu(this.kitManager, this.queueService, player).inventory());
            }
            case SHOW_STATS -> {
                playClick(player);
                sendStats(player, this.statsService.stats(player));
            }
            case LEAVE -> {
                playClick(player);
                if (!this.queueService.leaveQueue(player, false)) {
                    this.matchManager.leave(player);
                } else {
                    player.sendMessage("Left the queue.");
                }
                menu.render(player);
            }
            case OPEN_DUELS -> {
                playClick(player);
                player.openInventory(new DuelPlayerMenu(player).inventory());
            }
        }
    }

    private void handleKitMenu(InventoryClickEvent event, KitMenu menu) {
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player)) {
            return;
        }
        if (!player.hasPermission("lapvp.user")) {
            player.closeInventory();
            return;
        }
        if (!acceptClick(player)) return;
        KitMenu.Action action = menu.action(event.getRawSlot());
        if (action == null) {
            return;
        }
        switch (action.type()) {
            case BACK -> {
                playClick(player);
                player.openInventory(new PvpMenu(this.queueService, this.kitManager, this.statsService, player).inventory());
            }
            case BACK_TO_KITS -> {
                playClick(player);
                player.openInventory(new KitMenu(this.kitManager, this.queueService, player).inventory());
            }
            case QUEUE -> {
                Optional<PvpKit> kit = this.kitManager.kit(action.kitId());
                if (kit.isEmpty()) {
                    player.sendMessage("Unknown kit: " + action.kitId());
                    return;
                }
                if (event.isShiftClick()) {
                    playClick(player);
                    player.openInventory(new BotDifficultyMenu(kit.get()).inventory());
                    return;
                }
                if (event.isRightClick() && menu.previewKit() == null) {
                    playClick(player);
                    player.openInventory(new KitMenu(this.kitManager, this.queueService, player, kit.get()).inventory());
                    return;
                }
                playClick(player);
                this.queueService.toggleQueue(player, kit.get().id());
                player.openInventory(new KitMenu(this.kitManager, this.queueService, player).inventory());
            }
        }
    }

    private void handleBotDifficultyMenu(InventoryClickEvent event, BotDifficultyMenu menu) {
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player)) {
            return;
        }
        if (!player.hasPermission("lapvp.user")) {
            player.closeInventory();
            return;
        }
        if (!acceptClick(player)) return;
        io.github.la.pvp.bot.BotDifficulty difficulty = menu.difficulty(event.getRawSlot());
        if (difficulty == null) {
            return;
        }
        playClick(player);
        player.closeInventory();
        if (this.botManager.startTraining(player, menu.kit(), difficulty)) {
            this.queueService.leaveQueue(player, false);
        }
    }

    private void handleDuelPlayerMenu(InventoryClickEvent event, DuelPlayerMenu menu) {
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player) || !acceptClick(player)) return;
        if (event.getRawSlot() == 49) {
            player.openInventory(new PvpMenu(this.queueService, this.kitManager, this.statsService, player).inventory());
            return;
        }
        UUID targetUuid = menu.target(event.getRawSlot());
        if (targetUuid != null) player.openInventory(new DuelKitMenu(targetUuid, this.kitManager).inventory());
    }

    private void handleDuelKitMenu(InventoryClickEvent event, DuelKitMenu menu) {
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player) || !acceptClick(player)) return;
        if (event.getRawSlot() == 40) {
            player.openInventory(new DuelPlayerMenu(player).inventory());
            return;
        }
        String kitId = menu.kitId(event.getRawSlot());
        if (kitId == null) return;
        Player target = Bukkit.getPlayer(menu.targetUuid());
        Optional<PvpKit> kit = this.kitManager.kit(kitId);
        if (target == null || !target.isOnline() || kit.isEmpty()) {
            player.sendMessage("That player or kit is no longer available.");
            return;
        }
        if (this.duelInviteService.invite(player, target, kitId)) {
            target.openInventory(new DuelInviteMenu(player.getUniqueId(), player.getName(), kitId, kit.get().displayName()).inventory());
            player.openInventory(new PvpMenu(this.queueService, this.kitManager, this.statsService, player).inventory());
        }
    }

    private void handleDuelInviteMenu(InventoryClickEvent event, DuelInviteMenu menu) {
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player) || !acceptClick(player)) return;
        if (event.getRawSlot() == 11) {
            player.closeInventory();
            this.duelInviteService.accept(player, menu.senderUuid());
        } else if (event.getRawSlot() == 15) {
            player.closeInventory();
            this.duelInviteService.deny(player, menu.senderUuid());
        }
    }

    private void sendStats(Player player, PlayerStats stats) {
        player.sendMessage("PvP Stats for " + stats.name() + ": Wins " + stats.wins()
            + ", Losses " + stats.losses()
            + ", Kills " + stats.kills()
            + ", Deaths " + stats.deaths()
            + ", Streak " + stats.streak()
            + ", Best " + stats.bestStreak()
            + ", Training " + stats.trainingWins() + "W/" + stats.trainingLosses() + "L");
    }

    private static boolean isNamed(ItemStack item, Material material, String expectedName) {
        if (item == null || item.getType() != material || !item.hasItemMeta() || item.getItemMeta().displayName() == null) {
            return false;
        }
        String plain = PlainTextComponentSerializer.plainText().serialize(item.getItemMeta().displayName());
        return expectedName.equals(plain);
    }

    private static void playClick(Player player) {
        player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.6F, 1.2F);
    }

    private boolean acceptClick(Player player) {
        long now = System.currentTimeMillis();
        Long previous = this.clickDebounce.put(player.getUniqueId(), now);
        return previous == null || now - previous >= 500L;
    }
}
