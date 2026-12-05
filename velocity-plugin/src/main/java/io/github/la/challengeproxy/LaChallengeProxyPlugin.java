package io.github.la.challengeproxy;

import com.google.inject.Inject;
import com.velocitypowered.api.command.SimpleCommand;
import com.velocitypowered.api.event.Subscribe;
import com.velocitypowered.api.event.connection.PluginMessageEvent;
import com.velocitypowered.api.event.connection.DisconnectEvent;
import com.velocitypowered.api.event.proxy.ProxyInitializeEvent;
import com.velocitypowered.api.event.player.ServerPreConnectEvent;
import com.velocitypowered.api.plugin.Plugin;
import com.velocitypowered.api.plugin.annotation.DataDirectory;
import com.velocitypowered.api.proxy.Player;
import com.velocitypowered.api.proxy.ProxyServer;
import com.velocitypowered.api.proxy.ServerConnection;
import com.velocitypowered.api.proxy.server.RegisteredServer;
import com.velocitypowered.api.proxy.server.ServerInfo;
import com.velocitypowered.api.proxy.messages.MinecraftChannelIdentifier;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.InetSocketAddress;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Locale;
import java.util.Optional;
import java.util.Properties;
import java.util.Set;
import java.util.UUID;
import java.util.List;
import java.util.ArrayList;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.stream.Collectors;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.title.Title;
import org.slf4j.Logger;

@Plugin(
    id = "lachallengeproxy",
    name = "LaChallengeProxy",
    version = "0.1.0",
    description = "Runtime server registration and transfer bridge for LaChallengeHub.",
    authors = {"la"}
)
public final class LaChallengeProxyPlugin {
    private static final MinecraftChannelIdentifier CHANNEL = MinecraftChannelIdentifier.from("challengehub:control");
    private static final Set<String> PERSISTENT_PRIVATE_SERVERS = Set.of("normal", "hardcore", "pvp");

    private final ProxyServer server;
    private final Logger logger;
    private final Path dataDirectory;
    private Set<String> allowedSources = Set.of("lobby");
    private Set<UUID> testingAllowedPlayers = Set.of();
    private boolean testingEnabled;
    private final ConcurrentMap<UUID, TestingState> testingStates = new ConcurrentHashMap<>();
    private final ConcurrentMap<String, Set<UUID>> accessLists = new ConcurrentHashMap<>();

    @Inject
    public LaChallengeProxyPlugin(ProxyServer server, Logger logger, @DataDirectory Path dataDirectory) {
        this.server = server;
        this.logger = logger;
        this.dataDirectory = dataDirectory;
    }

    @Subscribe
    public void onProxyInitialize(ProxyInitializeEvent event) {
        loadConfig();
        this.server.getChannelRegistrar().register(CHANNEL);
        this.server.getCommandManager().register("lobby", new LobbyCommand());
        this.server.getCommandManager().register("testing", new TestingCommand());
        this.logger.info("LaChallengeProxy listening on {}", CHANNEL.getId());
    }

    @Subscribe
    public void onPluginMessage(PluginMessageEvent event) {
        if (!CHANNEL.equals(event.getIdentifier())) {
            return;
        }
        event.setResult(PluginMessageEvent.ForwardResult.handled());
        if (!(event.getSource() instanceof ServerConnection source)) {
            return;
        }
        String sourceName = source.getServerInfo().getName().toLowerCase(Locale.ROOT);
        if (!this.allowedSources.contains(sourceName)) {
            this.logger.warn("Ignoring challengehub message from disallowed source {}", sourceName);
            return;
        }

        try (DataInputStream input = new DataInputStream(new ByteArrayInputStream(event.getData()))) {
            String action = input.readUTF();
            if ("register_and_connect".equals(action)) {
                String serverId = sanitizeServerId(input.readUTF());
                String host = input.readUTF();
                int port = input.readInt();
                UUID playerUuid = UUID.fromString(input.readUTF());
                Set<UUID> allowedPlayers = readAccessList(input);
                this.accessLists.put(serverId, allowedPlayers);
                RegisteredServer registeredServer = register(serverId, host, port);
                connect(playerUuid, registeredServer, serverId);
                return;
            }
            if ("sync_access".equals(action)) {
                String serverId = sanitizeServerId(input.readUTF());
                String host = input.readUTF();
                int port = input.readInt();
                boolean moveUnauthorizedToLobby = input.readBoolean();
                Set<UUID> allowedPlayers = readAccessList(input);
                this.accessLists.put(serverId, allowedPlayers);
                RegisteredServer registeredServer = register(serverId, host, port);
                if (moveUnauthorizedToLobby) {
                    moveUnauthorizedPlayersToLobby(registeredServer, allowedPlayers);
                }
                return;
            }
            if ("unregister".equals(action)) {
                String serverId = sanitizeServerId(input.readUTF());
                this.server.getServer(serverId).ifPresent(registered -> this.server.unregisterServer(registered.getServerInfo()));
                this.accessLists.remove(serverId);
                return;
            }
            if ("testing_failed".equals(action)) {
                UUID playerUuid = UUID.fromString(input.readUTF());
                String message = input.readUTF();
                this.testingStates.remove(playerUuid);
                this.server.getPlayer(playerUuid).ifPresent(player -> player.sendMessage(Component.text(message, NamedTextColor.RED)));
                return;
            }
            this.logger.warn("Unknown challengehub proxy action: {}", action);
        } catch (IOException | IllegalArgumentException exception) {
            this.logger.warn("Invalid challengehub proxy message", exception);
        }
    }

