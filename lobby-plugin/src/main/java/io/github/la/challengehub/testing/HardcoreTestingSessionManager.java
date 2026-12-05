package io.github.la.challengehub.testing;

import io.github.la.challengehub.controller.ChallengeServerController;
import io.github.la.challengehub.controller.ControllerException;
import io.github.la.challengehub.controller.InstanceDescriptor;
import io.github.la.challengehub.controller.TestingCopyProgress;
import io.github.la.challengehub.proxy.HubProxyBridge;
import java.io.IOException;
import java.time.Duration;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.title.Title;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

public final class HardcoreTestingSessionManager implements HubProxyBridge.TestingRequestHandler {
    private static final long READY_TIMEOUT_MILLIS = 120_000L;

    private final JavaPlugin plugin;
    private final ChallengeServerController controller;
    private final HubProxyBridge proxyBridge;
    private final boolean enabled;
    private final Set<UUID> allowedPlayers;
    private final Map<UUID, BukkitTask> titleAnimations = new ConcurrentHashMap<>();
    private boolean operationInProgress;
    private volatile boolean shuttingDown;

    public HardcoreTestingSessionManager(JavaPlugin plugin, ChallengeServerController controller, HubProxyBridge proxyBridge) {
        this.plugin = plugin;
        this.controller = controller;
        this.proxyBridge = proxyBridge;
        this.enabled = plugin.getConfig().getBoolean("testing.enabled", false);
        this.allowedPlayers = parseAllowedPlayers(plugin.getConfig().getStringList("testing.allowed-player-uuids"));
    }

    @Override
    public void start(Player player) {
        if (!authorize(player) || !beginOperation(player)) {
            return;
        }
        AtomicReference<TestingCopyProgress> progress = new AtomicReference<>();
        startTitleAnimation(player, "CREATING TEST COPY", () -> formatProgress(progress.get()), NamedTextColor.RED);
        UUID playerUuid = player.getUniqueId();
        String playerName = player.getName();
        this.plugin.getServer().getScheduler().runTaskAsynchronously(this.plugin, () -> {
            InstanceDescriptor testing;
            try {
                testing = this.controller.startHardcoreTesting(playerUuid, playerName, progress::set);
            } catch (IOException | ControllerException | RuntimeException | LinkageError exception) {
                finishFailure(playerUuid, "Testing could not be started: " + exception.getMessage());
                return;
            }
            try {
                InstanceDescriptor ready = waitUntilReady(testing.id());
                var whitelist = this.controller.listWhitelistEntries(ready.id());
                finishSuccess(playerUuid, online -> this.proxyBridge.registerAndConnect(online, ready, whitelist), true);
            } catch (IOException | ControllerException | RuntimeException | LinkageError exception) {
                rollbackFailedStart(exception);
                finishFailure(playerUuid, "Testing could not be started: " + exception.getMessage());
            }
        });
    }

    @Override
    public void stop(Player player) {
        if (!authorize(player) || !beginOperation(player)) {
            return;
        }
        startTitleAnimation(player, "RESTORING HARDCORE", () -> "Discarding testing changes", NamedTextColor.GREEN);
        UUID playerUuid = player.getUniqueId();
        this.plugin.getServer().getScheduler().runTaskAsynchronously(this.plugin, () -> {
            try {
                InstanceDescriptor hardcore = this.controller.stopHardcoreTesting();
                InstanceDescriptor ready = waitUntilReady(hardcore.id());
                this.controller.finishHardcoreTesting();
                var whitelist = this.controller.listWhitelistEntries(ready.id());
                finishSuccess(playerUuid, online -> {
                    this.proxyBridge.unregister(online, ChallengeServerController.HARDCORE_TESTING_INSTANCE_ID);
                    this.proxyBridge.registerAndConnect(online, ready, whitelist);
                }, false);
            } catch (IOException | ControllerException | RuntimeException | LinkageError exception) {
                finishFailure(playerUuid, "Testing could not be stopped: " + exception.getMessage());
            }
        });
    }

    private boolean authorize(Player player) {
        if (!this.enabled || !this.allowedPlayers.contains(player.getUniqueId())) {
            failNow(player, "You cannot use local testing mode.");
            return false;
        }
        return true;
    }

    private synchronized boolean beginOperation(Player player) {
        if (this.operationInProgress) {
            failNow(player, "A testing operation is already running.");
            return false;
        }
        this.operationInProgress = true;
        return true;
    }

    private InstanceDescriptor waitUntilReady(String instanceId) throws IOException, ControllerException {
        long deadline = System.currentTimeMillis() + READY_TIMEOUT_MILLIS;
        while (System.currentTimeMillis() < deadline) {
            InstanceDescriptor instance = this.controller.instance(instanceId)
                .orElseThrow(() -> new ControllerException("Instance disappeared while starting: " + instanceId));
            if (instance.ready()) {
                return instance;
            }
            try {
                Thread.sleep(500L);
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                throw new ControllerException("Interrupted while waiting for " + instanceId + ".");
            }
        }
        throw new ControllerException("Timed out while starting " + instanceId + ".");
    }

