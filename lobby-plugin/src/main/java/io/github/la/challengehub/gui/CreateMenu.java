package io.github.la.challengehub.gui;

import io.github.la.challengehub.controller.ChallengeServerController;
import io.github.la.challengehub.controller.PluginDescriptor;
import io.github.la.challengehub.controller.TemplateDescriptor;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

public final class CreateMenu implements InventoryHolder {
    private final ChallengeServerController controller;
    private final CreatorDraft draft;
    private final boolean seedFinderAvailable;
    private final Inventory inventory;
    private final Map<Integer, CreateMenuAction> actions = new HashMap<>();

    public CreateMenu(ChallengeServerController controller, CreatorDraft draft, Player viewer) throws IOException {
        this(controller, draft, viewer, true);
    }

    public CreateMenu(ChallengeServerController controller, CreatorDraft draft, Player viewer, boolean seedFinderAvailable) throws IOException {
        this.controller = controller;
        this.draft = draft;
        this.seedFinderAvailable = seedFinderAvailable;
        this.inventory = Bukkit.createInventory(this, 54, GuiText.title("Server Creator", NamedTextColor.DARK_AQUA));
        render(viewer);
    }

    @Override
    public Inventory getInventory() {
        return this.inventory;
    }

    public Inventory inventory() {
        return this.inventory;
    }

    public CreateMenuAction action(int slot) {
        return this.actions.get(slot);
    }

    public void render(Player viewer) throws IOException {
        this.inventory.clear();
        this.actions.clear();
        ensureDefaultTemplate();

        renderBackground();
        this.inventory.setItem(4, item(Material.NETHER_STAR, "Challenge Server Creator", NamedTextColor.AQUA, summaryLore()));
        renderTemplates();
        renderSettings();
        renderSeedfinder();
        renderPlugins();
        renderActions();
    }

    private void renderTemplates() throws IOException {
        int[] slots = {10, 11, 12, 13, 14, 15, 16};
        List<TemplateDescriptor> templates = this.controller.listTemplates();
        for (int index = 0; index < Math.min(slots.length, templates.size()); index++) {
            TemplateDescriptor template = templates.get(index);
            boolean selected = template.id().equals(this.draft.templateId());
            this.inventory.setItem(slots[index], item(
                selected ? Material.LIME_CONCRETE : Material.GRAY_CONCRETE,
                template.id(),
                selected ? NamedTextColor.GREEN : NamedTextColor.GRAY,
                List.of(selected ? "Selected template" : "Click to select template")
            ));
            this.actions.put(slots[index], CreateMenuAction.selectTemplate(template.id()));
        }
    }

    private void renderPlugins() throws IOException {
        int[] slots = {37, 38, 39, 40, 41, 42, 43};
        List<PluginDescriptor> plugins = this.controller.listPlugins().stream()
            .filter(plugin -> !ChallengeServerController.CORE_CHALLENGE_PLUGIN_ID.equalsIgnoreCase(plugin.id()))
            .filter(plugin -> !ChallengeServerController.PVP_PLUGIN_ID.equalsIgnoreCase(plugin.id()))
            .limit(slots.length)
            .toList();
        for (int index = 0; index < plugins.size(); index++) {
            PluginDescriptor plugin = plugins.get(index);
            boolean selected = this.draft.hasPlugin(plugin.id());
            this.inventory.setItem(slots[index], item(
                selected ? Material.ENCHANTED_BOOK : Material.BOOK,
                plugin.id(),
                selected ? NamedTextColor.GREEN : NamedTextColor.GRAY,
                List.of(selected ? "Selected modifier" : "Click to add modifier")
            ));
            this.actions.put(slots[index], CreateMenuAction.togglePlugin(plugin.id()));
        }
    }

    private void renderBackground() {
        for (int slot = 0; slot < this.inventory.getSize(); slot++) {
            this.inventory.setItem(slot, pane(Material.BLACK_STAINED_GLASS_PANE));
        }
        for (int slot : new int[] {18, 26, 36, 44}) {
            this.inventory.setItem(slot, pane(Material.GRAY_STAINED_GLASS_PANE));
        }
    }

