package io.github.la.pvp.command;

import io.github.la.pvp.duel.DuelInviteService;
import io.github.la.pvp.kit.KitManager;
import io.github.la.pvp.kit.PvpKit;
import java.util.List;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

public final class DuelCommand implements CommandExecutor, TabCompleter {
    private final DuelInviteService duelInviteService;
    private final KitManager kitManager;
    private final String defaultKit;

    public DuelCommand(DuelInviteService duelInviteService, KitManager kitManager, String defaultKit) {
        this.duelInviteService = duelInviteService;
        this.kitManager = kitManager;
        this.defaultKit = defaultKit;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("Only players can use duels.");
            return true;
        }
        if (args.length < 1) {
            sender.sendMessage("Usage: /duel <player> [kit] or /duel <accept|deny> <player>");
            return true;
        }
        if (args[0].equalsIgnoreCase("accept")) {
            if (args.length < 2) {
                sender.sendMessage("Usage: /duel accept <player>");
                return true;
            }
            this.duelInviteService.accept(player, args[1]);
            return true;
        }
        if (args[0].equalsIgnoreCase("deny")) {
            if (args.length < 2) {
                sender.sendMessage("Usage: /duel deny <player>");
                return true;
            }
            this.duelInviteService.deny(player, args[1]);
            return true;
        }
        Player target = Bukkit.getPlayer(args[0]);
        if (target == null) {
            sender.sendMessage("Player is not online: " + args[0]);
            return true;
        }
        String kitId = args.length >= 2 ? args[1] : this.defaultKit;
        this.duelInviteService.invite(player, target, kitId);
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) {
            java.util.ArrayList<String> values = new java.util.ArrayList<>();
            values.add("accept");
            values.add("deny");
            values.addAll(Bukkit.getOnlinePlayers().stream().map(Player::getName).toList());
            return values.stream()
                .filter(value -> value.toLowerCase(java.util.Locale.ROOT).startsWith(args[0].toLowerCase(java.util.Locale.ROOT)))
                .toList();
        }
        if (args.length == 2 && !args[0].equalsIgnoreCase("accept") && !args[0].equalsIgnoreCase("deny")) {
            return this.kitManager.kits().stream()
                .map(PvpKit::id)
                .filter(value -> value.startsWith(args[1].toLowerCase(java.util.Locale.ROOT)))
                .toList();
        }
        if (args.length == 2) {
            return Bukkit.getOnlinePlayers().stream()
                .map(Player::getName)
                .filter(value -> value.toLowerCase(java.util.Locale.ROOT).startsWith(args[1].toLowerCase(java.util.Locale.ROOT)))
                .toList();
        }
        return List.of();
    }
}
