package io.github.la.pvp.match;

import io.github.la.pvp.arena.Arena;
import io.github.la.pvp.arena.ArenaManager;
import io.github.la.pvp.arena.ArenaType;
import io.github.la.pvp.kit.PvpKit;
import io.github.la.pvp.stats.StatsService;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.util.Vector;

public final class MatchManager {
    private static final int POST_MATCH_SECONDS = 5;

    private final JavaPlugin plugin;
    private final ArenaManager arenaManager;
    private final StatsService statsService;
    private final Location spawn;
    private final int countdownSeconds;
    private final int timeLimitSeconds;
    private final Map<UUID, Match> playerMatches = new HashMap<>();
    private final Map<UUID, Match> matches = new HashMap<>();
    private final Map<UUID, PlayerSnapshot> snapshots = new HashMap<>();

    public MatchManager(JavaPlugin plugin, ArenaManager arenaManager, StatsService statsService, Location spawn) {
        this.plugin = plugin;
        this.arenaManager = arenaManager;
        this.statsService = statsService;
        this.spawn = spawn.clone();
        this.countdownSeconds = Math.max(1, plugin.getConfig().getInt("duels.countdown-seconds", 5));
        this.timeLimitSeconds = Math.max(30, plugin.getConfig().getInt("duels.match-time-limit-seconds", 600));
    }

    public boolean startMatch(Player playerA, Player playerB, PvpKit kit) {
        if (isBusy(playerA.getUniqueId()) || isBusy(playerB.getUniqueId())) {
            return false;
        }
        Optional<Arena> arena = this.arenaManager.reserve(kit.arenaType());
        if (arena.isEmpty()) {
            return false;
        }

        Match match = new Match(UUID.randomUUID(), playerA.getUniqueId(), playerB.getUniqueId(), kit, arena.get());
        this.matches.put(match.id(), match);
        this.playerMatches.put(playerA.getUniqueId(), match);
        this.playerMatches.put(playerB.getUniqueId(), match);

        preparePlayer(playerA, kit, arena.get().spawnA());
        preparePlayer(playerB, kit, arena.get().spawnB());
        playerA.sendMessage("Match starting against " + playerB.getName() + " with kit " + kit.id() + ".");
        playerB.sendMessage("Match starting against " + playerA.getName() + " with kit " + kit.id() + ".");
        runCountdown(match);
        return true;
    }

    public boolean isBusy(UUID uuid) {
        Match match = this.playerMatches.get(uuid);
        return match != null && match.state() != MatchState.ENDED;
    }

    public boolean isInMatch(UUID uuid) {
        Match match = this.playerMatches.get(uuid);
        return match != null && match.state() == MatchState.IN_MATCH;
    }

    public boolean isCountdown(UUID uuid) {
        Match match = this.playerMatches.get(uuid);
        return match != null && match.state() == MatchState.COUNTDOWN;
    }

    public Optional<Match> match(UUID uuid) {
        Match match = this.playerMatches.get(uuid);
        if (match == null || match.state() == MatchState.ENDED) {
            return Optional.empty();
        }
        return Optional.of(match);
    }

    public boolean canTakeDamage(Player player) {
        return match(player.getUniqueId()).map(match -> match.state() == MatchState.IN_MATCH).orElse(false);
    }

    public boolean canDamage(Player damager, Player victim) {
        Match damagerMatch = this.playerMatches.get(damager.getUniqueId());
        Match victimMatch = this.playerMatches.get(victim.getUniqueId());
        return damagerMatch != null
            && damagerMatch == victimMatch
            && damagerMatch.state() == MatchState.IN_MATCH;
    }

    public boolean isCrystalCombat(Player player) {
        return match(player.getUniqueId())
            .map(match -> match.state() == MatchState.IN_MATCH && match.kit().id().equals("crystal") && match.arena().type() == ArenaType.CRYSTAL)
            .orElse(false);
    }

