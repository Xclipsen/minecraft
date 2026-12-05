package io.github.la.challenge.command;

import io.github.la.challenge.challenge.Challenge;
import io.github.la.challenge.challenge.ChallengeManager;
import io.github.la.challenge.gui.ChallengeMenu;
import io.github.la.challenge.timer.TimerService;
import java.util.List;
import java.util.Locale;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

public final class CommandRouter implements CommandExecutor, TabCompleter {
    private static final List<String> SUBCOMMANDS = List.of("menu", "start", "pause", "resume", "stop", "reset", "status", "toggle", "exclude");
    private static final List<String> TIMER_SUBCOMMANDS = List.of("start", "pause", "resume", "stop", "reset", "status");
    private final ChallengeManager manager;
    private final TimerService timer;
    private final JavaPlugin plugin;

    public CommandRouter(JavaPlugin plugin, ChallengeManager manager, TimerService timer) {
        this.plugin = plugin;
        this.manager = manager;
        this.timer = timer;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        boolean locked = this.manager.settingsLocked();
        String subcommand = args.length == 0 ? "menu" : args[0].toLowerCase(Locale.ROOT);
        if (locked && !TIMER_SUBCOMMANDS.contains(subcommand) && !"menu".equals(subcommand)) {
            sender.sendMessage("Challenge settings are locked on this server.");
            return true;
        }
        boolean mutation = !List.of("menu", "status").contains(subcommand);
        if (mutation && !canManage(sender)) {
            sender.sendMessage("Only this server's owner can change challenge controls.");
            return true;
        }
        if (mutation && TIMER_SUBCOMMANDS.contains(subcommand) && this.plugin.getConfig().getBoolean("management.timer-read-only", false)) {
            sender.sendMessage("The Normal Survival timer is automatic and cannot be changed.");
            return true;
        }
        switch (subcommand) {
            case "menu" -> {
                if (!(sender instanceof Player player)) {
                    sender.sendMessage("Only players can open the GUI.");
                    return true;
                }
                player.openInventory(new ChallengeMenu(this.manager, this.timer).inventory());
            }
            case "start" -> {
                this.timer.start();
                broadcast("Timer started.");
            }
            case "pause" -> {
                this.timer.pause();
                broadcast("Timer paused.");
            }
            case "resume" -> {
                if (sender instanceof Player player && player.getGameMode() == GameMode.SPECTATOR) {
                    player.setGameMode(GameMode.SURVIVAL);
                }
                this.timer.resume();
                broadcast("Timer resumed.");
            }
            case "stop" -> {
                this.timer.stop();
                broadcast("Timer stopped.");
            }
            case "reset" -> {
                this.timer.reset();
                broadcast("Timer reset.");
            }
            case "status" -> sender.sendMessage("Timer: " + this.timer.displayText() + timerState());
            case "toggle" -> toggle(sender, args);
            case "exclude" -> exclude(sender, args);
            default -> sender.sendMessage("Usage: /challenge <" + String.join("|", locked ? TIMER_SUBCOMMANDS : SUBCOMMANDS) + ">");
        }
        return true;
    }

    private void toggle(CommandSender sender, String[] args) {
        if (args.length < 2) {
            sender.sendMessage("Usage: /challenge toggle <id>");
            return;
        }
        if (!this.manager.toggle(args[1])) {
            sender.sendMessage("Unknown challenge: " + args[1]);
            return;
        }
        Challenge challenge = this.manager.challenge(args[1]);
        sender.sendMessage("Challenge " + challenge.displayName() + " is now " + (this.manager.isEnabled(challenge.id()) ? "enabled" : "disabled") + ".");
    }

    @SuppressWarnings("deprecation")
    private void exclude(CommandSender sender, String[] args) {
        if (args.length < 2) {
            sender.sendMessage("Usage: /challenge exclude <player>");
            return;
        }
        OfflinePlayer player = Bukkit.getOfflinePlayer(args[1]);
        boolean excluded = this.manager.toggleExcluded(player);
        sender.sendMessage(player.getName() + " is now " + (excluded ? "excluded" : "included") + ".");
    }

    private void broadcast(String message) {
        Bukkit.broadcastMessage(message);
    }

    private boolean canManage(CommandSender sender) {
        if (!(sender instanceof Player player)) {
            return true;
        }
        String rawOwner = this.plugin.getConfig().getString("management.owner-uuid", "");
        return player.isOp() || player.getUniqueId().toString().equalsIgnoreCase(rawOwner);
    }

    private String timerState() {
        if (this.timer.isFrozen()) {
            return " frozen";
        }
        return this.timer.isRunning() ? " running" : " paused";
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (this.manager.settingsLocked()) {
            if (args.length == 1) {
                return TIMER_SUBCOMMANDS.stream().filter(value -> value.startsWith(args[0].toLowerCase(Locale.ROOT))).toList();
            }
            return List.of();
        }
        if (args.length == 1) {
            return SUBCOMMANDS.stream().filter(value -> value.startsWith(args[0].toLowerCase(Locale.ROOT))).toList();
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("toggle")) {
            return this.manager.challenges().stream().map(Challenge::id).filter(value -> value.startsWith(args[1].toLowerCase(Locale.ROOT))).toList();
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("exclude")) {
            return Bukkit.getOnlinePlayers().stream()
                .map(Player::getName)
                .filter(value -> value.toLowerCase(Locale.ROOT).startsWith(args[1].toLowerCase(Locale.ROOT)))
                .toList();
        }
        return List.of();
    }
}