    @Subscribe
    public void onDisconnect(DisconnectEvent event) {
        this.testingStates.remove(event.getPlayer().getUniqueId());
    }

    @Subscribe
    public void onServerPreConnect(ServerPreConnectEvent event) {
        String serverId = event.getOriginalServer().getServerInfo().getName().toLowerCase(Locale.ROOT);
        Set<UUID> allowedPlayers = this.accessLists.get(serverId);
        if (allowedPlayers == null && !PERSISTENT_PRIVATE_SERVERS.contains(serverId)) {
            return;
        }
        if (allowedPlayers != null && allowedPlayers.contains(event.getPlayer().getUniqueId())) {
            return;
        }
        event.setResult(ServerPreConnectEvent.ServerResult.denied());
        event.getPlayer().sendMessage(Component.text("You are not whitelisted on this server.", NamedTextColor.RED));
    }

    private RegisteredServer register(String serverId, String host, int port) {
        Optional<RegisteredServer> existing = this.server.getServer(serverId);
        InetSocketAddress address = InetSocketAddress.createUnresolved(host, port);
        if (existing.isPresent()) {
            RegisteredServer registered = existing.get();
            if (registered.getServerInfo().getAddress().equals(address) || !registered.getPlayersConnected().isEmpty()) {
                return registered;
            }
            this.server.unregisterServer(registered.getServerInfo());
        }

        ServerInfo info = new ServerInfo(serverId, address);
        RegisteredServer registered = this.server.registerServer(info);
        this.logger.info("Registered challenge server {} at {}:{}", serverId, host, port);
        return registered;
    }

    private Set<UUID> readAccessList(DataInputStream input) throws IOException {
        int count = input.readInt();
        if (count < 0 || count > 10_000) {
            throw new IOException("Invalid access-list size: " + count);
        }
        Set<UUID> allowedPlayers = ConcurrentHashMap.newKeySet();
        for (int index = 0; index < count; index++) {
            allowedPlayers.add(UUID.fromString(input.readUTF()));
        }
        return Set.copyOf(allowedPlayers);
    }

    private void moveUnauthorizedPlayersToLobby(RegisteredServer target, Set<UUID> allowedPlayers) {
        Optional<RegisteredServer> lobby = this.server.getServer("lobby");
        if (lobby.isEmpty()) {
            this.logger.warn("Cannot move removed whitelist members because the lobby is not registered.");
            return;
        }
        for (Player player : target.getPlayersConnected()) {
            if (!allowedPlayers.contains(player.getUniqueId())) {
                player.sendMessage(Component.text("Your whitelist access was removed. Returning to lobby.", NamedTextColor.YELLOW));
                player.createConnectionRequest(lobby.get()).fireAndForget();
            }
        }
    }

