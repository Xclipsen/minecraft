package io.github.la.challengehub;

import io.github.la.challengehub.controller.ControllerException;
import io.github.la.challengehub.gui.HubMenuListener;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.player.PlayerInteractAtEntityEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

public final class LobbyInteractionListener implements Listener {
    private static final long INTERACTION_DEBOUNCE_MILLIS = 500L;
    private static final List<Station> STATIONS = List.of(
        new Station("hub", 0.5D, 76.0D, 22.5D, label(
            "CHALLENGE HUB",
            NamedTextColor.AQUA,
            "Server waehlen und verwalten",
            "Klicken zum Oeffnen"
        )),
        new Station("creator", -28.5D, 76.0D, 2.5D, label(
            "CHALLENGE ERSTELLEN",
            NamedTextColor.GREEN,
            "Vorlage, Regeln und Seed festlegen",
            "Klicken zum Konfigurieren"
        )),
        new Station("pvp", 28.5D, 76.0D, 2.5D, label(
            "PVP PRACTICE",
            NamedTextColor.GOLD,
            "Kits trainieren und Duelle spielen",
            "Klicken zum Starten und Verbinden"
        ))
    );

    private final HubMenuListener menuListener;
    private final NamespacedKey ownedEntityKey;
    private final NamespacedKey stationKey;
    private final Map<UUID, Long> lastInteractionMillis = new ConcurrentHashMap<>();

    public LobbyInteractionListener(JavaPlugin plugin, HubMenuListener menuListener) {
        this.menuListener = menuListener;
        this.ownedEntityKey = new NamespacedKey(plugin, "lobby_interaction_entity");
        this.stationKey = new NamespacedKey(plugin, "lobby_interaction_station");
    }

    public void ensureEntities(World world) {
        for (Station station : STATIONS) {
            Location location = new Location(world, station.x(), station.y(), station.z());
            for (Entity entity : world.getChunkAt(location).getEntities()) {
                if (entity.getPersistentDataContainer().has(this.ownedEntityKey, PersistentDataType.BYTE)) {
                    entity.remove();
                }
            }
        }
        for (Station station : STATIONS) {
            Location location = new Location(world, station.x(), station.y(), station.z());
            world.spawn(location, TextDisplay.class, display -> configureDisplay(display, station));
            world.spawn(location, Interaction.class, interaction -> configureInteraction(interaction, station));
        }
    }

    @EventHandler
    public void onPlayerInteractEntity(PlayerInteractEntityEvent event) {
        if (event instanceof PlayerInteractAtEntityEvent) {
            return;
        }
        handleRightClick(event);
    }

    @EventHandler
    public void onPlayerInteractAtEntity(PlayerInteractAtEntityEvent event) {
        handleRightClick(event);
    }

    @EventHandler
    public void onEntityDamage(EntityDamageByEntityEvent event) {
        if (!(event.getDamager() instanceof Player player)) {
            return;
        }
        String station = station(event.getEntity());
        if (station == null) {
            return;
        }
        event.setCancelled(true);
        activate(player, station);
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        this.lastInteractionMillis.remove(event.getPlayer().getUniqueId());
    }

    private void handleRightClick(PlayerInteractEntityEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) {
            return;
        }
        String station = station(event.getRightClicked());
        if (station == null) {
            return;
        }
        event.setCancelled(true);
        activate(event.getPlayer(), station);
    }

    private void activate(Player player, String station) {
        long now = System.currentTimeMillis();
        Long previous = this.lastInteractionMillis.put(player.getUniqueId(), now);
        if (previous != null && now - previous < INTERACTION_DEBOUNCE_MILLIS) {
            return;
        }
        try {
            switch (station) {
                case "hub" -> this.menuListener.openHub(player);
                case "creator" -> this.menuListener.openCreator(player);
                case "pvp" -> this.menuListener.createStartConnectPvp(player);
                default -> {
                }
            }
        } catch (ControllerException | IOException exception) {
            player.sendMessage("ChallengeHub: " + exception.getMessage());
        }
    }

    private void configureDisplay(TextDisplay display, Station station) {
        tag(display, station.id());
        display.text(station.label());
        display.setBillboard(Display.Billboard.CENTER);
        display.setAlignment(TextDisplay.TextAlignment.CENTER);
        display.setLineWidth(240);
        display.setShadowed(true);
        display.setSeeThrough(false);
        display.setViewRange(0.75F);
        display.setPersistent(true);
        display.setInvulnerable(true);
        display.setGravity(false);
    }

    private void configureInteraction(Interaction interaction, Station station) {
        tag(interaction, station.id());
        interaction.setInteractionWidth(3.5F);
        interaction.setInteractionHeight(2.0F);
        interaction.setResponsive(true);
        interaction.setPersistent(true);
        interaction.setInvulnerable(true);
        interaction.setGravity(false);
    }

    private void tag(Entity entity, String station) {
        entity.getPersistentDataContainer().set(this.ownedEntityKey, PersistentDataType.BYTE, (byte) 1);
        entity.getPersistentDataContainer().set(this.stationKey, PersistentDataType.STRING, station);
    }

    private String station(Entity entity) {
        if (!(entity instanceof Interaction)
            || !entity.getPersistentDataContainer().has(this.ownedEntityKey, PersistentDataType.BYTE)) {
            return null;
        }
        return entity.getPersistentDataContainer().get(this.stationKey, PersistentDataType.STRING);
    }

    private static Component label(String title, NamedTextColor color, String description, String action) {
        return Component.text()
            .append(Component.text(title, color, TextDecoration.BOLD))
            .append(Component.newline())
            .append(Component.text(description, NamedTextColor.WHITE))
            .append(Component.newline())
            .append(Component.text(action, NamedTextColor.YELLOW))
            .build();
    }

    private record Station(String id, double x, double y, double z, Component label) {
    }
}
