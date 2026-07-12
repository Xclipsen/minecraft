package io.github.la.challengehub.proxy;

import io.github.la.challengehub.controller.InstanceDescriptor;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

public final class HubProxyBridge {
    public static final String CHANNEL = "challengehub:control";

    private final JavaPlugin plugin;

    public HubProxyBridge(JavaPlugin plugin) {
        this.plugin = plugin;
    }

    public void register() {
        this.plugin.getServer().getMessenger().registerOutgoingPluginChannel(this.plugin, CHANNEL);
    }

    public void unregister() {
        this.plugin.getServer().getMessenger().unregisterOutgoingPluginChannel(this.plugin, CHANNEL);
    }

    public void registerAndConnect(Player player, InstanceDescriptor instance) throws IOException {
        send(player, output -> {
            output.writeUTF("register_and_connect");
            output.writeUTF(instance.id());
            output.writeUTF(instance.host());
            output.writeInt(instance.port());
            output.writeUTF(player.getUniqueId().toString());
        });
    }

    private void send(Player player, MessageWriter writer) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (DataOutputStream output = new DataOutputStream(bytes)) {
            writer.write(output);
        }
        player.sendPluginMessage(this.plugin, CHANNEL, bytes.toByteArray());
    }

    @FunctionalInterface
    private interface MessageWriter {
        void write(DataOutputStream output) throws IOException;
    }
}