    private void connect(UUID playerUuid, RegisteredServer target, String serverId) {
        Optional<Player> player = this.server.getPlayer(playerUuid);
        if (player.isEmpty()) {
            this.logger.warn("Cannot connect offline player {} to {}", playerUuid, target.getServerInfo().getName());
            return;
        }
        Player onlinePlayer = player.get();
        boolean enteringTesting = "hardcore-testing".equals(serverId);
        boolean returningToHardcore = "hardcore".equals(serverId) && this.testingStates.get(playerUuid) == TestingState.STOPPING;
        if (enteringTesting) {
            showTitle(onlinePlayer, "TEST SERVER READY", "Connecting to the isolated copy...", NamedTextColor.RED);
        } else if (returningToHardcore) {
            showTitle(onlinePlayer, "HARDCORE RESTORED", "Returning to the original world...", NamedTextColor.GREEN);
        }
        onlinePlayer.createConnectionRequest(target).connect().whenComplete((result, failure) -> {
            if (failure != null || result == null || !result.isSuccessful()) {
                failTesting(onlinePlayer, "Automatic server transfer failed. Please try again.");
                return;
            }
            if (enteringTesting) {
                this.testingStates.put(playerUuid, TestingState.ACTIVE);
                showTitle(onlinePlayer, "TESTING MODE", "Changes will not be saved", NamedTextColor.RED);
            } else if (returningToHardcore) {
                this.testingStates.remove(playerUuid);
                showTitle(onlinePlayer, "BACK TO HARDCORE", "Testing changes were discarded", NamedTextColor.GREEN);
            }
        });
    }

    private void loadConfig() {
        try {
            Files.createDirectories(this.dataDirectory);
            Path config = this.dataDirectory.resolve("config.properties");
            if (!Files.isRegularFile(config)) {
                try (InputStream defaults = getClass().getClassLoader().getResourceAsStream("config.properties")) {
                    if (defaults != null) {
                        Files.copy(defaults, config);
                    }
                }
            }
            Properties properties = new Properties();
            if (Files.isRegularFile(config)) {
                try (InputStream input = Files.newInputStream(config)) {
                    properties.load(input);
                }
            }
            String rawAllowedSources = properties.getProperty("allowed-sources", "lobby");
            this.allowedSources = Arrays.stream(rawAllowedSources.split(","))
                .map(value -> value.trim().toLowerCase(Locale.ROOT))
                .filter(value -> !value.isBlank())
                .collect(Collectors.toUnmodifiableSet());
            this.testingEnabled = Boolean.parseBoolean(properties.getProperty("testing-enabled", "false"));
            this.testingAllowedPlayers = Arrays.stream(properties.getProperty("testing-allowed-player-uuids", "").split(","))
                .map(String::trim)
                .filter(value -> !value.isBlank())
                .map(this::parseUuid)
                .flatMap(Optional::stream)
                .collect(Collectors.toUnmodifiableSet());
        } catch (IOException exception) {
            this.logger.warn("Could not load LaChallengeProxy config, using defaults", exception);
            this.allowedSources = Set.of("lobby");
            this.testingEnabled = false;
            this.testingAllowedPlayers = Set.of();
        }
    }

    private Optional<UUID> parseUuid(String value) {
        try {
            return Optional.of(UUID.fromString(value));
        } catch (IllegalArgumentException exception) {
            this.logger.warn("Ignoring invalid testing player UUID in config: {}", value);
            return Optional.empty();
        }
    }

    private void stageTestingRequest(Player player, boolean stop) {
        Optional<RegisteredServer> lobby = this.server.getServer("lobby");
        if (lobby.isEmpty()) {
            failTesting(player, "Lobby server is not registered.");
            return;
        }

        List<CompletableFuture<Boolean>> transfers = new ArrayList<>();
        if (!stop) {
            player.getCurrentServer().ifPresent(connection -> {
                for (Player connected : connection.getServer().getPlayersConnected()) {
                    if (!connected.getUniqueId().equals(player.getUniqueId())) {
                        connected.sendMessage(Component.text("Hardcore testing started; waiting in lobby.", NamedTextColor.YELLOW));
                        transfers.add(connected.createConnectionRequest(lobby.get()).connect().thenApply(result -> result.isSuccessful()));
                    }
                }
            });
        }
        transfers.add(player.createConnectionRequest(lobby.get()).connect().thenApply(result -> result.isSuccessful()));

        CompletableFuture.allOf(transfers.toArray(CompletableFuture[]::new)).whenComplete((ignored, failure) -> {
            if (failure != null || transfers.stream().anyMatch(transfer -> !transfer.join())) {
                failTesting(player, "Not all Hardcore players could be moved to the lobby. Testing was cancelled.");
                return;
            }
            try {
                byte[] message = testingMessage(stop ? "testing_stop" : "testing_start", player.getUniqueId());
                boolean sent = player.getCurrentServer()
                    .filter(connection -> "lobby".equalsIgnoreCase(connection.getServerInfo().getName()))
                    .map(connection -> connection.sendPluginMessage(CHANNEL, message))
                    .orElse(false);
                if (!sent) {
                    failTesting(player, "Lobby did not accept the testing request.");
                }
            } catch (IOException exception) {
                failTesting(player, "Could not encode the testing request.");
            }
        });
    }

