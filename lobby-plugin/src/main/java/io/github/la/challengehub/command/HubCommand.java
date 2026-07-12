package io.github.la.challengehub.command;

import io.github.la.challengehub.controller.ChallengeServerController;
import io.github.la.challengehub.controller.ControllerException;
import io.github.la.challengehub.controller.InstanceCreateOptions;
import io.github.la.challengehub.controller.InstanceDescriptor;
import io.github.la.challengehub.controller.InstanceStatus;
import io.github.la.challengehub.controller.PluginDescriptor;
import io.github.la.challengehub.controller.TemplateDescriptor;
import io.github.la.challengehub.gui.HubMenu;
import io.github.la.challengehub.proxy.HubProxyBridge;
import java.io.IOException;
import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

public final class HubCommand implements CommandExecutor, TabCompleter {
    private static final List<String> SUBCOMMANDS = List.of(
        "menu", "templates", "plugins", "list", "overview", "create", "start", "stop", "restart", "delete", "join"
    );

    private final ChallengeServerController controller;
    private final HubProxyBridge proxyBridge;

    public HubCommand(ChallengeServerController controller, HubProxyBridge proxyBridge) {
        this.controller = controller;
        this.proxyBridge = proxyBridge;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        String subcommand = args.length == 0 ? "menu" : args[0].toLowerCase();
        try {
            switch (subcommand) {
                case "menu" -> openMenu(sender);
                case "templates" -> listTemplates(sender);
                case "plugins" -> listPlugins(sender);
                case "list", "overview" -> listInstances(sender);
                case "create" -> create(sender, args);
                case "start" -> start(sender, args);
                case "stop" -> stop(sender, args);
                case "restart" -> restart(sender, args);
                case "delete" -> delete(sender, args);
                case "join" -> join(sender, args);
                default -> sender.sendMessage("Usage: /" + label + " <" + String.join("|", SUBCOMMANDS) + ">");
            }
        } catch (ControllerException | IOException exception) {
            sender.sendMessage("ChallengeHub: " + exception.getMessage());
        }
        return true;
    }