    public boolean canPlaceBlock(Player player, Material material) {
        Optional<Match> optionalMatch = match(player.getUniqueId());
        if (optionalMatch.isEmpty() || optionalMatch.get().state() != MatchState.IN_MATCH) {
            return false;
        }
        Match match = optionalMatch.get();
        if (match.kit().id().equals("uhc")) {
            return material == Material.COBWEB
                || material == Material.OAK_PLANKS
                || material == Material.WATER
                || material == Material.LAVA;
        }
        if (match.kit().id().equals("crystal") && match.arena().type() == ArenaType.CRYSTAL) {
            return material == Material.OBSIDIAN || material == Material.RESPAWN_ANCHOR || material == Material.GLOWSTONE;
        }
        return false;
    }

    public boolean canFillBucket(Player player, Material sourceMaterial) {
        Optional<Match> optionalMatch = match(player.getUniqueId());
        if (optionalMatch.isEmpty() || optionalMatch.get().state() != MatchState.IN_MATCH) {
            return false;
        }
        Match match = optionalMatch.get();
        return match.kit().id().equals("uhc") && (sourceMaterial == Material.WATER || sourceMaterial == Material.LAVA);
    }

    public void trackPlacedBlock(Player player, Location location) {
        match(player.getUniqueId()).ifPresent(match -> this.arenaManager.trackBlock(match.arena(), location));
    }

    public void trackEntity(Player player, org.bukkit.entity.Entity entity) {
        match(player.getUniqueId()).ifPresent(match -> this.arenaManager.trackEntity(match.arena(), entity));
    }

    public void leave(Player player) {
        Match match = this.playerMatches.get(player.getUniqueId());
        if (match == null || match.state() == MatchState.ENDED) {
            player.sendMessage("You are not in a match.");
            return;
        }
        if (match.state() == MatchState.POST_MATCH) {
            player.sendMessage("Leaving the arena.");
            finalizePostMatch(match);
            return;
        }
        UUID opponentUuid = match.opponent(player.getUniqueId());
        Player opponent = opponentUuid == null ? null : Bukkit.getPlayer(opponentUuid);
        if (opponent == null) {
            endCancelled(match, "Match cancelled.");
            return;
        }
        endWithWinner(match, opponent, player, "Opponent left the match.", true);
    }

    public void handleQuit(Player player) {
        Match match = this.playerMatches.get(player.getUniqueId());
        if (match == null || match.state() == MatchState.ENDED) {
            return;
        }
        if (match.state() == MatchState.POST_MATCH) {
            finalizePostMatch(match);
            return;
        }
        UUID opponentUuid = match.opponent(player.getUniqueId());
        Player opponent = opponentUuid == null ? null : Bukkit.getPlayer(opponentUuid);
        if (opponent == null) {
            endCancelled(match, "Match cancelled.");
            return;
        }
        endWithWinner(match, opponent, player, "Opponent quit.", true);
    }

    public void handleDeath(PlayerDeathEvent event) {
        Player loser = event.getPlayer();
        Match match = this.playerMatches.get(loser.getUniqueId());
        if (match == null || match.state() == MatchState.ENDED) {
            return;
        }
        event.getDrops().clear();
        event.setShouldDropExperience(false);
        event.setDroppedExp(0);
        event.setShowDeathMessages(false);
        UUID opponentUuid = match.opponent(loser.getUniqueId());
        Player winner = opponentUuid == null ? null : Bukkit.getPlayer(opponentUuid);
        this.plugin.getServer().getScheduler().runTask(this.plugin, () -> {
            if (winner == null || !winner.isOnline()) {
                endCancelled(match, "Match cancelled.");
                return;
            }
            endWithWinner(match, winner, loser, "Opponent died.", true);
        });
    }

    public void handleOutOfBounds(Player player) {
        Match match = this.playerMatches.get(player.getUniqueId());
        if (match == null || match.state() != MatchState.IN_MATCH || !match.arena().isOutOfBounds(player.getLocation())) {
            return;
        }
        UUID opponentUuid = match.opponent(player.getUniqueId());
        Player opponent = opponentUuid == null ? null : Bukkit.getPlayer(opponentUuid);
        if (opponent == null) {
            endCancelled(match, "Match cancelled.");
            return;
        }
        endWithWinner(match, opponent, player, "Opponent left the arena.", true);
    }