    private void renderSettings() {
        this.inventory.setItem(19, item(Material.NETHER_STAR, "Mode: Challenge", NamedTextColor.AQUA, List.of(
            "Current: " + this.draft.mode().label(),
            "Challenge presets and seedfinder"
        )));

        this.inventory.setItem(20, item(Material.NAME_TAG, "Server Name", NamedTextColor.YELLOW, List.of(
            "Current: " + valueOrDash(this.draft.displayName()),
            "Action: Click to open text input"
        )));
        this.actions.put(20, CreateMenuAction.simple(CreateMenuActionType.SET_NAME));

        this.inventory.setItem(22, item(difficultyMaterial(), "Difficulty: " + difficultyLabel(), difficultyColor(), List.of(
            "Current: " + difficultyLabel(),
            "Action: Click to cycle"
        )));
        this.actions.put(22, CreateMenuAction.simple(CreateMenuActionType.CYCLE_DIFFICULTY));

        this.inventory.setItem(24, item(Material.COMPARATOR, "Challenge Presets", NamedTextColor.AQUA, List.of(
            "Selected: " + enabledChallengeSummary(),
            "Action: Open preset menu",
            "Visual: Active presets glow"
        )));
        this.actions.put(24, CreateMenuAction.simple(CreateMenuActionType.OPEN_CHALLENGE_PRESETS));
    }

    private void renderSeedfinder() {
        boolean enabled = this.draft.seedFinderEnabled();
        this.inventory.setItem(28, item(Material.ENDER_EYE, enabled ? "Seedfinder: On" : "Seedfinder: Off", enabled ? NamedTextColor.GREEN : NamedTextColor.GRAY, List.of(
            "Status: " + (this.seedFinderAvailable ? (enabled ? "Enabled" : "Disabled") : "Seedfinder unavailable"),
            "Action: Toggle seed search",
            "Create: " + (enabled ? "Search first" : "Use random seed")
        )));
        this.actions.put(28, CreateMenuAction.simple(CreateMenuActionType.TOGGLE_SEEDFINDER));

        this.inventory.setItem(29, seedCriterionItem(Material.BELL, "Village", this.draft.seedSearchCriteria().village()));
        this.actions.put(29, CreateMenuAction.simple(CreateMenuActionType.TOGGLE_SEED_VILLAGE));

        this.inventory.setItem(30, seedCriterionItem(Material.LAVA_BUCKET, "Lava Pool", this.draft.seedSearchCriteria().lavaPool()));
        this.actions.put(30, CreateMenuAction.simple(CreateMenuActionType.TOGGLE_SEED_LAVA_POOL));

        this.inventory.setItem(31, seedCriterionItem(Material.CRYING_OBSIDIAN, "Ruined Portal", this.draft.seedSearchCriteria().ruinedPortal()));
        this.actions.put(31, CreateMenuAction.simple(CreateMenuActionType.TOGGLE_SEED_RUINED_PORTAL));

        this.inventory.setItem(32, seedCriterionItem(Material.KELP, "Ocean", this.draft.seedSearchCriteria().ocean()));
        this.actions.put(32, CreateMenuAction.simple(CreateMenuActionType.TOGGLE_SEED_OCEAN));

        this.inventory.setItem(33, seedCriterionItem(Material.NETHER_BRICKS, "Good Nether", this.draft.seedSearchCriteria().goodNether()));
        this.actions.put(33, CreateMenuAction.simple(CreateMenuActionType.TOGGLE_SEED_GOOD_NETHER));

        this.inventory.setItem(34, item(Material.CLOCK, "Timeout: " + this.draft.seedSearchCriteria().timeoutSeconds() + "s", NamedTextColor.YELLOW, List.of(
            "Current: " + this.draft.seedSearchCriteria().timeoutSeconds() + "s",
            "Action: Cycle 60s / 120s / 300s"
        )));
        this.actions.put(34, CreateMenuAction.simple(CreateMenuActionType.CYCLE_SEED_TIMEOUT));
    }