    private void openMenu(CommandSender sender) throws IOException {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("Only players can open the hub menu.");
            return;
        }
        player.openInventory(new HubMenu(this.controller, player).inventory());
    }

    private void listTemplates(CommandSender sender) throws IOException {
        List<TemplateDescriptor> templates = this.controller.listTemplates();
        sender.sendMessage("Templates: " + (templates.isEmpty() ? "none" : String.join(", ", templates.stream().map(TemplateDescriptor::id).toList())));
    }

    private void listPlugins(CommandSender sender) throws IOException {
        List<PluginDescriptor> plugins = this.controller.listPlugins();
        sender.sendMessage("Plugins: " + (plugins.isEmpty() ? "none" : String.join(", ", plugins.stream().map(PluginDescriptor::id).toList())));
    }

    private void listInstances(CommandSender sender) throws IOException {
        List<InstanceDescriptor> instances = this.controller.listInstances();
        if (instances.isEmpty()) {
            sender.sendMessage("No challenge instances exist.");
            return;
        }
        sender.sendMessage("Server overview: online " + count(instances, InstanceStatus.ONLINE)
            + ", starting " + count(instances, InstanceStatus.STARTING)
            + ", restarting " + count(instances, InstanceStatus.RESTARTING)
            + ", stopping " + count(instances, InstanceStatus.STOPPING)
            + ", stopped " + count(instances, InstanceStatus.STOPPED)
            + ", crashed " + count(instances, InstanceStatus.CRASHED));
        for (InstanceDescriptor instance : instances) {
            sender.sendMessage(instance.id()
                + " | " + instance.status().label()
                + " | " + instance.status().detail()
                + " | pid " + (instance.hasPid() ? instance.pid() : "-")
                + " | ready " + readyLabel(instance)
                + " | since " + sinceLabel(instance)
                + " | " + instance.host() + ":" + instance.port());
        }
    }

    private void create(CommandSender sender, String[] args) throws IOException, ControllerException {
        if (args.length < 3) {
            sender.sendMessage("Usage: /chub create <template> <name> [pluginId...]");
            return;
        }
        UUID owner = sender instanceof Player player ? player.getUniqueId() : new UUID(0L, 0L);
        String ownerName = sender instanceof Player player ? player.getName() : "Console";
        List<String> pluginIds = args.length > 3 ? Arrays.asList(args).subList(3, args.length) : List.of();
        InstanceDescriptor instance = this.controller.createInstance(args[1], pluginIds, owner, ownerName, args[2], InstanceCreateOptions.defaults());
        sender.sendMessage("Instance created: " + instance.id() + " on " + instance.host() + ":" + instance.port());
    }

    private void start(CommandSender sender, String[] args) throws IOException, ControllerException {
        if (args.length < 2) {
            sender.sendMessage("Usage: /chub start <instance>");
            return;
        }
        InstanceDescriptor instance = this.controller.startInstance(args[1]);
        sender.sendMessage("Instance is starting: " + instance.id());
    }

    private void stop(CommandSender sender, String[] args) throws IOException, ControllerException {
        if (args.length < 2) {
            sender.sendMessage("Usage: /chub stop <instance>");
            return;
        }
        InstanceDescriptor instance = this.controller.stopInstance(args[1]);
        sender.sendMessage("Instance is " + instance.status().label().toLowerCase() + ": " + instance.id());
    }

    private void restart(CommandSender sender, String[] args) throws IOException, ControllerException {
        if (args.length < 2) {
            sender.sendMessage("Usage: /chub restart <instance>");
            return;
        }
        InstanceDescriptor instance = this.controller.restartInstance(args[1]);
        sender.sendMessage("Instance is " + instance.status().label().toLowerCase() + ": " + instance.id());
    }

    private void delete(CommandSender sender, String[] args) throws IOException, ControllerException {
        if (args.length < 3 || !args[2].equalsIgnoreCase("confirm")) {
            sender.sendMessage("Usage: /chub delete <instance> confirm");
            return;
        }
        boolean deleted = this.controller.deleteInstance(args[1]);
        sender.sendMessage(deleted ? "Instance deleted: " + args[1] : "Instance not found: " + args[1]);
    }

    private void join(CommandSender sender, String[] args) throws IOException {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("Only players can join.");
            return;
        }
        if (args.length < 2) {
            sender.sendMessage("Usage: /chub join <instance>");
            return;
        }
        InstanceDescriptor instance = this.controller.instance(args[1]).orElse(null);
        if (instance == null) {
            sender.sendMessage("Instance not found: " + args[1]);
            return;
        }
        this.proxyBridge.registerAndConnect(player, instance);
        sender.sendMessage("Connecting to " + instance.id() + "...");
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        try {
            if (args.length == 1) {
                return SUBCOMMANDS.stream().filter(value -> value.startsWith(args[0].toLowerCase())).toList();
            }
            if (args.length == 2 && args[0].equalsIgnoreCase("create")) {
                return this.controller.listTemplates().stream()
                    .map(TemplateDescriptor::id)
                    .filter(value -> value.startsWith(args[1].toLowerCase()))
                    .toList();
            }
            if (args.length >= 4 && args[0].equalsIgnoreCase("create")) {
                return this.controller.listPlugins().stream()
                    .map(PluginDescriptor::id)
                    .filter(value -> value.startsWith(args[args.length - 1].toLowerCase()))
                    .toList();
            }
            if (args.length == 2 && List.of("start", "stop", "restart", "delete", "join").contains(args[0].toLowerCase())) {
                return this.controller.listInstances().stream()
                    .map(InstanceDescriptor::id)
                    .filter(value -> value.startsWith(args[1].toLowerCase()))
                    .toList();
            }
            if (args.length == 3 && args[0].equalsIgnoreCase("delete")) {
                return "confirm".startsWith(args[2].toLowerCase()) ? List.of("confirm") : List.of();
            }
        } catch (IOException ignored) {
            return List.of();
        }
        return List.of();
    }

    private static long count(List<InstanceDescriptor> instances, InstanceStatus status) {
        return instances.stream().filter(instance -> instance.status() == status).count();
    }

    private static String readyLabel(InstanceDescriptor instance) {
        if (instance.status() == InstanceStatus.ONLINE) {
            return "yes";
        }
        if (instance.status().hasRunningProcess()) {
            return instance.ready() ? "yes" : "no";
        }
        return "-";
    }

    private static String sinceLabel(InstanceDescriptor instance) {
        long changedAt = instance.statusChangedAt();
        if (changedAt <= 0L) {
            return "-";
        }
        long elapsedMillis = Math.max(0L, System.currentTimeMillis() - changedAt);
        Duration duration = Duration.ofMillis(elapsedMillis);
        long minutes = duration.toMinutes();
        long seconds = duration.minusMinutes(minutes).toSeconds();
        if (minutes <= 0L) {
            return seconds + "s";
        }
        return minutes + "m " + seconds + "s";
    }
}
