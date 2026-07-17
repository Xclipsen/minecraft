package io.github.la.pvp.command;

import io.github.la.pvp.gui.KitMenu;
import io.github.la.pvp.gui.PvpMenu;
import io.github.la.pvp.kit.KitManager;
import io.github.la.pvp.kit.PvpKit;
import io.github.la.pvp.match.MatchManager;
import io.github.la.pvp.queue.QueueService;
import io.github.la.pvp.stats.PlayerStats;
import io.github.la.pvp.stats.StatsService;
import java.util.List;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

public final class PvpCommand implements CommandExecutor, TabCompleter {
    private static final List<String> SUBCOMMANDS = List.of("menu", "kits", "queue", "leave", "rematch", "stats");

    private final QueueService queueService;
    private final KitManager kitManager;
    private final MatchManager matchManager;
    private final StatsService statsService;

    public PvpCommand(QueueService queueService, KitManager kitManager, MatchManager matchManager, StatsService statsService) {
        this.queueService = queueService;
        this.kitManager = kitManager;
        this.matchManager = matchManager;
        this.statsService = statsService;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        String subcommand = args.length == 0 ? "menu" : args[0].toLowerCase(java.util.Locale.ROOT);
        switch (subcommand) {
            case "menu" -> openMenu(sender);
            case "kits" -> openKits(sender);
            case "queue" -> queue(sender, args);
            case "leave" -> leave(sender);
            case "rematch" -> rematch(sender);
            case "stats" -> stats(sender, args);
            default -> sender.sendMessage("Usage: /" + label + " <" + String.join("|", SUBCOMMANDS) + ">");
        }
        return true;
    }

    private void openMenu(CommandSender sender) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("Only players can open the PvP menu.");
            return;
        }
        player.openInventory(new PvpMenu(this.queueService, this.kitManager, this.statsService, player).inventory());
    }

    private void openKits(CommandSender sender) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("Only players can open the kit menu.");
            return;
        }
        player.openInventory(new KitMenu(this.kitManager, this.queueService, player).inventory());
    }

    private void queue(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("Only players can queue.");
            return;
        }
        if (args.length < 2) {
            sender.sendMessage("Usage: /pvp queue <kit>");
            return;
        }
        this.queueService.toggleQueue(player, args[1]);
    }

    private void leave(CommandSender sender) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("Only players can leave queues or matches.");
            return;
        }
        if (!this.queueService.leaveQueue(player, false)) {
            this.matchManager.leave(player);
        } else {
            player.sendMessage("Left the queue.");
        }
    }

    private void rematch(CommandSender sender) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("Only players can request a rematch.");
            return;
        }
        this.matchManager.requestRematch(player);
    }

    private void stats(CommandSender sender, String[] args) {
        PlayerStats stats;
        if (args.length >= 2) {
            Player online = Bukkit.getPlayer(args[1]);
            if (online != null) {
                stats = this.statsService.stats(online);
            } else {
                var found = this.statsService.findByName(args[1]);
                if (found.isEmpty()) {
                    sender.sendMessage("No PvP stats for " + args[1] + ".");
                    return;
                }
                stats = found.get().getValue();
            }
        } else {
            if (!(sender instanceof Player player)) {
                sender.sendMessage("Usage: /pvp stats <player>");
                return;
            }
            stats = this.statsService.stats(player);
        }
        sender.sendMessage("PvP Stats for " + stats.name() + ": Wins " + stats.wins()
            + ", Losses " + stats.losses()
            + ", Kills " + stats.kills()
            + ", Deaths " + stats.deaths()
            + ", Streak " + stats.streak()
            + ", Best " + stats.bestStreak()
            + ", Training " + stats.trainingWins() + "W/" + stats.trainingLosses() + "L");
        for (PvpKit kit : this.kitManager.kits()) {
            PlayerStats.CompetitiveRecord record = stats.competitiveRecord(kit.id());
            sender.sendMessage(kit.displayName() + ": " + record.wins() + "W/" + record.losses() + "L");
        }
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) {
            return SUBCOMMANDS.stream().filter(value -> value.startsWith(args[0].toLowerCase(java.util.Locale.ROOT))).toList();
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("queue")) {
            return this.kitManager.kits().stream()
                .map(PvpKit::id)
                .filter(value -> value.startsWith(args[1].toLowerCase(java.util.Locale.ROOT)))
                .toList();
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("stats")) {
            return Bukkit.getOnlinePlayers().stream()
                .map(Player::getName)
                .filter(value -> value.toLowerCase(java.util.Locale.ROOT).startsWith(args[1].toLowerCase(java.util.Locale.ROOT)))
                .toList();
        }
        return List.of();
    }
}