    private void renderActions() {
        String mode = this.draft.mode().label();
        this.inventory.setItem(45, item(Material.ARROW, "Back", NamedTextColor.GRAY, List.of("Action: Return to the hub")));
        this.actions.put(45, CreateMenuAction.simple(CreateMenuActionType.BACK));

        this.inventory.setItem(50, item(Material.EMERALD, "Create", NamedTextColor.GREEN, List.of(
            "Action: Prepare private " + mode + " server",
            "Start: Later from the hub"
        )));
        this.actions.put(50, CreateMenuAction.simple(CreateMenuActionType.CREATE));

        this.inventory.setItem(53, item(Material.LIME_CONCRETE, "Create & Start", NamedTextColor.GREEN, List.of(
            "Action: Create and launch " + mode,
            "Connect: Automatically when ready"
        )));
        this.actions.put(53, CreateMenuAction.simple(CreateMenuActionType.CREATE_START_JOIN));
    }

    private void ensureDefaultTemplate() throws IOException {
        if (this.draft.templateId() != null) {
            return;
        }
        List<TemplateDescriptor> templates = this.controller.listTemplates();
        if (!templates.isEmpty()) {
            this.draft.templateId(templates.get(0).id());
        }
    }

    private List<String> summaryLore() {
        List<String> lore = new ArrayList<>();
        lore.add("Mode: " + this.draft.mode().label());
        lore.add("Name: " + valueOrDash(this.draft.displayName()));
        lore.add("Difficulty: " + difficultyLabel());
        lore.add("Challenges: " + enabledChallengeSummary());
        lore.add("Seed: " + seedSummary());
        if (this.draft.seedFinderEnabled()) {
            lore.add("Criteria: " + this.draft.seedSearchCriteria().activeSummary());
            lore.add("Timeout: " + this.draft.seedSearchCriteria().timeoutSeconds() + "s");
        }
        lore.add("Settings: Locked after creation");
        return lore;
    }

    private String seedSummary() {
        if (!this.draft.seedFinderEnabled()) {
            return "Random";
        }
        return this.seedFinderAvailable ? "MCSR-style seedfinder" : "Seedfinder unavailable";
    }

    private String enabledChallengeSummary() {
        List<String> enabled = this.draft.enabledChallengeIds();
        return enabled.isEmpty() ? "-" : String.join(", ", enabled);
    }

    private String difficultyLabel() {
        return switch (this.draft.difficulty()) {
            case PEACEFUL -> "Peaceful";
            case EASY -> "Easy";
            case NORMAL -> "Normal";
            case HARD -> "Hard";
        };
    }

    private Material difficultyMaterial() {
        return switch (this.draft.difficulty()) {
            case PEACEFUL -> Material.WHITE_WOOL;
            case EASY -> Material.LIME_WOOL;
            case NORMAL -> Material.YELLOW_WOOL;
            case HARD -> Material.RED_WOOL;
        };
    }

    private NamedTextColor difficultyColor() {
        return switch (this.draft.difficulty()) {
            case PEACEFUL -> NamedTextColor.WHITE;
            case EASY -> NamedTextColor.GREEN;
            case NORMAL -> NamedTextColor.YELLOW;
            case HARD -> NamedTextColor.RED;
        };
    }

    private static String valueOrDash(String value) {
        return value == null || value.isBlank() ? "-" : value;
    }

    private static ItemStack item(Material material, String name, NamedTextColor color, List<String> loreLines) {
        ItemStack stack = new ItemStack(material);
        ItemMeta meta = stack.getItemMeta();
        meta.displayName(GuiText.title(name, color));
        meta.lore(GuiText.lore(loreLines));
        stack.setItemMeta(meta);
        return stack;
    }

    private static ItemStack seedCriterionItem(Material material, String name, boolean enabled) {
        return item(material, name + ": " + (enabled ? "On" : "Off"), enabled ? NamedTextColor.GREEN : NamedTextColor.GRAY, List.of(
            "Status: " + (enabled ? "Required" : "Ignored"),
            "Action: Toggle"
        ));
    }

    private static ItemStack pane(Material material) {
        ItemStack stack = new ItemStack(material);
        ItemMeta meta = stack.getItemMeta();
        meta.displayName(GuiText.blank());
        stack.setItemMeta(meta);
        return stack;
    }
}