    public void cancelAll() {
        for (Match match : new ArrayList<>(this.matches.values())) {
            endCancelled(match, "PvP plugin is reloading.");
        }
    }

    public void requestRematch(Player player) {
        Match match = this.playerMatches.get(player.getUniqueId());
        if (match == null || match.state() != MatchState.POST_MATCH) {
            player.sendMessage("There is no rematch window right now.");
            return;
        }
        if (match.requestRematch(player.getUniqueId())) {
            player.sendMessage("Rematch requested. Waiting for opponent.");
            UUID opponentUuid = match.opponent(player.getUniqueId());
            Player opponent = opponentUuid == null ? null : Bukkit.getPlayer(opponentUuid);
            if (opponent != null) {
                opponent.sendMessage(player.getName() + " wants a rematch. Use /pvp rematch.");
            }
        }
        if (match.bothRequestedRematch()) {
            startRematch(match);
        }
    }

    public void moveToSpawn(Player player) {
        player.teleport(this.spawn);
        resetForSpawn(player);
    }

    private void preparePlayer(Player player, PvpKit kit, Location target) {
        this.snapshots.put(player.getUniqueId(), PlayerSnapshot.capture(player));
        clearPotionEffects(player);
        player.setGameMode(GameMode.SURVIVAL);
        player.setFireTicks(0);
        player.setFoodLevel(20);
        player.setSaturation(20.0F);
        player.setExp(0.0F);
        player.setLevel(0);
        player.setHealth(20.0D);
        player.teleport(target);
        kit.apply(player);
    }

    private void runCountdown(Match match) {
        int[] remaining = {this.countdownSeconds};
        match.countdownTask(this.plugin.getServer().getScheduler().runTaskTimer(this.plugin, () -> {
            Player playerA = Bukkit.getPlayer(match.playerA());
            Player playerB = Bukkit.getPlayer(match.playerB());
            if (playerA == null || playerB == null || !playerA.isOnline() || !playerB.isOnline()) {
                endCancelled(match, "Match cancelled.");
                return;
            }
            if (remaining[0] <= 0) {
                resetToFightStart(playerA, match.arena().spawnA());
                resetToFightStart(playerB, match.arena().spawnB());
                match.state(MatchState.IN_MATCH);
                playerA.sendTitle("Fight", "", 0, 25, 10);
                playerB.sendTitle("Fight", "", 0, 25, 10);
                playerA.playSound(playerA.getLocation(), Sound.ENTITY_ENDER_DRAGON_GROWL, 0.4F, 1.8F);
                playerB.playSound(playerB.getLocation(), Sound.ENTITY_ENDER_DRAGON_GROWL, 0.4F, 1.8F);
                if (match.countdownTask() != null) {
                    match.countdownTask().cancel();
                }
                match.timeoutTask(this.plugin.getServer().getScheduler().runTaskLater(this.plugin, () -> handleTimeout(match), this.timeLimitSeconds * 20L));
                return;
            }
            String number = Integer.toString(remaining[0]);
            playerA.sendTitle(number, "Damage is disabled", 0, 20, 5);
            playerB.sendTitle(number, "Damage is disabled", 0, 20, 5);
            remaining[0]--;
        }, 0L, 20L));
    }

    private static void resetToFightStart(Player player, Location location) {
        player.setVelocity(new Vector(0.0D, 0.0D, 0.0D));
        player.setFallDistance(0.0F);
        player.setFireTicks(0);
        player.teleport(location);
        player.closeInventory();
    }

    private void handleTimeout(Match match) {
        if (match.state() == MatchState.ENDED) {
            return;
        }
        Player playerA = Bukkit.getPlayer(match.playerA());
        Player playerB = Bukkit.getPlayer(match.playerB());
        if (playerA == null || playerB == null) {
            endCancelled(match, "Match timed out.");
            return;
        }
        if (playerA.getHealth() > playerB.getHealth()) {
            endWithWinner(match, playerA, playerB, "Time limit reached.", false);
        } else if (playerB.getHealth() > playerA.getHealth()) {
            endWithWinner(match, playerB, playerA, "Time limit reached.", false);
        } else {
            endCancelled(match, "Time limit reached. Draw.");
        }
    }

