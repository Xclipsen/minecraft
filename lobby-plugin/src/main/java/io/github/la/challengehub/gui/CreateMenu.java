package io.github.la.challengehub.gui;

import io.github.la.challengehub.controller.ChallengeServerController;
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
    private final Inventory inventory;
    private final Map<Integer, CreateMenuAction> actions = new HashMap<>();

    public CreateMenu(ChallengeServerController controller, CreatorDraft draft, Player viewer) throws IOException {
        this.controller = controller;
        this.draft = draft;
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
        this.inventory.setItem(4, item(Material.NETHER_STAR, "Server Creator", NamedTextColor.AQUA, summaryLore()));
        renderSettings();
        renderActions();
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
        this.inventory.setItem(20, item(Material.NAME_TAG, "Server Name", NamedTextColor.YELLOW, List.of(
            "Current: " + valueOrDash(this.draft.displayName()),
            "Action: Click, then type in chat"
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

    private void renderActions() {
        this.inventory.setItem(45, item(Material.ARROW, "Back", NamedTextColor.GRAY, List.of("Action: Return to the hub")));
        this.actions.put(45, CreateMenuAction.simple(CreateMenuActionType.BACK));

        this.inventory.setItem(50, item(Material.EMERALD, "Create", NamedTextColor.GREEN, List.of(
            "Action: Prepare the server",
            "Start: Later from the hub"
        )));
        this.actions.put(50, CreateMenuAction.simple(CreateMenuActionType.CREATE));

        this.inventory.setItem(53, item(Material.LIME_CONCRETE, "Create & Start", NamedTextColor.GREEN, List.of(
            "Action: Create and launch",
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
        lore.add("Name: " + valueOrDash(this.draft.displayName()));
        lore.add("Difficulty: " + difficultyLabel());
        lore.add("Challenges: " + enabledChallengeSummary());
        lore.add("Settings: Locked after creation");
        return lore;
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

    private static ItemStack pane(Material material) {
        ItemStack stack = new ItemStack(material);
        ItemMeta meta = stack.getItemMeta();
        meta.displayName(GuiText.blank());
        stack.setItemMeta(meta);
        return stack;
    }
}
