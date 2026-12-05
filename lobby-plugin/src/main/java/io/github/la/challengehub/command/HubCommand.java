package io.github.la.challengehub.command;

import io.github.la.challengehub.controller.ChallengeServerController;
import io.github.la.challengehub.controller.ControllerException;
import io.github.la.challengehub.controller.InstanceCreateOptions;
import io.github.la.challengehub.controller.InstanceDescriptor;
import io.github.la.challengehub.controller.InstanceStatus;
import io.github.la.challengehub.controller.PluginDescriptor;
import io.github.la.challengehub.controller.TemplateDescriptor;
import io.github.la.challengehub.controller.WhitelistEntry;
import io.github.la.challengehub.gui.HubMenu;
import io.github.la.challengehub.proxy.HubProxyBridge;
import io.github.la.challengehub.seed.SeedFinderService;
import io.github.la.challengehub.seed.SeedSearchCriteria;
import io.github.la.challengehub.seed.SeedSearchResult;
import java.io.IOException;
import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.profile.PlayerProfile;

public final class HubCommand implements CommandExecutor, TabCompleter {
    private static final List<String> SUBCOMMANDS = List.of(
        "menu", "templates", "plugins", "list", "overview", "create", "seedfind", "start", "stop", "restart", "delete", "join", "whitelist"
    );
    private static final List<String> SEEDFIND_FLAGS = List.of(
        "--village", "--lava-pool", "--ruined-portal", "--ocean", "--good-nether", "--timeout",
        "--spawn-radius", "--village-radius", "--structure-radius", "--lava-radius", "--nether-radius"
    );

    private final JavaPlugin plugin;
    private final ChallengeServerController controller;
    private final HubProxyBridge proxyBridge;
    private final SeedFinderService seedFinderService;

