package io.github.la.challengehub.controller;

import java.nio.file.Path;
import org.bukkit.plugin.java.JavaPlugin;

public record NetworkLayout(Path root, String host, int instanceStartPort, int maxInstances, int maxRunningInstanceHeapMiB) {
    public static NetworkLayout fromConfig(JavaPlugin plugin) {
        String rootSetting = plugin.getConfig().getString("network.root", "../..");
        Path root = Path.of(rootSetting);
        if (!root.isAbsolute()) {
            root = plugin.getServer().getWorldContainer().toPath().resolve(root);
        }
        root = root.normalize().toAbsolutePath();

        String host = plugin.getConfig().getString("network.host", "127.0.0.1");
        int instanceStartPort = plugin.getConfig().getInt("network.instance-start-port", 25600);
        int maxInstances = Math.max(1, plugin.getConfig().getInt("network.max-instances", 8));
        int maxRunningInstanceHeapMiB = Math.max(1, plugin.getConfig().getInt("network.max-running-instance-heap-mib", 10_240));
        return new NetworkLayout(root, host, instanceStartPort, maxInstances, maxRunningInstanceHeapMiB);
    }
}
