package io.github.la.challengehub.proxy;

import io.github.la.challengehub.controller.InstanceDescriptor;
import io.github.la.challengehub.controller.WhitelistEntry;
import java.io.ByteArrayOutputStream;
import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.UUID;
import java.util.List;
import org.bukkit.entity.Player;
import org.bukkit.plugin.messaging.PluginMessageListener;
import org.bukkit.plugin.java.JavaPlugin;

public final class HubProxyBridge implements PluginMessageListener {
    public static final String CHANNEL = "challengehub:control";

    private final JavaPlugin plugin;
    private TestingRequestHandler testingRequestHandler;

    public HubProxyBridge(JavaPlugin plugin) {
        this.plugin = plugin;
    }

    public void register() {
        this.plugin.getServer().getMessenger().registerOutgoingPluginChannel(this.plugin, CHANNEL);
        this.plugin.getServer().getMessenger().registerIncomingPluginChannel(this.plugin, CHANNEL, this);
    }

    public void unregister() {
        this.plugin.getServer().getMessenger().unregisterOutgoingPluginChannel(this.plugin, CHANNEL);
        this.plugin.getServer().getMessenger().unregisterIncomingPluginChannel(this.plugin, CHANNEL, this);
    }

    public void setTestingRequestHandler(TestingRequestHandler testingRequestHandler) {
        this.testingRequestHandler = testingRequestHandler;
    }

    @Override
    public void onPluginMessageReceived(String channel, Player player, byte[] message) {
        if (!CHANNEL.equals(channel) || this.testingRequestHandler == null) {
            return;
        }
        try (DataInputStream input = new DataInputStream(new ByteArrayInputStream(message))) {
            String action = input.readUTF();
            UUID claimedUuid = UUID.fromString(input.readUTF());
            if (!claimedUuid.equals(player.getUniqueId())) {
                this.plugin.getLogger().warning("Rejected testing request with mismatched player UUID.");
                return;
            }
            if ("testing_start".equals(action)) {
                this.testingRequestHandler.start(player);
            } else if ("testing_stop".equals(action)) {
                this.testingRequestHandler.stop(player);
            }
        } catch (IOException | IllegalArgumentException exception) {
            this.plugin.getLogger().warning("Rejected invalid testing request: " + exception.getMessage());
        }
    }

    public void registerAndConnect(Player player, InstanceDescriptor instance, List<WhitelistEntry> whitelist) throws IOException {
        send(player, output -> {
            output.writeUTF("register_and_connect");
            output.writeUTF(instance.id());
            output.writeUTF(instance.host());
            output.writeInt(instance.port());
            output.writeUTF(player.getUniqueId().toString());
            writeWhitelist(output, whitelist);
        });
    }

    public void syncAccess(Player carrier, InstanceDescriptor instance, List<WhitelistEntry> whitelist, boolean moveUnauthorizedToLobby) throws IOException {
        send(carrier, output -> {
            output.writeUTF("sync_access");
            output.writeUTF(instance.id());
            output.writeUTF(instance.host());
            output.writeInt(instance.port());
            output.writeBoolean(moveUnauthorizedToLobby);
            writeWhitelist(output, whitelist);
        });
    }

    public void unregister(Player player, String serverId) throws IOException {
        send(player, output -> {
            output.writeUTF("unregister");
            output.writeUTF(serverId);
        });
    }

    public void testingFailed(Player player, String message) throws IOException {
        send(player, output -> {
            output.writeUTF("testing_failed");
            output.writeUTF(player.getUniqueId().toString());
            output.writeUTF(message);
        });
    }

    private void send(Player player, MessageWriter writer) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (DataOutputStream output = new DataOutputStream(bytes)) {
            writer.write(output);
        }
        player.sendPluginMessage(this.plugin, CHANNEL, bytes.toByteArray());
    }

    private static void writeWhitelist(DataOutputStream output, List<WhitelistEntry> whitelist) throws IOException {
        output.writeInt(whitelist.size());
        for (WhitelistEntry entry : whitelist) {
            output.writeUTF(entry.uuid().toString());
        }
    }

    @FunctionalInterface
    private interface MessageWriter {
        void write(DataOutputStream output) throws IOException;
    }

    public interface TestingRequestHandler {
        void start(Player player);

        void stop(Player player);
    }
}