    private void finishSuccess(UUID playerUuid, PlayerAction action, boolean rollbackIfOffline) {
        if (this.shuttingDown || !this.plugin.isEnabled()) {
            return;
        }
        this.plugin.getServer().getScheduler().runTask(this.plugin, () -> {
            stopTitleAnimation(playerUuid);
            endOperation();
            Player player = this.plugin.getServer().getPlayer(playerUuid);
            if (player == null) {
                this.plugin.getLogger().warning("Testing operation completed, but the requesting player is offline: " + playerUuid);
                if (rollbackIfOffline) {
                    this.plugin.getServer().getScheduler().runTaskAsynchronously(this.plugin, () -> rollbackFailedStart(null));
                }
                return;
            }
            try {
                action.run(player);
            } catch (IOException exception) {
                failNow(player, "Proxy-Transfer fehlgeschlagen: " + exception.getMessage());
            }
        });
    }

    private void rollbackFailedStart(Throwable originalFailure) {
        try {
            InstanceDescriptor hardcore = this.controller.stopHardcoreTesting();
            waitUntilReady(hardcore.id());
            this.controller.finishHardcoreTesting();
        } catch (IOException | ControllerException | RuntimeException | LinkageError rollbackException) {
            if (originalFailure != null) {
                originalFailure.addSuppressed(rollbackException);
            }
            this.plugin.getLogger().severe("Could not roll back failed testing session: " + rollbackException.getMessage());
        }
    }

    private void finishFailure(UUID playerUuid, String message) {
        if (this.shuttingDown || !this.plugin.isEnabled()) {
            return;
        }
        this.plugin.getServer().getScheduler().runTask(this.plugin, () -> {
            stopTitleAnimation(playerUuid);
            endOperation();
            Player player = this.plugin.getServer().getPlayer(playerUuid);
            if (player != null) {
                failNow(player, message);
            } else {
                this.plugin.getLogger().warning(message);
            }
        });
    }

    private synchronized void endOperation() {
        this.operationInProgress = false;
    }

    private void failNow(Player player, String message) {
        stopTitleAnimation(player.getUniqueId());
        player.sendMessage(message);
        showTitle(player, "TESTING FAILED", message, NamedTextColor.RED);
        try {
            this.proxyBridge.testingFailed(player, message);
        } catch (IOException exception) {
            this.plugin.getLogger().warning("Could not report testing failure to proxy: " + exception.getMessage());
        }
    }

    private static void showTitle(Player player, String title, String subtitle, NamedTextColor color) {
        player.showTitle(Title.title(Component.text(title, color), Component.text(subtitle, NamedTextColor.WHITE)));
    }

    private void startTitleAnimation(Player player, String title, Supplier<String> subtitle, NamedTextColor color) {
        stopTitleAnimation(player.getUniqueId());
        int[] frame = {0};
        Title.Times times = Title.Times.times(Duration.ZERO, Duration.ofMillis(750L), Duration.ZERO);
        BukkitTask task = this.plugin.getServer().getScheduler().runTaskTimer(this.plugin, () -> {
            Player online = this.plugin.getServer().getPlayer(player.getUniqueId());
            if (online == null) {
                stopTitleAnimation(player.getUniqueId());
                return;
            }
            int dotCount = frame[0] % 3 + 1;
            frame[0]++;
            online.showTitle(Title.title(
                Component.text(title + ".".repeat(dotCount), color),
                Component.text(subtitle.get(), NamedTextColor.WHITE),
                times
            ));
        }, 0L, 10L);
        this.titleAnimations.put(player.getUniqueId(), task);
    }

    private static String formatProgress(TestingCopyProgress progress) {
        if (progress == null || progress.phase() == TestingCopyProgress.Phase.SCANNING) {
            return "Scanning world files...";
        }
        if (progress.phase() == TestingCopyProgress.Phase.STARTING) {
            return "Copy complete - starting the test server...";
        }
        long total = Math.max(1L, progress.totalBytes());
        long copied = Math.min(progress.copiedBytes(), total);
        int percent = (int) Math.min(100L, copied * 100L / total);
        double copiedGiB = copied / (1024.0D * 1024.0D * 1024.0D);
        double totalGiB = total / (1024.0D * 1024.0D * 1024.0D);
        long elapsedMillis = Math.max(1L, System.currentTimeMillis() - progress.startedAtMillis());
        double bytesPerSecond = copied * 1000.0D / elapsedMillis;
        long etaSeconds = bytesPerSecond <= 0.0D ? 0L : Math.max(0L, Math.round((total - copied) / bytesPerSecond));
        return String.format(java.util.Locale.ROOT, "%d%% - %.1f / %.1f GiB - ETA %s", percent, copiedGiB, totalGiB, formatDuration(etaSeconds));
    }

    private static String formatDuration(long seconds) {
        if (seconds < 60L) {
            return seconds + "s";
        }
        return (seconds / 60L) + "m " + (seconds % 60L) + "s";
    }

    private void stopTitleAnimation(UUID playerUuid) {
        BukkitTask task = this.titleAnimations.remove(playerUuid);
        if (task != null) {
            task.cancel();
        }
    }

    public void shutdown() {
        this.shuttingDown = true;
        this.titleAnimations.values().forEach(BukkitTask::cancel);
        this.titleAnimations.clear();
    }

    private static Set<UUID> parseAllowedPlayers(Iterable<String> values) {
        Set<UUID> result = new HashSet<>();
        for (String value : values) {
            try {
                result.add(UUID.fromString(value));
            } catch (IllegalArgumentException ignored) {
                // Invalid entries remain unauthorized.
            }
        }
        return Set.copyOf(result);
    }

    @FunctionalInterface
    private interface PlayerAction {
        void run(Player player) throws IOException;
    }
}
