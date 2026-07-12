package io.github.la.challenge.command;

import java.util.List;
import java.util.Locale;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

public final class UtilityCommandRouter implements CommandExecutor, TabCompleter {
    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        return switch (command.getName().toLowerCase(Locale.ROOT)) {
            case "ping" -> handlePing(sender, args);
            case "tps" -> handleTps(sender);
            default -> false;
        };
    }

    private boolean handlePing(CommandSender sender, String[] args) {
        Player target;
        if (args.length > 0) {
            target = Bukkit.getPlayerExact(args[0]);
            if (target == null) {
                sender.sendMessage("Player is not online: " + args[0]);
                return true;
            }
        } else if (sender instanceof Player player) {
            target = player;
        } else {
            sender.sendMessage("Usage: /ping <player>");
            return true;
        }

        sender.sendMessage(target.getName() + " ping: " + target.getPing() + " ms");
        return true;
    }

    private boolean handleTps(CommandSender sender) {
        double[] tps = Bukkit.getServer().getTPS();
        sender.sendMessage("TPS: 1m " + formatTps(tps[0]) + " / 5m " + formatTps(tps[1]) + " / 15m " + formatTps(tps[2])
            + " | MSPT: " + "%.1f".formatted(Bukkit.getServer().getAverageTickTime()));
        return true;
    }

    private static String formatTps(double tps) {
        return "%.2f".formatted(Math.min(20.0D, tps));
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (!command.getName().equalsIgnoreCase("ping") || args.length != 1) {
            return List.of();
        }
        String prefix = args[0].toLowerCase(Locale.ROOT);
        return Bukkit.getOnlinePlayers().stream()
            .map(Player::getName)
            .filter(name -> name.toLowerCase(Locale.ROOT).startsWith(prefix))
            .toList();
    }
}
