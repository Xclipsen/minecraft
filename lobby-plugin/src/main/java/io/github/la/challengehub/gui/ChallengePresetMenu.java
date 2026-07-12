package io.github.la.challengehub.gui;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

public final class ChallengePresetMenu implements InventoryHolder {
    private static final int[] CHALLENGE_SLOTS = {11, 13, 15};
    private static final List<ChallengeOption> CHALLENGES = List.of(
        new ChallengeOption("no_jump", "No Jump", Material.RABBIT_FOOT, List.of(
            "Info: Jumping is punished.",
            "Settings: Block jump or kill player"
        )),
        new ChallengeOption("random_drops", "Random Drops", Material.CHEST, List.of(
            "Info: Blocks can drop random items.",
            "Settings: Block and mob drop modes"
        )),
        new ChallengeOption("same_chunks", "Same Chunks", Material.GRASS_BLOCK, List.of(
            "Info: Matching chunks mirror changes.",
            "Settings: Breaks, containers, future chunks"
        ))
    );

    private final CreatorDraft draft;
    private final Inventory inventory;
    private final Map<Integer, CreateMenuAction> actions = new HashMap<>();

    public ChallengePresetMenu(CreatorDraft draft) {
        this.draft = draft;
        this.inventory = Bukkit.createInventory(this, 27, GuiText.title("Challenge Presets", NamedTextColor.DARK_AQUA));
        render();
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

    public void render() {
        this.inventory.clear();
        this.actions.clear();
        renderBackground();

        this.inventory.setItem(4, item(Material.COMPARATOR, "Challenge Presets", NamedTextColor.AQUA, List.of(
            "Left-click: Toggle preset",
            "Right-click: Open settings",
            "Visual: Enabled presets glow"
        )));
        for (int index = 0; index < Math.min(CHALLENGES.size(), CHALLENGE_SLOTS.length); index++) {
            ChallengeOption challenge = CHALLENGES.get(index);
            boolean enabled = this.draft.isChallengeEnabled(challenge.id());
            this.inventory.setItem(CHALLENGE_SLOTS[index], challengeItem(challenge, enabled));
            this.actions.put(CHALLENGE_SLOTS[index], CreateMenuAction.toggleChallenge(challenge.id()));
        }

        this.inventory.setItem(22, item(Material.ARROW, "Back", NamedTextColor.GRAY, List.of("Action: Return to server creator")));
        this.actions.put(22, CreateMenuAction.simple(CreateMenuActionType.BACK));
    }

    private void renderBackground() {
        for (int slot = 0; slot < this.inventory.getSize(); slot++) {
            this.inventory.setItem(slot, pane(Material.BLACK_STAINED_GLASS_PANE));
        }
    }

    private static ItemStack challengeItem(ChallengeOption challenge, boolean enabled) {
        List<String> lore = new java.util.ArrayList<>();
        lore.add("Status: " + (enabled ? "Enabled on start" : "Disabled on start"));
        lore.add("");
        lore.addAll(challenge.description());
        lore.add("");
        lore.add("Left-click: Toggle");
        lore.add("Right-click: Settings");

        ItemStack stack = item(challenge.icon(), challenge.displayName(), enabled ? NamedTextColor.GREEN : NamedTextColor.GRAY, lore);
        if (enabled) {
            ItemMeta meta = stack.getItemMeta();
            meta.setEnchantmentGlintOverride(true);
            stack.setItemMeta(meta);
        }
        return stack;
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

    private record ChallengeOption(String id, String displayName, Material icon, List<String> description) {
    }
}
