package io.github.la.pvp.match;

import io.github.la.pvp.arena.Arena;
import io.github.la.pvp.arena.ArenaManager;
import io.github.la.pvp.arena.ArenaType;
import io.github.la.pvp.bot.BotDifficulty;
import io.github.la.pvp.bot.BotManager;
import io.github.la.pvp.bot.BotSession;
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
import org.bukkit.entity.Entity;
import org.bukkit.entity.EnderCrystal;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.event.inventory.InventoryType;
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
    private BotManager botManager;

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

    public void botManager(BotManager botManager) {
        this.botManager = botManager;
    }

    public boolean startBotMatch(Player human, PvpKit kit, BotDifficulty difficulty) {
        if (this.botManager == null || isBusy(human.getUniqueId())) {
            human.sendMessage("You cannot start bot training right now.");
            return false;
        }
        Optional<Arena> arena = this.arenaManager.reserve(kit.arenaType());
        if (arena.isEmpty()) {
            human.sendMessage("No free arena is available for this kit.");
            return false;
        }
        UUID matchId = UUID.randomUUID();
        Optional<BotSession> optionalSession = this.botManager.createSession(matchId, human, kit, difficulty, arena.get(), arena.get().spawnB());
        if (optionalSession.isEmpty()) {
            this.arenaManager.release(arena.get());
            human.sendMessage("The training bot could not be created.");
            return false;
        }
        BotSession session = optionalSession.get();
        Player bot = session.player();
        if (bot == null) {
            this.botManager.destroy(session.id());
            this.arenaManager.release(arena.get());
            human.sendMessage("The training bot could not spawn.");
            return false;
        }
        Match match = new Match(matchId, human.getUniqueId(), bot.getUniqueId(), kit, arena.get(), session.id(), difficulty);
        this.matches.put(match.id(), match);
        this.playerMatches.put(human.getUniqueId(), match);
        preparePlayer(human, kit, arena.get().spawnA());
        resetBotToFightStart(bot, arena.get().spawnB());
        human.sendMessage("Training against " + difficulty.displayName() + " " + kit.displayName() + " bot.");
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

    public boolean isInMatch(Entity entity) {
        return matchForEntity(entity).map(match -> match.state() == MatchState.IN_MATCH).orElse(false);
    }

    public boolean isCountdown(UUID uuid) {
        Match match = this.playerMatches.get(uuid);
        return match != null && match.state() == MatchState.COUNTDOWN;
    }

    public boolean isPostMatch(UUID uuid) {
        Match match = this.playerMatches.get(uuid);
        return match != null && match.state() == MatchState.POST_MATCH;
    }

    public boolean isBusy(Player player) {
        return isBusy(player.getUniqueId());
    }

    public Optional<Match> match(UUID uuid) {
        Match match = this.playerMatches.get(uuid);
        if (match == null || match.state() == MatchState.ENDED) {
            return Optional.empty();
        }
        return Optional.of(match);
    }

    public boolean canTakeDamage(Entity entity) {
        return matchForEntity(entity).map(match -> match.state() == MatchState.IN_MATCH).orElse(false);
    }

    public boolean canDamage(Entity damager, Entity victim) {
        Match damagerMatch = matchForEntity(damager).orElse(null);
        Match victimMatch = matchForEntity(victim).orElse(null);
        return damagerMatch != null
            && damagerMatch == victimMatch
            && damagerMatch.state() == MatchState.IN_MATCH;
    }

    public boolean isCrystalCombat(Entity entity) {
        return matchForEntity(entity)
            .map(match -> MatchRulePolicy.isCrystalCombat(match.state(), match.kit().rules(), match.arena().type()))
            .orElse(false);
    }

    public boolean canDamageCrystal(Entity attacker, EnderCrystal crystal) {
        return matchForEntity(attacker)
            .filter(match -> MatchRulePolicy.isCrystalCombat(match.state(), match.kit().rules(), match.arena().type()))
            .filter(match -> match.arena().containsAction(crystal.getLocation()))
            .isPresent();
    }

    public boolean isActiveMatchCrystal(EnderCrystal crystal) {
        return this.matches.values().stream()
            .anyMatch(match -> MatchRulePolicy.isCrystalCombat(match.state(), match.kit().rules(), match.arena().type())
                && match.arena().containsAction(crystal.getLocation()));
    }

    public boolean canPlaceBlock(Player player, Material material, Location location) {
        Optional<Match> optionalMatch = match(player.getUniqueId());
        if (optionalMatch.isEmpty()) {
            return false;
        }
        Match match = optionalMatch.get();
        return MatchRulePolicy.canPlace(
            match.state(),
            match.kit().rules(),
            match.arena().containsAction(location),
            player.getWorld().equals(match.arena().center().getWorld()),
            material
        );
    }

    public boolean canBreakBlock(Player player, Location location, Material material) {
        Optional<Match> optionalMatch = match(player.getUniqueId());
        if (optionalMatch.isEmpty()) {
            return false;
        }
        Match match = optionalMatch.get();
        return MatchRulePolicy.canBreak(
            match.state(),
            match.kit().rules(),
            match.arena().containsAction(location),
            match.arena().isTouchedBlock(location),
            material
        );
    }

    public boolean canFillBucket(Player player, Material sourceMaterial, Location location) {
        Optional<Match> optionalMatch = match(player.getUniqueId());
        if (optionalMatch.isEmpty()) {
            return false;
        }
        Match match = optionalMatch.get();
        return MatchRulePolicy.canFillBucket(match.state(), match.kit().rules(), match.arena().containsAction(location), sourceMaterial);
    }

    public boolean canUseCrystalBlock(Player player, Location location) {
        return match(player.getUniqueId())
            .filter(match -> MatchRulePolicy.canUseCrystalBlock(
                match.state(),
                match.kit().rules(),
                match.arena().type(),
                match.arena().containsAction(location)
            ))
            .isPresent();
    }

    public boolean allowsNaturalRegeneration(Player player) {
        return match(player.getUniqueId()).map(match -> match.kit().rules().naturalRegeneration()).orElse(true);
    }

    public boolean canTeleportWithinMatch(Player player, Location destination) {
        return match(player.getUniqueId()).map(match -> match.arena().contains(destination)).orElse(true);
    }

    public void trackPlacedBlock(Player player, Location location) {
        match(player.getUniqueId()).filter(match -> match.arena().containsAction(location)).ifPresent(match -> this.arenaManager.trackBlock(match.arena(), location));
    }

    public void trackEntity(Player player, org.bukkit.entity.Entity entity) {
        match(player.getUniqueId()).filter(match -> match.arena().containsAction(entity.getLocation())).ifPresent(match -> this.arenaManager.trackEntity(match.arena(), entity));
    }

    public boolean trackFluidFlow(Location source, Location target) {
        for (Match match : this.matches.values()) {
            if (match.state() == MatchState.IN_MATCH && match.arena().isTouchedBlock(source) && match.arena().containsAction(target)) {
                this.arenaManager.trackBlock(match.arena(), target);
                return true;
            }
        }
        return false;
    }

    public void trackBotBlock(UUID sessionId, Location location) {
        botMatch(sessionId).ifPresent(match -> this.arenaManager.trackBlock(match.arena(), location));
    }

    public void trackBotEntity(UUID sessionId, Entity entity) {
        botMatch(sessionId).ifPresent(match -> this.arenaManager.trackEntity(match.arena(), entity));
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
        if (match.state() == MatchState.COUNTDOWN) {
            endCancelled(match, "Match cancelled before the fight started.");
            return;
        }
        if (match.isBotMatch()) {
            endBotMatch(match, false, "You forfeited the training match.");
            return;
        }
        UUID opponentUuid = match.opponent(player.getUniqueId());
        Player opponent = opponentUuid == null ? null : Bukkit.getPlayer(opponentUuid);
        if (opponent == null) {
            endCancelled(match, "Match cancelled.");
            return;
        }
        endWithWinner(match, opponent, player, "Opponent left the match.", false);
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
        if (match.state() == MatchState.COUNTDOWN) {
            endCancelled(match, "Match cancelled before the fight started.");
            return;
        }
        if (match.isBotMatch()) {
            this.statsService.recordTrainingResult(player, match.kit().id(), match.botDifficulty(), false);
            endCancelled(match, "Training match ended because the player quit.");
            return;
        }
        UUID opponentUuid = match.opponent(player.getUniqueId());
        Player opponent = opponentUuid == null ? null : Bukkit.getPlayer(opponentUuid);
        if (opponent == null) {
            endCancelled(match, "Match cancelled.");
            return;
        }
        endWithWinner(match, opponent, player, "Opponent quit.", false);
    }

    public void handleDeath(PlayerDeathEvent event) {
        Player loser = event.getPlayer();
        Match match = this.playerMatches.get(loser.getUniqueId());
        if (match == null || match.state() == MatchState.ENDED) {
            return;
        }
        if (match.isBotMatch() && this.botManager != null && this.botManager.isBot(loser)) {
            event.getDrops().clear();
            event.setShouldDropExperience(false);
            event.setDroppedExp(0);
            event.setShowDeathMessages(false);
            return;
        }
        event.getDrops().clear();
        event.setShouldDropExperience(false);
        event.setDroppedExp(0);
        event.setShowDeathMessages(false);
        if (match.isBotMatch()) {
            if (markBotPostMatch(match, loser.getUniqueId(), false)) {
                this.plugin.getServer().getScheduler().runTask(this.plugin, () -> beginBotPostMatch(match, loser, false, "The bot won."));
            }
            return;
        }
        UUID opponentUuid = match.opponent(loser.getUniqueId());
        Player winner = opponentUuid == null ? null : Bukkit.getPlayer(opponentUuid);
        if (winner != null && winner.isOnline() && markPostMatch(match, winner, loser, true)) {
            this.plugin.getServer().getScheduler().runTask(this.plugin, () -> beginPostMatch(match, winner, loser, "Opponent died."));
            return;
        }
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
        if (match.isBotMatch()) {
            endBotMatch(match, false, "You left the arena.");
            return;
        }
        UUID opponentUuid = match.opponent(player.getUniqueId());
        Player opponent = opponentUuid == null ? null : Bukkit.getPlayer(opponentUuid);
        if (opponent == null) {
            endCancelled(match, "Match cancelled.");
            return;
        }
        endWithWinner(match, opponent, player, "Opponent left the arena.", false);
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
        if (match.isBotMatch()) {
            PvpKit kit = match.kit();
            BotDifficulty difficulty = match.botDifficulty();
            finalizePostMatch(match);
            player.sendMessage("Starting bot rematch.");
            if (!startBotMatch(player, kit, difficulty)) {
                player.sendMessage("The bot rematch could not be started.");
            }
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

    public Optional<Location> postMatchRespawnLocation(Player player) {
        Match match = this.playerMatches.get(player.getUniqueId());
        if (match == null || match.state() != MatchState.POST_MATCH) {
            return Optional.empty();
        }
        Location location = match.arena().center().add(0.0D, 3.0D, 0.0D);
        location.setYaw(player.getLocation().getYaw());
        location.setPitch(player.getLocation().getPitch());
        return Optional.of(location);
    }

    public void restorePostMatchState(Player player) {
        Match match = this.playerMatches.get(player.getUniqueId());
        if (match == null || match.state() != MatchState.POST_MATCH) {
            return;
        }
        applyPostMatchState(match, player);
    }

    public void handleBotDeath(UUID sessionId) {
        Optional<Match> optionalMatch = botMatch(sessionId);
        if (optionalMatch.isEmpty()) {
            return;
        }
        Match match = optionalMatch.get();
        Player human = Bukkit.getPlayer(match.playerA());
        if (human == null || !human.isOnline()) {
            endCancelled(match, "Training match cancelled.");
            return;
        }
        endBotMatch(match, true, "You defeated the bot.");
    }

    public void handleBotOutOfBounds(UUID sessionId) {
        botMatch(sessionId).ifPresent(match -> {
            Player human = Bukkit.getPlayer(match.playerA());
            if (human == null || !human.isOnline()) {
                endCancelled(match, "Training match cancelled.");
            } else {
                endBotMatch(match, true, "The bot left the arena.");
            }
        });
    }

    public void handleBotUnavailable(UUID sessionId) {
        botMatch(sessionId).ifPresent(match -> endCancelled(match, "Training bot became unavailable."));
    }

    private void preparePlayer(Player player, PvpKit kit, Location target) {
        clearInventoryState(player);
        clearPotionEffects(player);
        player.setGameMode(GameMode.SURVIVAL);
        player.setFireTicks(0);
        player.setAbsorptionAmount(0.0D);
        player.setFoodLevel(20);
        player.setSaturation(20.0F);
        player.setExp(0.0F);
        player.setLevel(0);
        player.setHealth(Math.min(20.0D, player.getMaxHealth()));
        player.teleport(target);
        kit.apply(player);
    }

    private void runCountdown(Match match) {
        int[] remaining = {this.countdownSeconds};
        match.countdownTask(this.plugin.getServer().getScheduler().runTaskTimer(this.plugin, () -> {
            Player playerA = Bukkit.getPlayer(match.playerA());
            Player playerB = resolveOpponent(match);
            if (playerA == null || playerB == null || !playerA.isOnline() || (!match.isBotMatch() && !playerB.isOnline())) {
                endCancelled(match, "Match cancelled.");
                return;
            }
            if (remaining[0] <= 0) {
                resetToFightStart(playerA, match.arena().spawnA());
                resetToFightStart(playerB, match.arena().spawnB());
                match.state(MatchState.IN_MATCH);
                if (match.isBotMatch() && this.botManager != null) {
                    this.botManager.activate(match.botSessionId());
                }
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
        player.setAbsorptionAmount(0.0D);
        player.clearActiveItem();
        player.teleport(location);
        player.closeInventory();
    }

    private static void resetBotToFightStart(Player player, Location location) {
        clearPotionEffects(player);
        player.setFireTicks(0);
        player.setFoodLevel(20);
        player.setSaturation(20.0F);
        player.setHealth(20.0D);
        resetToFightStart(player, location);
    }

    private void handleTimeout(Match match) {
        if (match.state() == MatchState.ENDED) {
            return;
        }
        Player playerA = Bukkit.getPlayer(match.playerA());
        Player playerB = resolveOpponent(match);
        if (playerA == null || playerB == null) {
            endCancelled(match, "Match timed out.");
            return;
        }
        if (match.isBotMatch()) {
            if (playerA.getHealth() > playerB.getHealth()) {
                endBotMatch(match, true, "Time limit reached.");
            } else if (playerB.getHealth() > playerA.getHealth()) {
                endBotMatch(match, false, "Time limit reached.");
            } else {
                endCancelled(match, "Time limit reached. Draw.");
            }
        } else if (playerA.getHealth() > playerB.getHealth()) {
            endWithWinner(match, playerA, playerB, "Time limit reached.", false);
        } else if (playerB.getHealth() > playerA.getHealth()) {
            endWithWinner(match, playerB, playerA, "Time limit reached.", false);
        } else {
            endCancelled(match, "Time limit reached. Draw.");
        }
    }

    private void endWithWinner(Match match, Player winner, Player loser, String reason, boolean killAndDeath) {
        if (!markPostMatch(match, winner, loser, killAndDeath)) {
            return;
        }
        beginPostMatch(match, winner, loser, reason);
    }

    private boolean markPostMatch(Match match, Player winner, Player loser, boolean killAndDeath) {
        if (match.state() == MatchState.ENDED || match.state() == MatchState.POST_MATCH) {
            return false;
        }
        match.state(MatchState.POST_MATCH);
        match.cancelTasks();
        match.loser(loser.getUniqueId());
        this.statsService.recordResult(match.kit().id(), winner, loser, killAndDeath);
        return true;
    }

    private void endBotMatch(Match match, boolean humanWon, String reason) {
        Player human = Bukkit.getPlayer(match.playerA());
        if (human == null || !human.isOnline()) {
            endCancelled(match, reason);
            return;
        }
        UUID loser = humanWon ? match.playerB() : human.getUniqueId();
        if (!markBotPostMatch(match, loser, humanWon)) {
            return;
        }
        beginBotPostMatch(match, human, humanWon, reason);
    }

    private boolean markBotPostMatch(Match match, UUID loser, boolean humanWon) {
        if (match.state() == MatchState.ENDED || match.state() == MatchState.POST_MATCH) {
            return false;
        }
        Player human = Bukkit.getPlayer(match.playerA());
        if (human == null) {
            return false;
        }
        match.state(MatchState.POST_MATCH);
        match.cancelTasks();
        match.loser(loser);
        this.statsService.recordTrainingResult(human, match.kit().id(), match.botDifficulty(), humanWon);
        if (this.botManager != null) {
            this.botManager.stop(match.botSessionId());
            this.plugin.getServer().getScheduler().runTask(this.plugin, () -> this.botManager.destroy(match.botSessionId()));
        }
        return true;
    }

    private void endCancelled(Match match, String message) {
        if (match.state() == MatchState.ENDED) {
            return;
        }
        match.state(MatchState.ENDED);
        match.cancelTasks();
        List<Player> players = new ArrayList<>();
        Player playerA = Bukkit.getPlayer(match.playerA());
        Player playerB = resolveOpponent(match);
        if (playerA != null) {
            playerA.sendMessage(message);
            players.add(playerA);
        }
        if (!match.isBotMatch() && playerB != null) {
            playerB.sendMessage(message);
            players.add(playerB);
        }
        cleanup(match, players);
    }

    private void beginPostMatch(Match match, Player winner, Player loser, String reason) {
        if (match.state() != MatchState.POST_MATCH) {
            return;
        }
        if (!winner.isOnline() || !loser.isOnline()) {
            finalizePostMatch(match);
            return;
        }
        winner.sendMessage("You won. " + reason + " Rematch window: " + POST_MATCH_SECONDS + "s.");
        loser.sendMessage("You lost. " + reason + " Rematch window: " + POST_MATCH_SECONDS + "s.");
        winner.sendTitle(winner.getName() + " Won", "Rematch: /pvp rematch", 5, 70, 10);
        loser.sendTitle(winner.getName() + " Won", "You are now spectating", 5, 70, 10);
        applyPostMatchState(match, winner);
        applyPostMatchState(match, loser);
        match.postMatchTask(this.plugin.getServer().getScheduler().runTaskLater(this.plugin, () -> finalizePostMatch(match), POST_MATCH_SECONDS * 20L));
    }

    private void beginBotPostMatch(Match match, Player human, boolean humanWon, String reason) {
        if (match.state() != MatchState.POST_MATCH || !human.isOnline()) {
            finalizePostMatch(match);
            return;
        }
        human.sendMessage((humanWon ? "Training won. " : "Training lost. ") + reason + " Rematch window: " + POST_MATCH_SECONDS + "s.");
        human.sendTitle(humanWon ? "Training Won" : "Training Lost", "Rematch: /pvp rematch", 5, 70, 10);
        applyPostMatchState(match, human);
        match.postMatchTask(this.plugin.getServer().getScheduler().runTaskLater(this.plugin, () -> finalizePostMatch(match), POST_MATCH_SECONDS * 20L));
    }

    private static void applyPostMatchState(Match match, Player player) {
        player.setVelocity(new Vector(0.0D, 0.0D, 0.0D));
        player.setFallDistance(0.0F);
        player.setFireTicks(0);
        player.setFoodLevel(20);
        player.setSaturation(20.0F);
        clearPotionEffects(player);
        player.setGameMode(player.getUniqueId().equals(match.loser()) ? GameMode.SPECTATOR : GameMode.SURVIVAL);
        applyPostMatchInventory(player);
        player.updateInventory();
    }

    private static void applyPostMatchInventory(Player player) {
        clearInventoryState(player);
        player.getInventory().setArmorContents(new ItemStack[4]);
        player.getInventory().setItemInOffHand(null);
        player.getInventory().setItem(4, hotbarItem(Material.BLAZE_ROD, "Rematch", NamedTextColor.GREEN, List.of(
            "Action: Request another round",
            "Window: " + POST_MATCH_SECONDS + " seconds"
        )));
        player.getInventory().setItem(8, hotbarItem(Material.BARRIER, "Leave Arena", NamedTextColor.RED, List.of(
            "Action: Return to spawn",
            "Rematch: Cancels this window"
        )));
    }

    private void startRematch(Match match) {
        Player playerA = Bukkit.getPlayer(match.playerA());
        Player playerB = resolveOpponent(match);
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
        Player playerB = resolveOpponent(match);
        if (playerA != null) {
            players.add(playerA);
        }
        if (!match.isBotMatch() && playerB != null) {
            players.add(playerB);
        }
        cleanup(match, players);
    }

    private void cleanup(Match match, List<Player> players) {
        for (Player player : players) {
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
        if (!match.isBotMatch()) {
            this.playerMatches.remove(match.playerB());
        }
        this.matches.remove(match.id());
        if (match.isBotMatch() && this.botManager != null) {
            this.botManager.destroy(match.botSessionId());
        }
    }

    private Optional<Match> matchForEntity(Entity entity) {
        Match humanMatch = this.playerMatches.get(entity.getUniqueId());
        if (humanMatch != null && humanMatch.state() != MatchState.ENDED) {
            return Optional.of(humanMatch);
        }
        if (this.botManager == null) {
            return Optional.empty();
        }
        return this.botManager.session(entity).map(BotSession::matchId).map(this.matches::get).filter(java.util.Objects::nonNull);
    }

    private Optional<Match> botMatch(UUID sessionId) {
        if (this.botManager == null) {
            return Optional.empty();
        }
        return this.botManager.session(sessionId).map(BotSession::matchId).map(this.matches::get).filter(java.util.Objects::nonNull);
    }

    private Player resolveOpponent(Match match) {
        if (match.isBotMatch()) {
            return this.botManager == null ? null : this.botManager.player(match.botSessionId());
        }
        return Bukkit.getPlayer(match.playerB());
    }

    private void resetForSpawn(Player player) {
        player.resetTitle();
        player.setGameMode(GameMode.ADVENTURE);
        player.setFireTicks(0);
        player.setFoodLevel(20);
        player.setSaturation(20.0F);
        player.setHealth(Math.min(20.0D, player.getMaxHealth()));
        player.setAbsorptionAmount(0.0D);
        clearPotionEffects(player);
        clearInventoryState(player);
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

    private static void clearInventoryState(Player player) {
        player.clearActiveItem();
        if (player.getOpenInventory().getType() == InventoryType.CRAFTING) {
            player.getOpenInventory().getTopInventory().clear();
        }
        player.getOpenInventory().setCursor(null);
        player.closeInventory();
        player.getInventory().clear();
        player.getInventory().setArmorContents(new ItemStack[4]);
        player.getInventory().setItemInOffHand(null);
    }
}
