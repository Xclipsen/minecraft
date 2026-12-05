package io.github.la.challengehub.gui;

import io.github.la.challengehub.controller.ChallengeServerController;
import io.github.la.challengehub.controller.ControllerException;
import io.github.la.challengehub.controller.FileChallengeServerController;
import io.github.la.challengehub.controller.InstanceCreateOptions;
import io.github.la.challengehub.controller.InstanceDescriptor;
import io.github.la.challengehub.controller.InstanceMode;
import io.github.la.challengehub.controller.InstanceStatus;
import io.github.la.challengehub.controller.WhitelistEntry;
import io.github.la.challengehub.proxy.HubProxyBridge;
import io.github.la.challengehub.seed.SeedFinderService;
import io.github.la.challengehub.seed.SeedSearchCriteria;
import io.github.la.challengehub.seed.SeedSearchResult;
import io.github.la.challengehub.testing.HardcoreTestingSessionManager;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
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
    private final HardcoreTestingSessionManager testingSessionManager;
    private final Map<UUID, CreatorDraft> drafts = new ConcurrentHashMap<>();
    private final Map<String, Long> clickDebounce = new ConcurrentHashMap<>();
    private final Set<String> pendingConnections = ConcurrentHashMap.newKeySet();

    public HubMenuListener(
        JavaPlugin plugin,
        ChallengeServerController controller,
        HubProxyBridge proxyBridge,
        SeedFinderService seedFinderService,
        HardcoreTestingSessionManager testingSessionManager
    ) {
        this.plugin = plugin;
        this.controller = controller;
        this.proxyBridge = proxyBridge;
        this.seedFinderService = seedFinderService;
        this.testingSessionManager = testingSessionManager;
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
            return;
        }
        if (event.getInventory().getHolder() instanceof ServerManagementMenu menu) {
            handleManagementClick(event, menu);
            return;
        }
        if (event.getInventory().getHolder() instanceof WhitelistMenu menu) {
            handleWhitelistClick(event, menu);
            return;
        }
        if (event.getInventory().getHolder() instanceof AddWhitelistPlayerMenu menu) {
            handleAddWhitelistClick(event, menu);
            return;
        }
        if (event.getInventory().getHolder() instanceof WhitelistRemoveConfirmMenu menu) {
            handleWhitelistRemoveConfirmClick(event, menu);
            return;
        }
        if (event.getInventory().getHolder() instanceof TextInputMenu menu) {
            handleTextInputClick(event, menu);
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        UUID playerUuid = event.getPlayer().getUniqueId();
        this.seedFinderService.cancel(playerUuid);
        this.drafts.remove(playerUuid);
        String prefix = playerUuid + ":";
        this.clickDebounce.keySet().removeIf(key -> key.startsWith(prefix));
        this.pendingConnections.removeIf(key -> key.startsWith(prefix));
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
            if (!acceptClick(player, "hub:" + action.type() + ":" + action.value())) {
                player.sendMessage("Please wait; your previous click is still being processed.");
                return;
            }
            if (action.type() == HubMenuActionType.OPEN_CREATOR) {
                openCreator(player);
                return;
            }
            InstanceDescriptor instance = switch (action.type()) {
                case NORMAL -> ensureFixedInstance(player, ChallengeServerController.NORMAL_INSTANCE_ID);
                case HARDCORE -> ensureFixedInstance(player, ChallengeServerController.HARDCORE_INSTANCE_ID);
                case PVP -> ensureFixedInstance(player, ChallengeServerController.PVP_INSTANCE_ID);
                case INSTANCE -> this.controller.instance(action.value()).orElse(null);
                default -> null;
            };
            if (instance == null) {
                player.sendMessage("Instance not found.");
                return;
            }
            if (action.type() == HubMenuActionType.HARDCORE) {
                InstanceDescriptor testing = this.controller.instance(ChallengeServerController.HARDCORE_TESTING_INSTANCE_ID).orElse(null);
                if (testing != null) {
                    if (event.isRightClick()) {
                        requireOwner(player, instance);
                        player.closeInventory();
                        this.testingSessionManager.stop(player);
                        player.sendMessage("Stopping testing and restoring Hardcore...");
                    } else {
                        startAndConnect(player, testing);
                    }
                    return;
                }
            }
            if (event.isRightClick()) {
                if (!isOwner(player, instance)) {
                    player.sendMessage("Only the server owner can open management.");
                    return;
                }
                player.openInventory(new ServerManagementMenu(instance).inventory());
                return;
            }
            startAndConnect(player, instance);
        } catch (ControllerException | IOException exception) {
            player.sendMessage("ChallengeHub: " + exception.getMessage());
        }
    }

    private InstanceDescriptor ensureFixedInstance(Player player, String instanceId) throws IOException, ControllerException {
        InstanceDescriptor existing = this.controller.instance(instanceId).orElse(null);
        if (existing != null) {
            return existing;
        }
        if (!canManage(player)) {
            throw new ControllerException("This persistent server has not been initialized yet.");
        }
        return switch (instanceId) {
            case ChallengeServerController.NORMAL_INSTANCE_ID -> this.controller.ensureNormalInstance(player.getUniqueId(), player.getName());
            case ChallengeServerController.HARDCORE_INSTANCE_ID -> this.controller.ensureHardcoreInstance(player.getUniqueId(), player.getName());
            case ChallengeServerController.PVP_INSTANCE_ID -> this.controller.ensurePvpInstance(player.getUniqueId(), player.getName());
            default -> throw new ControllerException("Unknown persistent server: " + instanceId);
        };
    }

    private void handleManagementClick(InventoryClickEvent event, ServerManagementMenu menu) {
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player)) return;
        ServerManagementMenu.Action action = menu.action(event.getRawSlot());
        if (action == null || !acceptClick(player, "manage:" + menu.instance().id() + ":" + action)) return;
        try {
            InstanceDescriptor instance = this.controller.instance(menu.instance().id()).orElseThrow(() -> new ControllerException("Instance not found."));
            requireOwner(player, instance);
            switch (action) {
                case JOIN_OR_START -> startAndConnect(player, instance);
                case STOP -> {
                    InstanceDescriptor updated = this.controller.stopInstance(instance.id());
                    player.sendMessage("Server is " + updated.status().label().toLowerCase() + ": " + updated.id());
                    player.openInventory(new ServerManagementMenu(updated).inventory());
                }
                case RESTART -> {
                    InstanceDescriptor updated = this.controller.restartInstance(instance.id());
                    player.sendMessage("Server is restarting: " + updated.id());
                    player.openInventory(new ServerManagementMenu(updated).inventory());
                }
                case WHITELIST -> openWhitelist(player, instance);
                case START_TESTING -> {
                    if (!ChallengeServerController.HARDCORE_INSTANCE_ID.equalsIgnoreCase(instance.id())) {
                        throw new ControllerException("Testing is available only for Hardcore.");
                    }
                    player.closeInventory();
                    this.testingSessionManager.start(player);
                }
                case RESET -> openResetConfirm(player);
                case DELETE -> player.openInventory(new DeleteConfirmMenu(instance).inventory());
                case BACK -> openHub(player);
            }
        } catch (ControllerException | IOException exception) {
            player.sendMessage("ChallengeHub: " + exception.getMessage());
        }
    }

    private void handleWhitelistClick(InventoryClickEvent event, WhitelistMenu menu) {
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player)) return;
        WhitelistMenu.Action action = menu.action(event.getRawSlot());
        if (action == null || !acceptClick(player, "whitelist:" + menu.instance().id() + ":" + event.getRawSlot())) return;
        try {
            InstanceDescriptor instance = this.controller.instance(menu.instance().id()).orElseThrow(() -> new ControllerException("Instance not found."));
            requireOwner(player, instance);
            switch (action.type()) {
                case BACK -> player.openInventory(new ServerManagementMenu(instance).inventory());
                case ADD -> player.openInventory(new AddWhitelistPlayerMenu(instance, this.controller.listWhitelistEntries(instance.id())).inventory());
                case PREVIOUS -> player.openInventory(new WhitelistMenu(instance, this.controller.listWhitelistEntries(instance.id()), menu.page() - 1).inventory());
                case NEXT -> player.openInventory(new WhitelistMenu(instance, this.controller.listWhitelistEntries(instance.id()), menu.page() + 1).inventory());
                case REMOVE -> {
                    WhitelistEntry entry = this.controller.listWhitelistEntries(instance.id()).stream()
                        .filter(candidate -> candidate.uuid().equals(action.playerUuid()))
                        .findFirst().orElseThrow(() -> new ControllerException("Whitelist entry no longer exists."));
                    player.openInventory(new WhitelistRemoveConfirmMenu(instance, entry).inventory());
                }
            }
        } catch (ControllerException | IOException exception) {
            player.sendMessage("ChallengeHub: " + exception.getMessage());
        }
    }

    private void handleAddWhitelistClick(InventoryClickEvent event, AddWhitelistPlayerMenu menu) {
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player)) return;
        if (!acceptClick(player, "whitelist-add:" + menu.instance().id() + ":" + event.getRawSlot())) return;
        try {
            InstanceDescriptor instance = this.controller.instance(menu.instance().id()).orElseThrow(() -> new ControllerException("Instance not found."));
            requireOwner(player, instance);
            AddWhitelistPlayerMenu.SpecialAction action = menu.action(event.getRawSlot());
            if (action == AddWhitelistPlayerMenu.SpecialAction.BACK) {
                openWhitelist(player, instance);
                return;
            }
            if (action == AddWhitelistPlayerMenu.SpecialAction.SEARCH) {
                player.openInventory(new TextInputMenu(TextInputMenu.Purpose.WHITELIST_NAME, instance, "Player name").inventory());
                return;
            }
            if (action == AddWhitelistPlayerMenu.SpecialAction.PREVIOUS) {
                player.openInventory(new AddWhitelistPlayerMenu(instance, this.controller.listWhitelistEntries(instance.id()), menu.page() - 1).inventory());
                return;
            }
            if (action == AddWhitelistPlayerMenu.SpecialAction.NEXT) {
                player.openInventory(new AddWhitelistPlayerMenu(instance, this.controller.listWhitelistEntries(instance.id()), menu.page() + 1).inventory());
                return;
            }
            UUID targetUuid = menu.playerUuid(event.getRawSlot());
            if (targetUuid == null) return;
            OfflinePlayer target = Bukkit.getOfflinePlayer(targetUuid);
            String targetName = target.getName();
            if (targetName == null) throw new ControllerException("The selected player profile has no name.");
            addWhitelistPlayer(player, instance, targetUuid, targetName);
        } catch (ControllerException | IOException exception) {
            player.sendMessage("ChallengeHub: " + exception.getMessage());
        }
    }

    private void handleWhitelistRemoveConfirmClick(InventoryClickEvent event, WhitelistRemoveConfirmMenu menu) {
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player)) return;
        if (!acceptClick(player, "whitelist-remove:" + menu.instance().id())) return;
        try {
            InstanceDescriptor instance = this.controller.instance(menu.instance().id()).orElseThrow(() -> new ControllerException("Instance not found."));
            requireOwner(player, instance);
            if (event.getRawSlot() == 11) {
                openWhitelist(player, instance);
                return;
            }
            if (event.getRawSlot() != 15) return;
            InstanceDescriptor updated = this.controller.removeWhitelistEntry(instance.id(), menu.entry().uuid());
            this.proxyBridge.syncAccess(player, updated, this.controller.listWhitelistEntries(updated.id()), true);
            player.sendMessage(menu.entry().name() + " was removed and returned to the lobby if online.");
            openWhitelist(player, updated);
        } catch (ControllerException | IOException exception) {
            player.sendMessage("ChallengeHub: " + exception.getMessage());
        }
    }

    private void handleTextInputClick(InventoryClickEvent event, TextInputMenu menu) {
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player) || event.getRawSlot() != 2 || event.getCurrentItem() == null) return;
        if (!acceptClick(player, "text-input:" + menu.purpose())) return;
        String rawText = event.getCurrentItem().getItemMeta().displayName() == null ? ""
            : PlainTextComponentSerializer.plainText().serialize(event.getCurrentItem().getItemMeta().displayName()).trim();
        if (menu.purpose() == TextInputMenu.Purpose.SERVER_NAME) {
            String displayName = cleanDisplayName(rawText);
            CreatorDraft draft = draft(player);
            draft.displayName(displayName.isBlank() ? defaultDisplayName(player, draft.mode()) : displayName);
            try {
                openCreator(player);
            } catch (IOException exception) {
                player.sendMessage("ChallengeHub: " + exception.getMessage());
            }
            return;
        }
        InstanceDescriptor instance = menu.instance();
        if (instance == null) return;
        resolveAndAddWhitelistPlayer(player, instance, rawText);
    }

    private void openWhitelist(Player player, InstanceDescriptor instance) throws IOException, ControllerException {
        requireOwner(player, instance);
        player.openInventory(new WhitelistMenu(instance, this.controller.listWhitelistEntries(instance.id())).inventory());
    }

    private void addWhitelistPlayer(Player owner, InstanceDescriptor instance, UUID targetUuid, String targetName) throws IOException, ControllerException {
        InstanceDescriptor updated = this.controller.addWhitelistEntry(instance.id(), targetUuid, targetName);
        this.proxyBridge.syncAccess(owner, updated, this.controller.listWhitelistEntries(updated.id()), false);
        owner.sendMessage(targetName + " was added to " + updated.displayName() + ".");
        openWhitelist(owner, updated);
    }

    private void resolveAndAddWhitelistPlayer(Player owner, InstanceDescriptor instance, String playerName) {
        if (!playerName.matches("[A-Za-z0-9_]{3,16}")) {
            owner.sendMessage("Invalid Minecraft player name: " + playerName);
            return;
        }
        owner.closeInventory();
        owner.sendMessage("Resolving Minecraft account: " + playerName + "...");
        Bukkit.createPlayerProfile(null, playerName).update().whenComplete((profile, failure) -> this.plugin.getServer().getScheduler().runTask(this.plugin, () -> {
            if (failure != null || profile == null || profile.getUniqueId() == null) {
                owner.sendMessage("Could not resolve Minecraft account: " + playerName);
                return;
            }
            try {
                InstanceDescriptor current = this.controller.instance(instance.id()).orElseThrow(() -> new ControllerException("Instance not found."));
                requireOwner(owner, current);
                addWhitelistPlayer(owner, current, profile.getUniqueId(), profile.getName() == null ? playerName : profile.getName());
            } catch (ControllerException | IOException exception) {
                owner.sendMessage("ChallengeHub: " + exception.getMessage());
            }
        }));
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
                    InstanceDescriptor instance = this.controller.instance(action.value()).orElse(null);
                    if (instance == null) {
                        player.sendMessage("Instance not found: " + action.value());
                        player.openInventory(new HubMenu(this.controller, player).inventory());
                        return;
                    }
                    if (!isOwner(player, instance)) {
                        player.sendMessage("Only the server owner can manage this instance.");
                        player.openInventory(new HubMenu(this.controller, player).inventory());
                        return;
                    }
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
                    InstanceDescriptor hardcore = this.controller.instance(ChallengeServerController.HARDCORE_INSTANCE_ID).orElse(null);
                    if (hardcore == null || !isOwner(player, hardcore)) {
                        player.sendMessage("Only the Hardcore owner can reset this server.");
                        player.openInventory(new HubMenu(this.controller, player).inventory());
                        return;
                    }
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
        if (!canManage(player)) {
            player.sendMessage("Only Challenge Hub admins can create servers.");
            player.closeInventory();
            return;
        }
        CreateMenuAction action = menu.action(event.getRawSlot());
        if (action == null) {
            return;
        }
        if (!acceptClick(player, "creator:" + action.type() + ":" + action.value())) {
            player.sendMessage("Please wait; your previous click is still being processed.");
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
                case TOGGLE_PLUGIN -> {
                    draft.togglePlugin(action.value());
                    openCreator(player);
                }
                case TOGGLE_CHALLENGE -> {
                    draft.toggleChallenge(action.value());
                    openCreator(player);
                }
                case OPEN_CHALLENGE_PRESETS -> openPresets(player);
                case CYCLE_MODE -> {
                    draft.cycleMode();
                    player.sendMessage("Mode: " + draft.mode().label());
                    openCreator(player);
                }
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
                    player.openInventory(new TextInputMenu(TextInputMenu.Purpose.SERVER_NAME, null, draft.displayName()).inventory());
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
        if (!canManage(player)) {
            player.sendMessage("Only Challenge Hub admins can create servers.");
            return;
        }
        if (draft.templateId() == null || draft.templateId().isBlank()) {
            throw new ControllerException("Please choose a template first.");
        }
        String displayName = cleanDisplayName(draft.displayName());
        if (displayName.isBlank()) {
            displayName = defaultDisplayName(player, draft.mode());
        }
        InstanceCreateOptions options = new InstanceCreateOptions(draft.mode(), draft.difficulty(), draft.enabledChallengeIds(), draft.challengeSettings());
        CreationRequest request = new CreationRequest(
            draft.templateId(), List.copyOf(draft.pluginIds()), displayName, startAndJoin, options
        );
        if (draft.seedFinderEnabled()) {
            searchSeedThenCreate(player, draft, request, draft.seedSearchCriteria());
            return;
        }
        createWithOptions(player, request, options);
    }

    private void searchSeedThenCreate(Player player, CreatorDraft draft, CreationRequest request, SeedSearchCriteria criteria) {
        if (!this.seedFinderService.isAvailable()) {
            player.sendMessage("Seedfinder unavailable. Run ./gradlew installLocalNetworkPlugins.");
            return;
        }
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
                online.sendMessage("Seed found: " + seedIds(result) + " | " + seedMatches(result));
                InstanceCreateOptions options = request.options().withSeed(criteria, result);
                createWithOptions(online, request, options);
            } catch (ControllerException | IOException exception) {
                this.drafts.put(player.getUniqueId(), draft);
                online.sendMessage("ChallengeHub: " + exception.getMessage());
            }
        }));
    }

    private void createWithOptions(Player player, CreationRequest request, InstanceCreateOptions options) throws IOException, ControllerException {
        InstanceDescriptor instance = this.controller.createInstance(
            request.templateId(), request.pluginIds(), player.getUniqueId(), player.getName(), request.displayName(), options
        );
        this.drafts.remove(player.getUniqueId());

        if (!request.startAndJoin()) {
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
        String connectionKey = player.getUniqueId() + ":" + instance.id();
        if (!this.pendingConnections.add(connectionKey)) {
            player.sendMessage("Already waiting for " + instance.displayName() + ".");
            return;
        }
        player.sendMessage("Waiting for " + instance.id() + "...");
        connectWhenReady(player.getUniqueId(), instance.id(), 30);
    }

    private void connectWhenReady(UUID playerUuid, String instanceId, int attemptsLeft) {
        this.plugin.getServer().getScheduler().runTaskAsynchronously(this.plugin, () -> {
            InstanceDescriptor instance;
            boolean ready;
            try {
                instance = this.controller.instance(instanceId).orElse(null);
                ready = instance != null && isReady(instance);
            } catch (IOException exception) {
                instance = null;
                ready = false;
            }
            InstanceDescriptor current = instance;
            boolean currentReady = ready;
            this.plugin.getServer().getScheduler().runTask(this.plugin, () -> {
                Player player = this.plugin.getServer().getPlayer(playerUuid);
                if (player == null || !player.isOnline()) {
                    this.pendingConnections.remove(playerUuid + ":" + instanceId);
                    return;
                }
                if (currentReady) {
                    try {
                        if (!this.controller.canAccess(instanceId, playerUuid)) {
                            player.sendMessage("You are no longer whitelisted on this server.");
                            this.pendingConnections.remove(playerUuid + ":" + instanceId);
                            return;
                        }
                        this.proxyBridge.registerAndConnect(player, current, this.controller.listWhitelistEntries(instanceId));
                        player.sendMessage("Connecting to " + instanceId + "...");
                    } catch (ControllerException | IOException exception) {
                        player.sendMessage("ChallengeHub: " + exception.getMessage());
                    } finally {
                        this.pendingConnections.remove(playerUuid + ":" + instanceId);
                    }
                    return;
                }
                if (attemptsLeft <= 1) {
                    player.sendMessage("Server is not reachable yet: " + instanceId);
                    this.pendingConnections.remove(playerUuid + ":" + instanceId);
                    return;
                }
                this.plugin.getServer().getScheduler().runTaskLater(this.plugin, () -> connectWhenReady(playerUuid, instanceId, attemptsLeft - 1), 40L);
            });
        });
    }

    private static boolean isReady(InstanceDescriptor instance) {
        long startedAt = ProcessHandle.of(instance.pid())
            .flatMap(handle -> handle.info().startInstant())
            .map(started -> started.toEpochMilli())
            .orElse(0L);
        return isReachable(instance.host(), instance.port())
            && FileChallengeServerController.hasDoneMarker(instance.path().resolve("logs/latest.log"), startedAt);
    }

    private static boolean isReachable(String host, int port) {
        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress(host, port), 1000);
            return true;
        } catch (IOException ignored) {
            return false;
        }
    }

    public void openHub(Player player) throws IOException {
        if (!hasHubPermission(player)) {
            return;
        }
        player.openInventory(new HubMenu(this.controller, player).inventory());
    }

    public void openCreator(Player player) throws IOException {
        if (!hasHubPermission(player)) {
            return;
        }
        if (!canManage(player)) {
            player.sendMessage("Only Challenge Hub admins can create servers.");
            return;
        }
        CreatorDraft draft = draft(player);
        player.openInventory(new CreateMenu(this.controller, draft, player, this.seedFinderService.isAvailable()).inventory());
    }

    public void createStartConnectPvp(Player player) throws IOException, ControllerException {
        if (!hasHubPermission(player)) {
            return;
        }
        InstanceDescriptor instance = this.controller.instance(ChallengeServerController.PVP_INSTANCE_ID).orElse(null);
        if (instance == null) {
            if (!canManage(player)) {
                player.sendMessage("PvP practice has not been started yet.");
                return;
            }
            instance = this.controller.ensurePvpInstance(player.getUniqueId(), player.getName());
        }
        startAndConnect(player, instance);
    }

    private void startAndConnect(Player player, InstanceDescriptor instance) throws IOException, ControllerException {
        if (!this.controller.canAccess(instance.id(), player.getUniqueId())) {
            throw new ControllerException("You are not whitelisted on this server.");
        }
        InstanceDescriptor target = instance;
        if (instance.status() == InstanceStatus.STOPPED || instance.status() == InstanceStatus.CRASHED) {
            target = this.controller.startInstance(instance.id());
            player.sendMessage(instance.displayName() + " is starting. You will connect automatically.");
        } else if (instance.status() == InstanceStatus.STOPPING) {
            player.sendMessage(instance.displayName() + " is currently stopping. Please wait.");
            return;
        } else if (instance.status() == InstanceStatus.STARTING || instance.status() == InstanceStatus.RESTARTING) {
            player.sendMessage(instance.displayName() + " is already starting. You will connect automatically.");
        }
        scheduleConnectWhenReady(player, target);
    }

    private static boolean hasHubPermission(Player player) {
        if (player.hasPermission("challengehub.user")) {
            return true;
        }
        player.sendMessage("No permission for the Challenge Hub.");
        return false;
    }

    private void requireOwner(Player player, InstanceDescriptor instance) throws ControllerException {
        if (!isOwner(player, instance)) {
            throw new ControllerException("Only the server owner can manage this instance.");
        }
    }

    private boolean isOwner(Player player, InstanceDescriptor instance) {
        return this.controller.isOwner(instance, player.getUniqueId());
    }

    private boolean acceptClick(Player player, String action) {
        long now = System.currentTimeMillis();
        String key = player.getUniqueId() + ":" + action;
        Long previous = this.clickDebounce.put(key, now);
        return previous == null || now - previous >= 750L;
    }

    private void openPresets(Player player) {
        CreatorDraft draft = draft(player);
        player.openInventory(new ChallengePresetMenu(draft).inventory());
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

    private static boolean canManage(Player player) {
        return player.hasPermission("challengehub.admin");
    }

    private static String defaultDisplayName(Player player, InstanceMode mode) {
        return player.getName() + "-challenge";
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

    private record CreationRequest(
        String templateId,
        List<String> pluginIds,
        String displayName,
        boolean startAndJoin,
        InstanceCreateOptions options
    ) {
    }
}