    public HubCommand(JavaPlugin plugin, ChallengeServerController controller, HubProxyBridge proxyBridge, SeedFinderService seedFinderService) {
        this.plugin = plugin;
        this.controller = controller;
        this.proxyBridge = proxyBridge;
        this.seedFinderService = seedFinderService;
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
                case "seedfind" -> seedfind(sender, args);
                case "start" -> start(sender, args);
                case "stop" -> stop(sender, args);
                case "restart" -> restart(sender, args);
                case "delete" -> delete(sender, args);
                case "join" -> join(sender, args);
                case "whitelist" -> whitelist(sender, args);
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
        List<InstanceDescriptor> allInstances = this.controller.listInstances();
        InstanceDescriptor testing = allInstances.stream()
            .filter(HubCommand::isTestingInstance)
            .findFirst()
            .orElse(null);
        List<InstanceDescriptor> instances = allInstances.stream()
            .filter(instance -> !isTestingInstance(instance))
            .filter(instance -> canAccess(sender, instance))
            .toList();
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
            String testingDetail = testing != null && ChallengeServerController.HARDCORE_INSTANCE_ID.equalsIgnoreCase(instance.id())
                ? " | TESTING " + testing.status().label().toLowerCase() + " | original closed"
                : "";
            sender.sendMessage(instance.id()
                + " | " + instance.type()
                + " | " + instance.status().label()
                + " | " + instance.status().detail()
                + " | pid " + (instance.hasPid() ? instance.pid() : "-")
                + " | ready " + readyLabel(instance)
                + " | since " + sinceLabel(instance)
                + " | " + instance.host() + ":" + instance.port()
                + testingDetail);
        }
    }

    private void create(CommandSender sender, String[] args) throws IOException, ControllerException {
        if (args.length < 3) {
            sender.sendMessage("Usage: /chub create <template> <name> [modifierPluginId...]");
            return;
        }
        authorizeManagement(sender);
        UUID owner = sender instanceof Player player ? player.getUniqueId() : new UUID(0L, 0L);
        String ownerName = sender instanceof Player player ? player.getName() : "Console";
        List<String> pluginIds = args.length > 3 ? Arrays.asList(args).subList(3, args.length) : List.of();
        InstanceDescriptor instance = this.controller.createInstance(args[1], pluginIds, owner, ownerName, args[2], InstanceCreateOptions.defaults());
        sender.sendMessage("Instance created: " + instance.id() + " on " + instance.host() + ":" + instance.port());
    }

    private void whitelist(CommandSender sender, String[] args) throws ControllerException, IOException {
        if (args.length < 3) {
            sender.sendMessage("Usage: /chub whitelist <list|add|remove> <server> [player]");
            return;
        }
        String instanceId = args[2];
        authorizeOwner(sender, instanceId);
        if (args[1].equalsIgnoreCase("list") && args.length == 3) {
            List<String> names = this.controller.listWhitelistEntries(instanceId).stream().map(WhitelistEntry::name).toList();
            sender.sendMessage("Whitelist " + instanceId + ": " + String.join(", ", names));
            return;
        }
        if (args[1].equalsIgnoreCase("remove") && args.length == 4) {
            WhitelistEntry entry = this.controller.listWhitelistEntries(instanceId).stream()
                .filter(candidate -> candidate.name().equalsIgnoreCase(args[3]))
                .findFirst()
                .orElseThrow(() -> new ControllerException("Player is not whitelisted: " + args[3]));
            InstanceDescriptor instance = this.controller.removeWhitelistEntry(instanceId, entry.uuid());
            syncAccess(sender, instance, true);
            sender.sendMessage(entry.name() + " was removed from " + instance.id() + ".");
            return;
        }
        if (!args[1].equalsIgnoreCase("add") || args.length != 4) {
            sender.sendMessage("Usage: /chub whitelist <list|add|remove> <server> [player]");
            return;
        }
        String playerName = args[3];
        if (!playerName.matches("[A-Za-z0-9_]{3,16}")) {
            throw new ControllerException("Invalid Minecraft player name: " + playerName);
        }

        sender.sendMessage("Resolving Minecraft account: " + playerName + "...");
        PlayerProfile profile = Bukkit.createPlayerProfile(null, playerName);
        profile.update().whenComplete((resolvedProfile, throwable) -> {
            if (throwable != null || resolvedProfile == null || resolvedProfile.getUniqueId() == null) {
                reply(sender, "Could not resolve Minecraft account: " + playerName);
                return;
            }
            String resolvedName = resolvedProfile.getName() == null ? playerName : resolvedProfile.getName();
            this.plugin.getServer().getScheduler().runTaskAsynchronously(this.plugin, () -> {
                try {
                    InstanceDescriptor instance = this.controller.addWhitelistEntry(instanceId, resolvedProfile.getUniqueId(), resolvedName);
                    this.plugin.getServer().getScheduler().runTask(this.plugin, () -> {
                        try {
                            syncAccess(sender, instance, false);
                            sender.sendMessage(resolvedName + " was whitelisted on " + instance.id() + ".");
                        } catch (ControllerException | IOException exception) {
                            sender.sendMessage("ChallengeHub: " + exception.getMessage());
                        }
                    });
                } catch (ControllerException | IOException exception) {
                    reply(sender, "ChallengeHub: " + exception.getMessage());
                }
            });
        });
    }

    private void seedfind(CommandSender sender, String[] args) {
        if (!sender.hasPermission("challengehub.admin")) {
            sender.sendMessage("You need challengehub.admin for seedfind.");
            return;
        }
        if (!this.seedFinderService.isAvailable()) {
            sender.sendMessage("Seedfinder unavailable. Run ./gradlew installLocalNetworkPlugins.");
            return;
        }
        SeedSearchCriteria criteria;
        try {
            criteria = seedCriteria(args);
        } catch (IllegalArgumentException exception) {
            sender.sendMessage(exception.getMessage());
            sender.sendMessage("Usage: /chub seedfind --village --lava-pool --ruined-portal --ocean --good-nether --timeout 120");
            return;
        }
        UUID owner = sender instanceof Player player ? player.getUniqueId() : new UUID(0L, 0L);
        sender.sendMessage("Searching seed... Criteria: " + criteria.activeSummary() + ", timeout " + criteria.timeoutSeconds() + "s.");
        this.seedFinderService.findSeed(owner, criteria).whenComplete((result, throwable) -> this.plugin.getServer().getScheduler().runTask(this.plugin, () -> {
            if (throwable != null) {
                sender.sendMessage("Seed search failed: " + rootMessage(throwable));
                return;
            }
            sender.sendMessage("Seed found: " + seedIds(result) + " | score " + result.score() + " | " + seedMatches(result));
        }));
    }

    private void start(CommandSender sender, String[] args) throws IOException, ControllerException {
        if (args.length < 2) {
            sender.sendMessage("Usage: /chub start <instance>");
            return;
        }
        authorizeStart(sender, args[1]);
        InstanceDescriptor instance = this.controller.startInstance(args[1]);
        sender.sendMessage("Instance is starting: " + instance.id());
    }

    private void stop(CommandSender sender, String[] args) throws IOException, ControllerException {
        if (args.length < 2) {
            sender.sendMessage("Usage: /chub stop <instance>");
            return;
        }
        authorizeOwner(sender, args[1]);
        InstanceDescriptor instance = this.controller.stopInstance(args[1]);
        sender.sendMessage("Instance is " + instance.status().label().toLowerCase() + ": " + instance.id());
    }

    private void restart(CommandSender sender, String[] args) throws IOException, ControllerException {
        if (args.length < 2) {
            sender.sendMessage("Usage: /chub restart <instance>");
            return;
        }
        authorizeOwner(sender, args[1]);
        InstanceDescriptor instance = this.controller.restartInstance(args[1]);
        sender.sendMessage("Instance is " + instance.status().label().toLowerCase() + ": " + instance.id());
    }

    private void delete(CommandSender sender, String[] args) throws IOException, ControllerException {
        if (args.length < 3 || !args[2].equalsIgnoreCase("confirm")) {
            sender.sendMessage("Usage: /chub delete <instance> confirm");
            return;
        }
        authorizeOwner(sender, args[1]);
        boolean deleted = this.controller.deleteInstance(args[1]);
        sender.sendMessage(deleted ? "Instance deleted: " + args[1] : "Instance not found: " + args[1]);
    }

    private void join(CommandSender sender, String[] args) throws IOException, ControllerException {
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
        if (!this.controller.canAccess(instance.id(), player.getUniqueId())) {
            sender.sendMessage("You are not whitelisted on this server.");
            return;
        }
        this.proxyBridge.registerAndConnect(player, instance, this.controller.listWhitelistEntries(instance.id()));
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
            if (args.length >= 2 && args[0].equalsIgnoreCase("seedfind")) {
                String current = args[args.length - 1].toLowerCase();
                return SEEDFIND_FLAGS.stream()
                    .filter(value -> value.startsWith(current))
                    .toList();
            }
            if (args.length == 2 && args[0].equalsIgnoreCase("whitelist")) {
                return List.of("list", "add", "remove").stream().filter(value -> value.startsWith(args[1].toLowerCase())).toList();
            }
            if (args.length == 3 && args[0].equalsIgnoreCase("whitelist")) {
                return this.controller.listInstances().stream()
                    .filter(instance -> !isTestingInstance(instance))
                    .filter(instance -> canOwn(sender, instance))
                    .map(InstanceDescriptor::id)
                    .filter(value -> value.startsWith(args[2].toLowerCase()))
                    .toList();
            }
            if (args.length == 2 && List.of("start", "stop", "restart", "delete", "join").contains(args[0].toLowerCase())) {
                boolean joining = args[0].equalsIgnoreCase("join") || args[0].equalsIgnoreCase("start");
                return this.controller.listInstances().stream()
                    .filter(instance -> !isTestingInstance(instance))
                    .filter(instance -> joining ? canAccess(sender, instance) : canOwn(sender, instance))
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

    private static void authorizeManagement(CommandSender sender) throws ControllerException {
        if (!canManage(sender)) {
            throw new ControllerException("Only Challenge Hub admins can manage servers.");
        }
    }

    private static boolean canManage(CommandSender sender) {
        return !(sender instanceof Player) || sender.hasPermission("challengehub.admin");
    }

    private boolean canAccess(CommandSender sender, InstanceDescriptor instance) {
        if (!(sender instanceof Player player)) {
            return true;
        }
        try {
            return this.controller.canAccess(instance.id(), player.getUniqueId());
        } catch (ControllerException | IOException exception) {
            return false;
        }
    }

    private boolean canOwn(CommandSender sender, InstanceDescriptor instance) {
        return !(sender instanceof Player player) || this.controller.isOwner(instance, player.getUniqueId());
    }

    private void authorizeOwner(CommandSender sender, String instanceId) throws IOException, ControllerException {
        if (!(sender instanceof Player player)) {
            return;
        }
        InstanceDescriptor instance = this.controller.instance(instanceId)
            .orElseThrow(() -> new ControllerException("Instance not found: " + instanceId));
        if (!this.controller.isOwner(instance, player.getUniqueId())) {
            throw new ControllerException("Only the server owner can manage this instance.");
        }
    }

    private void authorizeStart(CommandSender sender, String instanceId) throws IOException, ControllerException {
        if (sender instanceof Player player && !this.controller.canAccess(instanceId, player.getUniqueId())) {
            throw new ControllerException("You are not whitelisted on this server.");
        }
    }

    private void syncAccess(CommandSender sender, InstanceDescriptor instance, boolean moveUnauthorized) throws IOException, ControllerException {
        if (sender instanceof Player player) {
            this.proxyBridge.syncAccess(player, instance, this.controller.listWhitelistEntries(instance.id()), moveUnauthorized);
        }
    }

    private static boolean isTestingInstance(InstanceDescriptor instance) {
        return ChallengeServerController.HARDCORE_TESTING_INSTANCE_ID.equalsIgnoreCase(instance.id());
    }

    private void reply(CommandSender sender, String message) {
        this.plugin.getServer().getScheduler().runTask(this.plugin, () -> sender.sendMessage(message));
    }

    private static SeedSearchCriteria seedCriteria(String[] args) {
        boolean village = false;
        boolean lavaPool = false;
        boolean ruinedPortal = false;
        boolean ocean = false;
        boolean goodNether = false;
        int spawnRadius = 384;
        int villageRadius = 50;
        int structureRadius = 512;
        int lavaRadius = 256;
        int netherRadius = 512;
        int timeoutSeconds = 120;

        for (int index = 1; index < args.length; index++) {
            switch (args[index].toLowerCase()) {
                case "--village" -> village = true;
                case "--lava-pool" -> lavaPool = true;
                case "--ruined-portal" -> ruinedPortal = true;
                case "--ocean" -> ocean = true;
                case "--good-nether" -> goodNether = true;
                case "--timeout" -> timeoutSeconds = nextInt(args, ++index, "--timeout");
                case "--spawn-radius" -> spawnRadius = nextInt(args, ++index, "--spawn-radius");
                case "--village-radius" -> villageRadius = nextInt(args, ++index, "--village-radius");
                case "--structure-radius" -> structureRadius = nextInt(args, ++index, "--structure-radius");
                case "--lava-radius" -> lavaRadius = nextInt(args, ++index, "--lava-radius");
                case "--nether-radius" -> netherRadius = nextInt(args, ++index, "--nether-radius");
                default -> throw new IllegalArgumentException("Unknown seedfind flag: " + args[index]);
            }
        }
        return new SeedSearchCriteria(village, lavaPool, ruinedPortal, ocean, goodNether, spawnRadius, villageRadius, structureRadius, lavaRadius, netherRadius, timeoutSeconds);
    }

    private static int nextInt(String[] args, int index, String flag) {
        if (index >= args.length) {
            throw new IllegalArgumentException("Missing value for " + flag + ".");
        }
        try {
            return Integer.parseInt(args[index]);
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException("Invalid number for " + flag + ": " + args[index]);
        }
    }

    private static String seedMatches(SeedSearchResult result) {
        List<String> matches = result.matches().stream()
            .filter(match -> !"spawn".equals(match.feature()))
            .map(match -> match.feature() + " " + match.x() + " " + match.z())
            .toList();
        return matches.isEmpty() ? "spawn only" : String.join(", ", matches);
    }

    private static String seedIds(SeedSearchResult result) {
        return result.netherSeed().isPresent()
            ? "Overworld " + result.seed() + " | Nether " + result.netherSeed().getAsLong()
            : Long.toString(result.seed());
    }

    private static String rootMessage(Throwable throwable) {
        Throwable current = throwable;
        while (current.getCause() != null) {
            current = current.getCause();
        }
        return current.getMessage() == null ? current.getClass().getSimpleName() : current.getMessage();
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
