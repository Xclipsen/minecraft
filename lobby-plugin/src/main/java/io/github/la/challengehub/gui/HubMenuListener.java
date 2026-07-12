package io.github.la.challengehub.gui;

import io.github.la.challengehub.controller.ChallengeServerController;
import io.github.la.challengehub.controller.ControllerException;
import io.github.la.challengehub.controller.InstanceCreateOptions;
import io.github.la.challengehub.controller.InstanceDescriptor;
import io.github.la.challengehub.controller.InstanceStatus;
import io.github.la.challengehub.proxy.HubProxyBridge;
import io.github.la.challengehub.seed.SeedFinderService;
import io.github.la.challengehub.seed.SeedSearchCriteria;
import io.github.la.challengehub.seed.SeedSearchResult;
import io.papermc.paper.event.player.AsyncChatEvent;
import java.io.IOException;
import java.io.InputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.java.JavaPlugin;

public final class HubMenuListener implements Listener {
    private final JavaPlugin plugin;
    private final ChallengeServerController controller;
    private final HubProxyBridge proxyBridge;
    private final SeedFinderService seedFinderService;
    private final Map<UUID, CreatorDraft> drafts = new ConcurrentHashMap<>();
    private final Map<UUID, CreatorDraft> awaitingName = new ConcurrentHashMap<>();

