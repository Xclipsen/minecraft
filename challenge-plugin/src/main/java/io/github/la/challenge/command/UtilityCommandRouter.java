package io.github.la.challenge.command;

import java.lang.management.ManagementFactory;
import java.util.List;
import java.util.Locale;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;

public final class UtilityCommandRouter implements CommandExecutor, TabCompleter, Listener {
    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        return switch (command.getName().toLowerCase(Locale.ROOT)) {
            case "ping" -> handlePing(sender, args);
            case "tps" -> handleTps(sender);
            default -> false;
        };
    }

    @EventHandler
    public void onPlayerCommand(PlayerCommandPreprocessEvent event) {
        String commandLine = event.getMessage().substring(1).trim();
        if (commandLine.isEmpty()) {
            return;
        }
        String[] parts = commandLine.split("\\s+");
        String commandName = parts[0].toLowerCase(Locale.ROOT);
        String[] args = java.util.Arrays.copyOfRange(parts, 1, parts.length);
        if (commandName.equals("ping")) {
            event.setCancelled(true);
            handlePing(event.getPlayer(), args);
        } else if (commandName.equals("tps")) {
            event.setCancelled(true);
            handleTps(event.getPlayer());
        }
    }

    private boolean handlePing(CommandSender sender, String[] args) {
        if (args.length > 1) {
            sender.sendMessage(Component.text("Usage: /ping [player]", NamedTextColor.RED));
            return true;
        }
        Player target;
        if (args.length > 0) {
            target = Bukkit.getPlayerExact(args[0]);
            if (target == null) {
                sender.sendMessage(Component.text("Player is not online: ", NamedTextColor.RED)
                    .append(Component.text(args[0], NamedTextColor.WHITE)));
                return true;
            }
        } else if (sender instanceof Player player) {
            target = player;
        } else {
            sender.sendMessage(Component.text("Usage: /ping <player>", NamedTextColor.RED));
            return true;
        }

        int ping = target.getPing();
        sender.sendMessage(Component.text("PING", NamedTextColor.DARK_AQUA, TextDecoration.BOLD)
            .append(Component.text("  " + target.getName() + "  ", NamedTextColor.GRAY).decoration(TextDecoration.BOLD, false))
            .append(Component.text(ping + " ms", pingColor(ping)).decoration(TextDecoration.BOLD, false)));
        return true;
    }

    private boolean handleTps(CommandSender sender) {
        double[] tps = Bukkit.getServer().getTPS();
        long[] tickTimes = Bukkit.getServer().getTickTimes();
        double recentAverage = averageMilliseconds(tickTimes);
        double recentPeak = peakMilliseconds(tickTimes);
        double averageMspt = Bukkit.getServer().getAverageTickTime();
        int chunks = Bukkit.getWorlds().stream().mapToInt(World::getChunkCount).sum();
        int entities = Bukkit.getWorlds().stream().mapToInt(World::getEntityCount).sum();
        Runtime runtime = Runtime.getRuntime();
        long usedMemory = runtime.totalMemory() - runtime.freeMemory();

        sender.sendMessage(Component.text("--------------------------------", NamedTextColor.DARK_GRAY));
        sender.sendMessage(Component.text("HARDCORE PERFORMANCE", NamedTextColor.DARK_AQUA, TextDecoration.BOLD));
        sender.sendMessage(metric("TPS  ", Component.text("1m " + formatTps(tps[0]), tpsColor(tps[0]))
            .append(Component.text("  5m " + formatTps(tps[1]), tpsColor(tps[1])))
            .append(Component.text("  15m " + formatTps(tps[2]), tpsColor(tps[2])))));
        sender.sendMessage(metric("MSPT ", Component.text("avg " + formatDecimal(averageMspt), msptColor(averageMspt))
            .append(Component.text("  5s " + formatDecimal(recentAverage), msptColor(recentAverage)))
            .append(Component.text("  peak " + formatDecimal(recentPeak), msptColor(recentPeak)))));
        sender.sendMessage(metric("LOAD ", Component.text(formatDecimal(averageMspt / 50.0D * 100.0D) + "%", msptColor(averageMspt))));
        sender.sendMessage(metric("WORLD", Component.text(Bukkit.getOnlinePlayers().size() + "/" + Bukkit.getMaxPlayers() + " players", NamedTextColor.AQUA)
            .append(Component.text("  " + chunks + " chunks", NamedTextColor.GRAY))
            .append(Component.text("  " + entities + " entities", NamedTextColor.GRAY))));
        sender.sendMessage(metric("RAM  ", Component.text(formatMebibytes(usedMemory) + " / " + formatMebibytes(runtime.maxMemory()), NamedTextColor.AQUA)));
        sender.sendMessage(metric("UPTIME", Component.text(formatDuration(ManagementFactory.getRuntimeMXBean().getUptime()), NamedTextColor.AQUA)));
        sender.sendMessage(Component.text("--------------------------------", NamedTextColor.DARK_GRAY));
        return true;
    }

    private static Component metric(String label, Component value) {
        return Component.text(label + "  ", NamedTextColor.GRAY).append(value);
    }

    private static String formatTps(double tps) {
        return String.format(Locale.ROOT, "%.2f", Math.min(20.0D, tps));
    }

    private static String formatDecimal(double value) {
        return String.format(Locale.ROOT, "%.1f", value);
    }

    private static String formatMebibytes(long bytes) {
        return (bytes / 1024L / 1024L) + " MiB";
    }

    static double averageMilliseconds(long[] tickTimes) {
        if (tickTimes.length == 0) {
            return 0.0D;
        }
        long sum = 0L;
        for (long tickTime : tickTimes) {
            sum += tickTime;
        }
        return sum / 1_000_000.0D / tickTimes.length;
    }

    static double peakMilliseconds(long[] tickTimes) {
        long peak = 0L;
        for (long tickTime : tickTimes) {
            peak = Math.max(peak, tickTime);
        }
        return peak / 1_000_000.0D;
    }

    static String formatDuration(long milliseconds) {
        long totalSeconds = Math.max(0L, milliseconds / 1000L);
        long days = totalSeconds / 86_400L;
        long hours = totalSeconds % 86_400L / 3_600L;
        long minutes = totalSeconds % 3_600L / 60L;
        if (days > 0L) {
            return String.format(Locale.ROOT, "%dd %02dh %02dm", days, hours, minutes);
        }
        return String.format(Locale.ROOT, "%02dh %02dm", hours, minutes);
    }

    private static NamedTextColor pingColor(int ping) {
        if (ping <= 60) {
            return NamedTextColor.GREEN;
        }
        if (ping <= 120) {
            return NamedTextColor.GOLD;
        }
        return NamedTextColor.RED;
    }

    private static NamedTextColor tpsColor(double tps) {
        if (tps >= 19.0D) {
            return NamedTextColor.GREEN;
        }
        if (tps >= 17.0D) {
            return NamedTextColor.GOLD;
        }
        return NamedTextColor.RED;
    }

    private static NamedTextColor msptColor(double mspt) {
        if (mspt <= 35.0D) {
            return NamedTextColor.GREEN;
        }
        if (mspt <= 50.0D) {
            return NamedTextColor.GOLD;
        }
        return NamedTextColor.RED;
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