    private void endWithWinner(Match match, Player winner, Player loser, String reason, boolean killAndDeath) {
        if (match.state() == MatchState.ENDED || match.state() == MatchState.POST_MATCH) {
            return;
        }
        match.state(MatchState.POST_MATCH);
        match.cancelTasks();
        this.statsService.recordResult(winner, loser, killAndDeath);
        beginPostMatch(match, winner, loser, reason);
    }

    private void endCancelled(Match match, String message) {
        if (match.state() == MatchState.ENDED) {
            return;
        }
        match.state(MatchState.ENDED);
        match.cancelTasks();
        List<Player> players = new ArrayList<>();
        Player playerA = Bukkit.getPlayer(match.playerA());
        Player playerB = Bukkit.getPlayer(match.playerB());
        if (playerA != null) {
            playerA.sendMessage(message);
            players.add(playerA);
        }
        if (playerB != null) {
            playerB.sendMessage(message);
            players.add(playerB);
        }
        cleanup(match, players);
    }

    private void beginPostMatch(Match match, Player winner, Player loser, String reason) {
        winner.sendMessage("You won. " + reason + " Rematch window: " + POST_MATCH_SECONDS + "s.");
        loser.sendMessage("You lost. " + reason + " Rematch window: " + POST_MATCH_SECONDS + "s.");
        winner.sendTitle(winner.getName() + " Won", "Rematch: /pvp rematch", 5, 70, 10);
        loser.sendTitle(winner.getName() + " Won", "You are now spectating", 5, 70, 10);
        winner.setGameMode(GameMode.SURVIVAL);
        loser.setGameMode(GameMode.SPECTATOR);
        winner.getInventory().setItem(7, hotbarItem(Material.LIME_DYE, "Rematch", NamedTextColor.GREEN, List.of(
            "Action: Request another round",
            "Window: " + POST_MATCH_SECONDS + " seconds"
        )));
        loser.getInventory().setItem(7, hotbarItem(Material.LIME_DYE, "Rematch", NamedTextColor.GREEN, List.of(
            "Action: Request another round",
            "Window: " + POST_MATCH_SECONDS + " seconds"
        )));
        winner.getInventory().setItem(8, hotbarItem(Material.BARRIER, "Leave Arena", NamedTextColor.RED, List.of(
            "Action: Return to spawn",
            "Rematch: Cancels this window"
        )));
        loser.getInventory().setItem(8, hotbarItem(Material.BARRIER, "Leave Arena", NamedTextColor.RED, List.of(
            "Action: Return to spawn",
            "Rematch: Cancels this window"
        )));
        winner.updateInventory();
        loser.updateInventory();
        match.postMatchTask(this.plugin.getServer().getScheduler().runTaskLater(this.plugin, () -> finalizePostMatch(match), POST_MATCH_SECONDS * 20L));
    }

    private void startRematch(Match match) {
        Player playerA = Bukkit.getPlayer(match.playerA());
        Player playerB = Bukkit.getPlayer(match.playerB());
        if (playerA == null || playerB == null || !playerA.isOnline() || !playerB.isOnline()) {
            finalizePostMatch(match);
            return;
        }
        PvpKit kit = match.kit();
        match.cancelTasks();
        match.state(MatchState.ENDED);
        this.arenaManager.release(match.arena());
        this.playerMatches.remove(match.playerA());
        this.playerMatches.remove(match.playerB());
        this.matches.remove(match.id());
        playerA.sendMessage("Rematch accepted.");
        playerB.sendMessage("Rematch accepted.");
        if (!startMatch(playerA, playerB, kit)) {
            playerA.sendMessage("No free arena for the rematch.");
            playerB.sendMessage("No free arena for the rematch.");
            moveToSpawn(playerA);
            moveToSpawn(playerB);
        }
    }

    private void finalizePostMatch(Match match) {
        if (match.state() == MatchState.ENDED) {
            return;
        }
        match.state(MatchState.ENDED);
        match.cancelTasks();
        List<Player> players = new ArrayList<>();
        Player playerA = Bukkit.getPlayer(match.playerA());
        Player playerB = Bukkit.getPlayer(match.playerB());
        if (playerA != null) {
            players.add(playerA);
        }
        if (playerB != null) {
            players.add(playerB);
        }
        cleanup(match, players);
    }