    private void failTesting(Player player, String message) {
        this.testingStates.remove(player.getUniqueId());
        player.sendMessage(Component.text(message, NamedTextColor.RED));
        showTitle(player, "TESTING FAILED", message, NamedTextColor.RED);
    }

    private static void showTitle(Player player, String title, String subtitle, NamedTextColor color) {
        player.showTitle(Title.title(Component.text(title, color), Component.text(subtitle, NamedTextColor.WHITE)));
    }

    private static byte[] testingMessage(String action, UUID playerUuid) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (DataOutputStream output = new DataOutputStream(bytes)) {
            output.writeUTF(action);
            output.writeUTF(playerUuid.toString());
        }
        return bytes.toByteArray();
    }

    private static String sanitizeServerId(String value) {
        String sanitized = value.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_-]+", "-").replaceAll("(^-|-$)", "");
        if (sanitized.isBlank()) {
            throw new IllegalArgumentException("server id is blank after sanitizing");
        }
        return sanitized;
    }

    private final class LobbyCommand implements SimpleCommand {
        @Override
        public void execute(Invocation invocation) {
            if (!(invocation.source() instanceof Player player)) {
                invocation.source().sendMessage(Component.text("Only players can use /lobby.", NamedTextColor.RED));
                return;
            }
            Optional<RegisteredServer> lobby = server.getServer("lobby");
            if (lobby.isEmpty()) {
                player.sendMessage(Component.text("Lobby server is not registered.", NamedTextColor.RED));
                return;
            }
            player.createConnectionRequest(lobby.get()).fireAndForget();
            player.sendMessage(Component.text("Connecting to lobby...", NamedTextColor.AQUA));
        }
    }

    private final class TestingCommand implements SimpleCommand {
        @Override
        public void execute(Invocation invocation) {
            if (!(invocation.source() instanceof Player player)) {
                invocation.source().sendMessage(Component.text("Only players can use /testing.", NamedTextColor.RED));
                return;
            }
            if (!testingEnabled || !testingAllowedPlayers.contains(player.getUniqueId())) {
                player.sendMessage(Component.text("You cannot use local testing mode.", NamedTextColor.RED));
                return;
            }

            boolean stop = invocation.arguments().length == 1 && "stop".equalsIgnoreCase(invocation.arguments()[0]);
            if (invocation.arguments().length > 0 && !stop) {
                player.sendMessage(Component.text("Usage: /testing [stop]", NamedTextColor.RED));
                return;
            }
            String currentServer = player.getCurrentServer()
                .map(connection -> connection.getServerInfo().getName().toLowerCase(Locale.ROOT))
                .orElse("");
            if (!stop && !"hardcore".equals(currentServer)) {
                player.sendMessage(Component.text("Start testing from the Hardcore server.", NamedTextColor.RED));
                return;
            }
            TestingState currentState = testingStates.get(player.getUniqueId());
            if (stop && currentState != TestingState.ACTIVE
                && !"hardcore-testing".equals(currentServer)
                && !"lobby".equals(currentServer)) {
                player.sendMessage(Component.text("No active testing session was found.", NamedTextColor.RED));
                return;
            }
            TestingState requestedState = stop ? TestingState.STOPPING : TestingState.STARTING;
            if (currentState == TestingState.STARTING || currentState == TestingState.STOPPING) {
                player.sendMessage(Component.text("A testing operation is already running.", NamedTextColor.YELLOW));
                return;
            }
            testingStates.put(player.getUniqueId(), requestedState);
            player.sendMessage(Component.text(stop ? "Stopping testing..." : "Creating Hardcore test copy...", NamedTextColor.YELLOW));
            showTitle(
                player,
                stop ? "LEAVING TESTING" : "STARTING TESTING",
                stop ? "Discarding changes and restoring Hardcore..." : "Moving everyone to the lobby...",
                stop ? NamedTextColor.GREEN : NamedTextColor.RED
            );
            stageTestingRequest(player, stop);
        }

        @Override
        public List<String> suggest(Invocation invocation) {
            if (invocation.arguments().length <= 1) {
                return List.of("stop");
            }
            return List.of();
        }
    }

    private enum TestingState {
        STARTING,
        ACTIVE,
        STOPPING
    }
}
