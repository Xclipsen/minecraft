package io.github.la.challengeproxy;

import com.google.inject.Inject;
import com.velocitypowered.api.command.SimpleCommand;
import com.velocitypowered.api.event.Subscribe;
import com.velocitypowered.api.event.connection.PluginMessageEvent;
import com.velocitypowered.api.event.proxy.ProxyInitializeEvent;
import com.velocitypowered.api.plugin.Plugin;
import com.velocitypowered.api.plugin.annotation.DataDirectory;
import com.velocitypowered.api.proxy.Player;
import com.velocitypowered.api.proxy.ProxyServer;
import com.velocitypowered.api.proxy.ServerConnection;
import com.velocitypowered.api.proxy.server.RegisteredServer;
import com.velocitypowered.api.proxy.server.ServerInfo;
import com.velocitypowered.api.proxy.messages.MinecraftChannelIdentifier;
import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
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
import java.util.stream.Collectors;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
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

    private final ProxyServer server;
    private final Logger logger;
    private final Path dataDirectory;
    private Set<String> allowedSources = Set.of("lobby");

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
                RegisteredServer registeredServer = register(serverId, host, port);
                connect(playerUuid, registeredServer);
                return;
            }
            this.logger.warn("Unknown challengehub proxy action: {}", action);
        } catch (IOException | IllegalArgumentException exception) {
            this.logger.warn("Invalid challengehub proxy message", exception);
        }
    }

    private RegisteredServer register(String serverId, String host, int port) {
        Optional<RegisteredServer> existing = this.server.getServer(serverId);
        existing.ifPresent(server -> this.server.unregisterServer(server.getServerInfo()));

        ServerInfo info = new ServerInfo(serverId, InetSocketAddress.createUnresolved(host, port));
        RegisteredServer registered = this.server.registerServer(info);
        this.logger.info("Registered challenge server {} at {}:{}", serverId, host, port);
        return registered;
    }

    private void connect(UUID playerUuid, RegisteredServer target) {
        Optional<Player> player = this.server.getPlayer(playerUuid);
        if (player.isEmpty()) {
            this.logger.warn("Cannot connect offline player {} to {}", playerUuid, target.getServerInfo().getName());
            return;
        }
        player.get().createConnectionRequest(target).fireAndForget();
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
        } catch (IOException exception) {
            this.logger.warn("Could not load LaChallengeProxy config, using defaults", exception);
            this.allowedSources = Set.of("lobby");
        }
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
}
