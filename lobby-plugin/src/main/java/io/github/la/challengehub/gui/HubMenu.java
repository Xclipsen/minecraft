package io.github.la.challengehub.gui;

import io.github.la.challengehub.controller.ChallengeServerController;
import io.github.la.challengehub.controller.InstanceDescriptor;
import io.github.la.challengehub.controller.InstanceStatus;
import java.io.IOException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

public final class HubMenu implements InventoryHolder {
    private final ChallengeServerController controller;
    private final Inventory inventory;
    private final Map<Integer, HubMenuAction> actions = new HashMap<>();

    public HubMenu(ChallengeServerController controller, Player viewer) throws IOException {
        this.controller = controller;
        this.inventory = Bukkit.createInventory(this, 54, GuiText.title("Challenge Hub", NamedTextColor.DARK_GREEN));
        render(viewer);
    }

    @Override
    public Inventory getInventory() {
        return this.inventory;
    }

    public Inventory inventory() {
        return this.inventory;
    }

    public HubMenuAction action(int slot) {
        return this.actions.get(slot);
    }

    public void render(Player viewer) throws IOException {
        this.inventory.clear();
        this.actions.clear();

        renderBackground();
        List<InstanceDescriptor> instances = this.controller.listInstances();
        renderOverview(instances);
        renderHardcoreServer(instances);
        renderPvpServer(instances);
        renderChallengeServers(instances);

        this.inventory.setItem(49, item(Material.EMERALD, "Create Challenge Server", NamedTextColor.GREEN, List.of(
            "Action: Open creator",
            "Setup: Name, difficulty, presets"
        )));
        this.actions.put(49, HubMenuAction.openCreator());
    }

    private void renderBackground() {
        for (int slot = 0; slot < this.inventory.getSize(); slot++) {
            this.inventory.setItem(slot, pane(Material.BLACK_STAINED_GLASS_PANE));
        }
        for (int slot : new int[] {10, 11, 12, 13, 14, 15, 16, 28, 29, 30, 31, 32, 33, 34}) {
            this.inventory.setItem(slot, pane(Material.GRAY_STAINED_GLASS_PANE));
        }
    }

    private void renderOverview(List<InstanceDescriptor> instances) {
        this.inventory.setItem(4, item(Material.NETHER_STAR, "Server Overview", NamedTextColor.AQUA, List.of(
            "Total: " + instances.size(),
            "Online: " + count(instances, InstanceStatus.ONLINE),
            "Starting: " + count(instances, InstanceStatus.STARTING),
            "Restarting: " + count(instances, InstanceStatus.RESTARTING),
            "Stopping: " + count(instances, InstanceStatus.STOPPING),
            "Stopped: " + count(instances, InstanceStatus.STOPPED),
            "Crashed: " + count(instances, InstanceStatus.CRASHED)
        )));
    }

    private void renderHardcoreServer(List<InstanceDescriptor> instances) {
        Optional<InstanceDescriptor> hardcore = instances.stream()
            .filter(instance -> ChallengeServerController.HARDCORE_INSTANCE_ID.equalsIgnoreCase(instance.id()))
            .findFirst();
        this.inventory.setItem(11, hardcore.map(this::hardcoreItem).orElseGet(this::emptyHardcoreItem));
        this.actions.put(11, HubMenuAction.hardcore());
    }

    private void renderPvpServer(List<InstanceDescriptor> instances) {
        Optional<InstanceDescriptor> pvp = instances.stream()
            .filter(instance -> ChallengeServerController.PVP_INSTANCE_ID.equalsIgnoreCase(instance.id()))
            .findFirst();
        this.inventory.setItem(15, pvp.map(this::pvpItem).orElseGet(this::emptyPvpItem));
        this.actions.put(15, HubMenuAction.pvp());
    }

    private void renderChallengeServers(List<InstanceDescriptor> allInstances) {
        int[] slots = {28, 29, 30, 31, 32, 33, 34, 37, 38, 39, 40, 41, 42, 43};
        List<InstanceDescriptor> instances = allInstances.stream()
            .filter(instance -> !ChallengeServerController.HARDCORE_INSTANCE_ID.equalsIgnoreCase(instance.id()))
            .filter(instance -> !ChallengeServerController.PVP_INSTANCE_ID.equalsIgnoreCase(instance.id()))
            .toList();
        for (int index = 0; index < Math.min(instances.size(), slots.length); index++) {
            InstanceDescriptor instance = instances.get(index);
            this.inventory.setItem(slots[index], instanceItem(instance));
            this.actions.put(slots[index], HubMenuAction.instance(instance.id()));
        }
        if (instances.isEmpty()) {
            this.inventory.setItem(31, item(Material.GRAY_DYE, "No Challenge Servers", NamedTextColor.GRAY, List.of(
                "Status: Empty",
                "Action: Create one below"
            )));
        }
    }

    private ItemStack emptyHardcoreItem() {
        return item(Material.NETHERITE_SWORD, "Hardcore Server", NamedTextColor.RED, List.of(
            "Status: Not created",
            "Mode: Vanilla hardcore",
            "",
            "Left-click: Create and join",
            "Right-click: Create and start",
            "Shift-right-click: Reset after 10s confirm"
        ));
    }

