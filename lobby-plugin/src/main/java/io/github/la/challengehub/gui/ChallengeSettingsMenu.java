package io.github.la.challengehub.gui;

import java.util.List;
import java.util.Map;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

public final class ChallengeSettingsMenu implements InventoryHolder {
    private static final Map<String, String> TITLES = Map.of(
        "no_jump", "No Jump Settings",
        "random_drops", "Random Drops Settings",
        "same_chunks", "Same Chunks Settings"
    );

    private final String challengeId;
    private final CreatorDraft draft;
    private final Inventory inventory;
    private final Map<Integer, CreateMenuAction> actions = new java.util.HashMap<>();

    public ChallengeSettingsMenu(String challengeId, CreatorDraft draft) {
        this.challengeId = challengeId;
        this.draft = draft;
        this.inventory = Bukkit.createInventory(this, 27, GuiText.title(TITLES.getOrDefault(challengeId, "Challenge Settings"), NamedTextColor.DARK_AQUA));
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

    public String challengeId() {
        return this.challengeId;
    }

    public void render() {
        this.inventory.clear();
        this.actions.clear();
        renderBackground();
        this.inventory.setItem(4, item(Material.REDSTONE_TORCH, TITLES.getOrDefault(this.challengeId, "Challenge Settings"), NamedTextColor.AQUA, List.of(
            "Status: Applied on server creation",
            "Action: Click settings below"
        ), false));

        switch (this.challengeId) {
            case "no_jump" -> renderNoJump();
            case "random_drops" -> renderRandomDrops();
            case "same_chunks" -> renderSameChunks();
            default -> this.inventory.setItem(13, item(Material.BARRIER, "No Settings", NamedTextColor.RED, List.of(
                "Status: No settings available"
            ), false));
        }

        this.inventory.setItem(22, item(Material.ARROW, "Back", NamedTextColor.GRAY, List.of("Action: Return to presets"), false));
        this.actions.put(22, CreateMenuAction.simple(CreateMenuActionType.BACK));
    }

    private void renderNoJump() {
        String mode = this.draft.challengeSetting("no_jump.mode", "block");
        String next = "kill".equals(mode) ? "block" : "kill";
        Material material = "kill".equals(mode) ? Material.TNT : Material.IRON_BOOTS;
        this.inventory.setItem(13, item(material, "Jump Result: " + label(mode), NamedTextColor.YELLOW, List.of(
            "Current: " + label(mode),
            "",
            "Block: Cancel the jump",
            "Kill: Player dies on jump",
            "",
            "Action: Switch to " + label(next)
        ), "kill".equals(mode)));
        this.actions.put(13, CreateMenuAction.setChallengeSetting("no_jump.mode", next));
    }

    private void renderRandomDrops() {
        String blockMode = this.draft.challengeSetting("random_drops.block-mode", "block_type");
        String nextBlockMode = next(blockMode, List.of("block_type", "position", "chaos"));
        this.inventory.setItem(11, item(Material.GRASS_BLOCK, "Block Drops: " + label(blockMode), NamedTextColor.YELLOW, List.of(
            "Current: " + label(blockMode),
            "",
            "Block Type: Same block, same item",
            "Position: Each position has a fixed item",
            "Chaos: New random item every break",
            "",
            "Action: Switch to " + label(nextBlockMode)
        ), !"block_type".equals(blockMode)));
        this.actions.put(11, CreateMenuAction.setChallengeSetting("random_drops.block-mode", nextBlockMode));

        String mobMode = this.draft.challengeSetting("random_drops.mob-drop-mode", "off");
        String nextMobMode = next(mobMode, List.of("off", "mob_type", "mob_instance", "chaos"));
        this.inventory.setItem(15, item(Material.ROTTEN_FLESH, "Mob Drops: " + label(mobMode), NamedTextColor.YELLOW, List.of(
            "Current: " + label(mobMode),
            "",
            "Off: Keep vanilla mob drops",
            "Mob Type: Same mob type, same item",
            "Mob Instance: Each mob has a fixed item",
            "Chaos: New random item every death",
            "",
            "Action: Switch to " + label(nextMobMode)
        ), !"off".equals(mobMode)));
        this.actions.put(15, CreateMenuAction.setChallengeSetting("random_drops.mob-drop-mode", nextMobMode));
    }

    private void renderSameChunks() {
        renderBoolean(10, "same_chunks.include-future-loaded-chunks", true, Material.SPYGLASS, "Future Loaded Chunks");
        renderBoolean(13, "same_chunks.mirror-breaks", true, Material.IRON_PICKAXE, "Mirror Breaks");
        renderBoolean(16, "same_chunks.mirror-container-contents", true, Material.CHEST, "Mirror Containers");
    }

    private void renderBoolean(int slot, String key, boolean defaultValue, Material material, String title) {
        boolean enabled = Boolean.parseBoolean(this.draft.challengeSetting(key, Boolean.toString(defaultValue)));
        this.inventory.setItem(slot, item(material, title + ": " + (enabled ? "On" : "Off"), enabled ? NamedTextColor.GREEN : NamedTextColor.RED, List.of(
            "Current: " + (enabled ? "On" : "Off"),
            "Action: Toggle"
        ), enabled));
        this.actions.put(slot, CreateMenuAction.setChallengeSetting(key, Boolean.toString(!enabled)));
    }

    private void renderBackground() {
        for (int slot = 0; slot < this.inventory.getSize(); slot++) {
            this.inventory.setItem(slot, pane(Material.BLACK_STAINED_GLASS_PANE));
        }
    }

    private static String next(String current, List<String> values) {
        int index = values.indexOf(current);
        if (index < 0 || index + 1 >= values.size()) {
            return values.get(0);
        }
        return values.get(index + 1);
    }

    private static String label(String value) {
        return switch (value) {
            case "block_type" -> "Block Type";
            case "mob_type" -> "Mob Type";
            case "mob_instance" -> "Mob Instance";
            case "position" -> "Position";
            case "chaos" -> "Chaos";
            case "kill" -> "Kill";
            case "block" -> "Block";
            case "off" -> "Off";
            default -> value;
        };
    }

    private static ItemStack item(Material material, String name, NamedTextColor color, List<String> loreLines, boolean glint) {
        ItemStack stack = new ItemStack(material);
        ItemMeta meta = stack.getItemMeta();
        meta.displayName(GuiText.title(name, color));
        meta.lore(GuiText.lore(loreLines));
        if (glint) {
            meta.setEnchantmentGlintOverride(true);
        }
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