    public HubMenuListener(JavaPlugin plugin, ChallengeServerController controller, HubProxyBridge proxyBridge, SeedFinderService seedFinderService) {
        this.plugin = plugin;
        this.controller = controller;
        this.proxyBridge = proxyBridge;
        this.seedFinderService = seedFinderService;
    }

    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        if (event.getInventory().getHolder() instanceof HubMenu menu) {
            handleHubClick(event, menu);
            return;
        }
        if (event.getInventory().getHolder() instanceof CreateMenu menu) {
            handleCreateClick(event, menu);
            return;
        }
        if (event.getInventory().getHolder() instanceof ChallengePresetMenu menu) {
            handlePresetClick(event, menu);
            return;
        }
        if (event.getInventory().getHolder() instanceof ChallengeSettingsMenu menu) {
            handleSettingsClick(event, menu);
            return;
        }
        if (event.getInventory().getHolder() instanceof DeleteConfirmMenu menu) {
            handleDeleteConfirmClick(event, menu);
            return;
        }
        if (event.getInventory().getHolder() instanceof ResetConfirmMenu menu) {
            handleResetConfirmClick(event, menu);
        }
    }

    @EventHandler
    public void onChatName(AsyncChatEvent event) {
        Player player = event.getPlayer();
        CreatorDraft draft = this.awaitingName.remove(player.getUniqueId());
        if (draft == null) {
            return;
        }
        event.setCancelled(true);
        String rawName = PlainTextComponentSerializer.plainText().serialize(event.message()).trim();
        String displayName = cleanDisplayName(rawName);
        draft.displayName(displayName.isBlank() ? player.getName() + "-challenge" : displayName);
        this.drafts.put(player.getUniqueId(), draft);
        this.plugin.getServer().getScheduler().runTask(this.plugin, () -> {
            try {
                player.sendMessage("Server name set: " + draft.displayName());
                openCreator(player);
            } catch (IOException exception) {
                player.sendMessage("ChallengeHub: " + exception.getMessage());
            }
        });
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        UUID playerUuid = event.getPlayer().getUniqueId();
        this.awaitingName.remove(playerUuid);
        this.seedFinderService.cancel(playerUuid);
    }

    private void handleHubClick(InventoryClickEvent event, HubMenu menu) {
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player)) {
            return;
        }
        HubMenuAction action = menu.action(event.getRawSlot());
        if (action == null) {
            return;
        }
        try {
            if (action.type() == HubMenuActionType.OPEN_CREATOR) {
                openCreator(player);
                return;
            }
            if (action.type() == HubMenuActionType.HARDCORE) {
                handleHardcoreClick(event, menu, player);
                return;
            }
            if (action.type() == HubMenuActionType.PVP) {
                handlePvpClick(event, menu, player);
                return;
            }
            InstanceDescriptor instance = this.controller.instance(action.value()).orElse(null);
            if (instance == null) {
                player.sendMessage("Instance not found.");
                return;
            }
            if (event.isRightClick() && event.isShiftClick()) {
                player.openInventory(new DeleteConfirmMenu(instance).inventory());
                return;
            }
            if (event.isLeftClick() && event.isShiftClick()) {
                this.controller.restartInstance(instance.id());
                player.sendMessage("Instance is restarting: " + instance.id());
                menu.render(player);
                return;
            }
            if (event.isRightClick()) {
                if (instance.status() == InstanceStatus.STOPPING) {
                    player.sendMessage("Instance is already stopping: " + instance.id());
                } else if (instance.status() == InstanceStatus.ONLINE || instance.status() == InstanceStatus.STARTING || instance.status() == InstanceStatus.RESTARTING) {
                    this.controller.stopInstance(instance.id());
                    player.sendMessage("Instance is stopping: " + instance.id());
                } else {
                    this.controller.startInstance(instance.id());
                    player.sendMessage("Instance is starting: " + instance.id());
                }
                menu.render(player);
                return;
            }
            if (instance.status() == InstanceStatus.STOPPING) {
                player.sendMessage("Instance is stopping: " + instance.id());
                return;
            }
            if (instance.status() == InstanceStatus.STOPPED || instance.status() == InstanceStatus.CRASHED) {
                InstanceDescriptor started = this.controller.startInstance(instance.id());
                player.sendMessage("Instance is starting: " + started.id() + ". Connecting soon.");
                menu.render(player);
                this.plugin.getServer().getScheduler().runTaskLater(this.plugin, () -> scheduleConnectWhenReady(player, started), 40L);
                return;
            }
            scheduleConnectWhenReady(player, instance);
        } catch (ControllerException | IOException exception) {
            player.sendMessage("ChallengeHub: " + exception.getMessage());
        }
    }

    private void handleHardcoreClick(InventoryClickEvent event, HubMenu menu, Player player) throws IOException, ControllerException {
        playClick(player);
        if (event.isRightClick() && event.isShiftClick()) {
            if (this.controller.instance(ChallengeServerController.HARDCORE_INSTANCE_ID).isEmpty()) {
                player.sendMessage("Hardcore server has not been created yet.");
                return;
            }
            openResetConfirm(player);
            return;
        }

        InstanceDescriptor instance = this.controller.ensureHardcoreInstance(player.getUniqueId(), player.getName());
        if (event.isLeftClick() && event.isShiftClick()) {
            this.controller.restartInstance(instance.id());
            player.sendMessage("Hardcore server is restarting.");
            menu.render(player);
            return;
        }
        if (event.isRightClick()) {
            if (instance.status() == InstanceStatus.STOPPING) {
                player.sendMessage("Hardcore server is already stopping.");
            } else if (instance.status() == InstanceStatus.ONLINE || instance.status() == InstanceStatus.STARTING || instance.status() == InstanceStatus.RESTARTING) {
                this.controller.stopInstance(instance.id());
                player.sendMessage("Hardcore server is stopping.");
            } else {
                this.controller.startInstance(instance.id());
                player.sendMessage("Hardcore server is starting.");
            }
            menu.render(player);
            return;
        }

        if (instance.status() == InstanceStatus.STOPPED || instance.status() == InstanceStatus.CRASHED) {
            instance = this.controller.startInstance(instance.id());
            player.sendMessage("Hardcore server is starting. Connecting soon.");
            InstanceDescriptor started = instance;
            this.plugin.getServer().getScheduler().runTaskLater(this.plugin, () -> scheduleConnectWhenReady(player, started), 40L);
            return;
        }
        if (instance.status() == InstanceStatus.STOPPING) {
            player.sendMessage("Hardcore server is stopping.");
            return;
        }
        scheduleConnectWhenReady(player, instance);
    }

    private void handlePvpClick(InventoryClickEvent event, HubMenu menu, Player player) throws IOException, ControllerException {
        playClick(player);
        if (event.isRightClick() && event.isShiftClick()) {
            player.sendMessage("PvP practice is protected and cannot be deleted from the hub.");
            return;
        }

        InstanceDescriptor instance = this.controller.ensurePvpInstance(player.getUniqueId(), player.getName());
        if (event.isLeftClick() && event.isShiftClick()) {
            this.controller.restartInstance(instance.id());
            player.sendMessage("PvP practice is restarting.");
            menu.render(player);
            return;
        }
        if (event.isRightClick()) {
            if (instance.status() == InstanceStatus.STOPPING) {
                player.sendMessage("PvP practice is already stopping.");
            } else if (instance.status() == InstanceStatus.ONLINE || instance.status() == InstanceStatus.STARTING || instance.status() == InstanceStatus.RESTARTING) {
                this.controller.stopInstance(instance.id());
                player.sendMessage("PvP practice is stopping.");
            } else {
                this.controller.startInstance(instance.id());
                player.sendMessage("PvP practice is starting.");
            }
            menu.render(player);
            return;
        }

        if (instance.status() == InstanceStatus.STOPPED || instance.status() == InstanceStatus.CRASHED) {
            instance = this.controller.startInstance(instance.id());
            player.sendMessage("PvP practice is starting. Connecting soon.");
            InstanceDescriptor started = instance;
            this.plugin.getServer().getScheduler().runTaskLater(this.plugin, () -> scheduleConnectWhenReady(player, started), 40L);
            return;
        }
        if (instance.status() == InstanceStatus.STOPPING) {
            player.sendMessage("PvP practice is stopping.");
            return;
        }
        scheduleConnectWhenReady(player, instance);
    }

    private void handleDeleteConfirmClick(InventoryClickEvent event, DeleteConfirmMenu menu) {
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player)) {
            return;
        }
        HubMenuAction action = menu.action(event.getRawSlot());
        if (action == null) {
            return;
        }
        try {
            switch (action.type()) {
                case CONFIRM_DELETE -> {
                    boolean deleted = this.controller.deleteInstance(action.value());
                    player.sendMessage(deleted ? "Instance deleted: " + action.value() : "Instance not found: " + action.value());
                    player.openInventory(new HubMenu(this.controller, player).inventory());
                }
                case CANCEL_DELETE -> player.openInventory(new HubMenu(this.controller, player).inventory());
                default -> {
                }
            }
        } catch (ControllerException | IOException exception) {
            player.sendMessage("ChallengeHub: " + exception.getMessage());
        }
    }

    private void handleResetConfirmClick(InventoryClickEvent event, ResetConfirmMenu menu) {
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player)) {
            return;
        }
        HubMenuAction action = menu.action(event.getRawSlot());
        if (action == null) {
            return;
        }
        try {
            switch (action.type()) {
                case CONFIRM_RESET -> {
                    if (!menu.unlocked()) {
                        player.sendMessage("Reset unlocks in " + menu.remainingSeconds() + "s.");
                        player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 0.6F, 0.8F);
                        menu.render();
                        return;
                    }
                    this.controller.resetHardcoreInstance();
                    player.playSound(player.getLocation(), Sound.ENTITY_GENERIC_EXPLODE, 0.4F, 1.2F);
                    player.sendMessage("Hardcore server was reset. Start it again for a fresh seed.");
                    player.openInventory(new HubMenu(this.controller, player).inventory());
                }
                case CANCEL_RESET -> {
                    playClick(player);
                    player.openInventory(new HubMenu(this.controller, player).inventory());
                }
                default -> {
                }
            }
        } catch (ControllerException | IOException exception) {
            player.sendMessage("ChallengeHub: " + exception.getMessage());
        }
    }

    private void handleCreateClick(InventoryClickEvent event, CreateMenu menu) {
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player)) {
            return;
        }
        CreateMenuAction action = menu.action(event.getRawSlot());
        if (action == null) {
            return;
        }
        playClick(player);
        CreatorDraft draft = draft(player);
        try {
            switch (action.type()) {
                case SELECT_TEMPLATE -> {
                    draft.templateId(action.value());
                    player.sendMessage("Template: " + action.value());
                    openCreator(player);
                }
                case TOGGLE_PLUGIN -> openCreator(player);
                case TOGGLE_CHALLENGE -> {
                    draft.toggleChallenge(action.value());
                    openCreator(player);
                }
                case OPEN_CHALLENGE_PRESETS -> openPresets(player);
                case CYCLE_DIFFICULTY -> {
                    draft.cycleDifficulty();
                    openCreator(player);
                }
                case TOGGLE_SEEDFINDER -> {
                    if (!this.seedFinderService.isAvailable() && !draft.seedFinderEnabled()) {
                        player.sendMessage("Seedfinder unavailable. Run ./gradlew installLocalNetworkPlugins.");
                    }
                    draft.toggleSeedFinder();
                    openCreator(player);
                }
                case TOGGLE_SEED_VILLAGE -> {
                    draft.toggleSeedVillage();
                    openCreator(player);
                }
                case TOGGLE_SEED_LAVA_POOL -> {
                    draft.toggleSeedLavaPool();
                    openCreator(player);
                }
                case TOGGLE_SEED_RUINED_PORTAL -> {
                    draft.toggleSeedRuinedPortal();
                    openCreator(player);
                }
                case TOGGLE_SEED_OCEAN -> {
                    draft.toggleSeedOcean();
                    openCreator(player);
                }
                case TOGGLE_SEED_GOOD_NETHER -> {
                    draft.toggleSeedGoodNether();
                    openCreator(player);
                }
                case CYCLE_SEED_TIMEOUT -> {
                    draft.cycleSeedTimeout();
                    openCreator(player);
                }
                case SET_NAME -> {
                    this.awaitingName.put(player.getUniqueId(), draft);
                    player.closeInventory();
                    player.sendMessage("Type the server name in chat. The message will not be sent.");
                }
                case CREATE -> create(player, draft, false);
                case CREATE_START_JOIN -> create(player, draft, true);
                case BACK -> player.openInventory(new HubMenu(this.controller, player).inventory());
            }
        } catch (ControllerException | IOException exception) {
            player.sendMessage("ChallengeHub: " + exception.getMessage());
        }
    }

    private void handlePresetClick(InventoryClickEvent event, ChallengePresetMenu menu) {
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player)) {
            return;
        }
        CreateMenuAction action = menu.action(event.getRawSlot());
        if (action == null) {
            return;
        }
        CreatorDraft draft = draft(player);
        switch (action.type()) {
            case TOGGLE_CHALLENGE -> {
                if (event.isRightClick()) {
                    playClick(player);
                    openSettings(player, action.value());
                    return;
                }
                draft.toggleChallenge(action.value());
                boolean enabled = draft.isChallengeEnabled(action.value());
                player.playSound(player.getLocation(), enabled ? Sound.ENTITY_EXPERIENCE_ORB_PICKUP : Sound.BLOCK_LEVER_CLICK, 0.7F, enabled ? 1.4F : 0.8F);
                menu.render();
            }
            case BACK -> {
                playClick(player);
                try {
                    openCreator(player);
                } catch (IOException exception) {
                    player.sendMessage("ChallengeHub: " + exception.getMessage());
                }
            }
            default -> {
            }
        }
    }

    private void handleSettingsClick(InventoryClickEvent event, ChallengeSettingsMenu menu) {
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player)) {
            return;
        }
        CreateMenuAction action = menu.action(event.getRawSlot());
        if (action == null) {
            return;
        }
        CreatorDraft draft = draft(player);
        switch (action.type()) {
            case SET_CHALLENGE_SETTING -> {
                draft.setChallengeSetting(action.settingKey(), action.settingValue());
                player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.7F, 1.5F);
                menu.render();
            }
            case BACK -> {
                playClick(player);
                openPresets(player);
            }
            default -> {
            }
        }
    }

    private void create(Player player, CreatorDraft draft, boolean startAndJoin) throws IOException, ControllerException {
        if (draft.templateId() == null || draft.templateId().isBlank()) {
            throw new ControllerException("Please choose a template first.");
        }
        String displayName = cleanDisplayName(draft.displayName());
        if (displayName.isBlank()) {
            displayName = player.getName() + "-challenge";
        }
        if (draft.seedFinderEnabled()) {
            searchSeedThenCreate(player, draft, displayName, startAndJoin);
            return;
        }

        InstanceCreateOptions options = new InstanceCreateOptions(draft.difficulty(), draft.enabledChallengeIds(), draft.challengeSettings());
        createWithOptions(player, draft, displayName, startAndJoin, options);
    }

    private void searchSeedThenCreate(Player player, CreatorDraft draft, String displayName, boolean startAndJoin) {
        if (!this.seedFinderService.isAvailable()) {
            player.sendMessage("Seedfinder unavailable. Run ./gradlew installLocalNetworkPlugins.");
            return;
        }
        SeedSearchCriteria criteria = draft.seedSearchCriteria();
        player.closeInventory();
        player.sendMessage("Searching seed... Criteria: " + criteria.activeSummary() + ", timeout " + criteria.timeoutSeconds() + "s.");
        this.seedFinderService.findSeed(player.getUniqueId(), criteria).whenComplete((result, throwable) -> this.plugin.getServer().getScheduler().runTask(this.plugin, () -> {
            Player online = this.plugin.getServer().getPlayer(player.getUniqueId());
            if (online == null || !online.isOnline()) {
                this.drafts.put(player.getUniqueId(), draft);
                return;
            }
            if (throwable != null) {
                this.drafts.put(player.getUniqueId(), draft);
                online.sendMessage("Seed search failed: " + rootMessage(throwable));
                return;
            }
            try {
                online.sendMessage("Seed found: " + result.seed() + " | " + seedMatches(result));
                InstanceCreateOptions options = new InstanceCreateOptions(draft.difficulty(), draft.enabledChallengeIds(), draft.challengeSettings())
                    .withSeed(criteria, result);
                createWithOptions(online, draft, displayName, startAndJoin, options);
            } catch (ControllerException | IOException exception) {
                this.drafts.put(player.getUniqueId(), draft);
                online.sendMessage("ChallengeHub: " + exception.getMessage());
            }
        }));
    }

    private void createWithOptions(Player player, CreatorDraft draft, String displayName, boolean startAndJoin, InstanceCreateOptions options) throws IOException, ControllerException {
        InstanceDescriptor instance = this.controller.createInstance(draft.templateId(), draft.pluginIds(), player.getUniqueId(), player.getName(), displayName, options);
        this.drafts.remove(player.getUniqueId());

        if (!startAndJoin) {
            player.sendMessage("Server created: " + instance.id());
            player.openInventory(new HubMenu(this.controller, player).inventory());
            return;
        }

        InstanceDescriptor started = this.controller.startInstance(instance.id());
        player.sendMessage("Server is starting: " + started.id() + ". Connecting soon.");
        player.closeInventory();
        this.plugin.getServer().getScheduler().runTaskLater(this.plugin, () -> scheduleConnectWhenReady(player, started), 40L);
    }

    private void scheduleConnectWhenReady(Player player, InstanceDescriptor instance) {
        player.sendMessage("Waiting for " + instance.id() + "...");
        connectWhenReady(player.getUniqueId(), instance, 30);
    }

    private void connectWhenReady(UUID playerUuid, InstanceDescriptor instance, int attemptsLeft) {
        this.plugin.getServer().getScheduler().runTaskAsynchronously(this.plugin, () -> {
            boolean ready = isReady(instance);
            this.plugin.getServer().getScheduler().runTask(this.plugin, () -> {
                Player player = this.plugin.getServer().getPlayer(playerUuid);
                if (player == null || !player.isOnline()) {
                    return;
                }
                if (ready) {
                    try {
                        this.proxyBridge.registerAndConnect(player, instance);
                        player.sendMessage("Connecting to " + instance.id() + "...");
                    } catch (IOException exception) {
                        player.sendMessage("ChallengeHub: " + exception.getMessage());
                    }
                    return;
                }
                if (attemptsLeft <= 1) {
                    player.sendMessage("Server is not reachable yet: " + instance.id());
                    return;
                }
                this.plugin.getServer().getScheduler().runTaskLater(this.plugin, () -> connectWhenReady(playerUuid, instance, attemptsLeft - 1), 40L);
            });
        });
    }

    private static boolean isReady(InstanceDescriptor instance) {
        return isReachable(instance.host(), instance.port()) && hasDoneMarker(instance.path().resolve("logs/latest.log"));
    }

    private static boolean isReachable(String host, int port) {
        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress(host, port), 1000);
            return true;
        } catch (IOException ignored) {
            return false;
        }
    }

    private static boolean hasDoneMarker(Path logFile) {
        try {
            if (!Files.isRegularFile(logFile)) {
                return false;
            }
            long size = Files.size(logFile);
            int bytesToRead = (int) Math.min(size, 64 * 1024L);
            try (InputStream input = Files.newInputStream(logFile)) {
                long skipped = input.skip(Math.max(0L, size - bytesToRead));
                while (skipped < size - bytesToRead) {
                    long next = input.skip(size - bytesToRead - skipped);
                    if (next <= 0L) {
                        break;
                    }
                    skipped += next;
                }
                return new String(input.readNBytes(bytesToRead), StandardCharsets.UTF_8).contains("Done (");
            }
        } catch (IOException ignored) {
            return false;
        }
    }

    private void openCreator(Player player) throws IOException {
        CreatorDraft draft = draft(player);
        player.openInventory(new CreateMenu(this.controller, draft, player, this.seedFinderService.isAvailable()).inventory());
    }

    private void openPresets(Player player) {
        player.openInventory(new ChallengePresetMenu(draft(player)).inventory());
    }

    private void openSettings(Player player, String challengeId) {
        player.openInventory(new ChallengeSettingsMenu(challengeId, draft(player)).inventory());
    }

    private void openResetConfirm(Player player) {
        ResetConfirmMenu menu = new ResetConfirmMenu(System.currentTimeMillis() + 10_000L);
        player.openInventory(menu.inventory());
        for (int seconds = 1; seconds <= 10; seconds++) {
            this.plugin.getServer().getScheduler().runTaskLater(this.plugin, () -> {
                if (player.getOpenInventory().getTopInventory().getHolder() instanceof ResetConfirmMenu openMenu) {
                    openMenu.render();
                }
            }, seconds * 20L);
        }
    }

    private static void playClick(Player player) {
        player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.6F, 1.2F);
    }

    private CreatorDraft draft(Player player) {
        return this.drafts.computeIfAbsent(player.getUniqueId(), uuid -> new CreatorDraft(player.getName() + "-challenge"));
    }

    private static String cleanDisplayName(String rawName) {
        String trimmed = rawName == null ? "" : rawName.trim();
        String cleaned = trimmed.replaceAll("[^A-Za-z0-9_.-]+", "-").replaceAll("(^-|-$)", "");
        if (cleaned.length() > 32) {
            return cleaned.substring(0, 32);
        }
        return cleaned;
    }

    private static String seedMatches(SeedSearchResult result) {
        if (result.matches().isEmpty()) {
            return "no matches";
        }
        List<String> matches = result.matches().stream()
            .filter(match -> !"spawn".equals(match.feature()))
            .map(match -> match.feature() + " " + match.x() + " " + match.z())
            .toList();
        return matches.isEmpty() ? "spawn only" : String.join(", ", matches);
    }

    private static String rootMessage(Throwable throwable) {
        Throwable current = throwable;
        while (current.getCause() != null) {
            current = current.getCause();
        }
        return current.getMessage() == null ? current.getClass().getSimpleName() : current.getMessage();
    }
}