    private ItemStack emptyPvpItem() {
        return item(Material.DIAMOND_SWORD, "PvP Practice", NamedTextColor.GOLD, List.of(
            "Status: Not created",
            "Mode: 1v1 practice hub",
            "",
            "Left-click: Create and join",
            "Right-click: Create and start",
            "Shift-left-click: Restart",
            "Shift-right-click: Protected"
        ));
    }

    private ItemStack hardcoreItem(InstanceDescriptor instance) {
        List<String> lore = new ArrayList<>();
        lore.add("ID: " + instance.id());
        lore.add("Status: " + instance.status().label());
        lore.add("Detail: " + instance.status().detail());
        lore.add("PID: " + pidLabel(instance));
        lore.add("Ready: " + readyLabel(instance));
        lore.add("Since: " + sinceLabel(instance));
        lore.add("Port: " + instance.port());
        lore.add("Mode: Hardcore");
        lore.add("");
        lore.add("Left-click: Join");
        lore.add("Right-click: Start or stop");
        lore.add("Shift-left-click: Restart");
        lore.add("Shift-right-click: Reset");
        lore.add("Reset: 10s confirm required");
        return item(Material.NETHERITE_SWORD, "Hardcore Server", color(instance.status()), lore);
    }

    private ItemStack pvpItem(InstanceDescriptor instance) {
        List<String> lore = new ArrayList<>();
        lore.add("ID: " + instance.id());
        lore.add("Status: " + instance.status().label());
        lore.add("Detail: " + instance.status().detail());
        lore.add("PID: " + pidLabel(instance));
        lore.add("Ready: " + readyLabel(instance));
        lore.add("Since: " + sinceLabel(instance));
        lore.add("Port: " + instance.port());
        lore.add("Mode: Practice 1v1");
        lore.add("");
        lore.add("Left-click: Join");
        lore.add("Right-click: Start or stop");
        lore.add("Shift-left-click: Restart");
        lore.add("Shift-right-click: Protected");
        return item(Material.DIAMOND_SWORD, "PvP Practice", color(instance.status()), lore);
    }

    private ItemStack instanceItem(InstanceDescriptor instance) {
        Material material = switch (instance.status()) {
            case ONLINE -> Material.LIME_CONCRETE;
            case STARTING -> Material.YELLOW_CONCRETE;
            case RESTARTING -> Material.GOLD_BLOCK;
            case CRASHED -> Material.RED_CONCRETE;
            case STOPPING -> Material.ORANGE_CONCRETE;
            case STOPPED -> Material.GRAY_CONCRETE;
        };
        return item(
            material,
            instance.displayName(),
            color(instance.status()),
            List.of(
                "ID: " + instance.id(),
                "Status: " + instance.status().label(),
                "Detail: " + instance.status().detail(),
                "PID: " + pidLabel(instance),
                "Ready: " + readyLabel(instance),
                "Since: " + sinceLabel(instance),
                "Port: " + instance.port(),
                "Template: " + instance.templateId(),
                "Difficulty: " + difficultyLabel(instance.difficulty()),
                "Challenges: " + challengeSummary(instance),
                "",
                "Left-click: Join",
                "Right-click: Start or stop",
                "Shift-left-click: Restart",
                "Shift-right-click: Delete"
            )
        );
    }

    private static String challengeSummary(InstanceDescriptor instance) {
        return instance.enabledChallengeIds().isEmpty() ? "-" : String.join(", ", instance.enabledChallengeIds());
    }

    private static NamedTextColor color(InstanceStatus status) {
        return switch (status) {
            case ONLINE -> NamedTextColor.GREEN;
            case STARTING -> NamedTextColor.YELLOW;
            case RESTARTING -> NamedTextColor.GOLD;
            case CRASHED -> NamedTextColor.RED;
            case STOPPING -> NamedTextColor.GOLD;
            case STOPPED -> NamedTextColor.GRAY;
        };
    }

    private static long count(List<InstanceDescriptor> instances, InstanceStatus status) {
        return instances.stream().filter(instance -> instance.status() == status).count();
    }

    private static String pidLabel(InstanceDescriptor instance) {
        return instance.hasPid() ? Long.toString(instance.pid()) : "-";
    }

    private static String readyLabel(InstanceDescriptor instance) {
        if (instance.status() == InstanceStatus.ONLINE) {
            return "yes";
        }
        if (instance.status().hasRunningProcess()) {
            return instance.ready() ? "yes" : "no";
        }
        return "-";
    }

    private static String sinceLabel(InstanceDescriptor instance) {
        long changedAt = instance.statusChangedAt();
        if (changedAt <= 0L) {
            return "-";
        }
        long elapsedMillis = Math.max(0L, System.currentTimeMillis() - changedAt);
        Duration duration = Duration.ofMillis(elapsedMillis);
        long minutes = duration.toMinutes();
        long seconds = duration.minusMinutes(minutes).toSeconds();
        if (minutes <= 0L) {
            return seconds + "s";
        }
        return minutes + "m " + seconds + "s";
    }

    private static String difficultyLabel(org.bukkit.Difficulty difficulty) {
        return switch (difficulty) {
            case PEACEFUL -> "Peaceful";
            case EASY -> "Easy";
            case NORMAL -> "Normal";
            case HARD -> "Hard";
        };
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