    private void cleanup(Match match, List<Player> players) {
        for (Player player : players) {
            this.snapshots.remove(player.getUniqueId());
            moveToSpawn(player);
        }
        World world = match.arena().center().getWorld();
        if (world != null) {
            for (Item item : world.getEntitiesByClass(Item.class)) {
                if (match.arena().contains(item.getLocation())) {
                    item.remove();
                }
            }
        }
        this.arenaManager.release(match.arena());
        this.playerMatches.remove(match.playerA());
        this.playerMatches.remove(match.playerB());
        this.matches.remove(match.id());
    }

    private void resetForSpawn(Player player) {
        player.resetTitle();
        player.setGameMode(GameMode.ADVENTURE);
        player.setFireTicks(0);
        player.setFoodLevel(20);
        player.setSaturation(20.0F);
        player.setHealth(20.0D);
        clearPotionEffects(player);
        player.getInventory().clear();
        player.getInventory().setArmorContents(new ItemStack[4]);
        player.getInventory().setItemInOffHand(null);
        player.getInventory().setItem(0, hotbarItem(Material.NETHER_STAR, "PvP Hub", NamedTextColor.GOLD, List.of(
            "Action: Open practice menu",
            "Stats: Record, streak and queues"
        )));
        player.getInventory().setItem(1, hotbarItem(Material.DIAMOND_SWORD, "1v1 Queue", NamedTextColor.GREEN, List.of(
            "Action: Pick a kit queue",
            "Start: Match begins at two players"
        )));
        player.getInventory().setItem(2, hotbarItem(Material.BOOK, "Kit Browser", NamedTextColor.AQUA, List.of(
            "Action: Preview loadouts",
            "Tip: Right-click kits for contents"
        )));
        player.getInventory().setItem(8, hotbarItem(Material.BARRIER, "Leave Match", NamedTextColor.RED, List.of(
            "Action: Leave queue or forfeit",
            "Match: Forfeit counts as a loss"
        )));
        player.updateInventory();
    }

    private static ItemStack hotbarItem(Material material, String name, NamedTextColor color, List<String> lore) {
        ItemStack stack = new ItemStack(material);
        org.bukkit.inventory.meta.ItemMeta meta = stack.getItemMeta();
        meta.displayName(Component.text(name, color).decoration(TextDecoration.ITALIC, false));
        meta.lore(lore.stream().map(MatchManager::hotbarLore).toList());
        stack.setItemMeta(meta);
        return stack;
    }

    private static Component hotbarLore(String line) {
        NamedTextColor color = line.startsWith("Action:") || line.startsWith("Tip:") ? NamedTextColor.YELLOW : NamedTextColor.GRAY;
        if (line.startsWith("Stats:") || line.startsWith("Start:") || line.startsWith("Match:")
            || line.startsWith("Window:") || line.startsWith("Rematch:")) {
            color = NamedTextColor.WHITE;
        }
        return Component.text(line, color).decoration(TextDecoration.ITALIC, false);
    }

    private static void clearPotionEffects(Player player) {
        for (PotionEffect effect : player.getActivePotionEffects()) {
            player.removePotionEffect(effect.getType());
        }
    }

    private record PlayerSnapshot(
        ItemStack[] contents,
        ItemStack[] armor,
        ItemStack offhand,
        GameMode gameMode,
        int food,
        float saturation,
        float exp,
        int level,
        int fireTicks,
        List<PotionEffect> effects
    ) {
        static PlayerSnapshot capture(Player player) {
            return new PlayerSnapshot(
                player.getInventory().getContents(),
                player.getInventory().getArmorContents(),
                player.getInventory().getItemInOffHand(),
                player.getGameMode(),
                player.getFoodLevel(),
                player.getSaturation(),
                player.getExp(),
                player.getLevel(),
                player.getFireTicks(),
                List.copyOf(player.getActivePotionEffects())
            );
        }
    }
}
