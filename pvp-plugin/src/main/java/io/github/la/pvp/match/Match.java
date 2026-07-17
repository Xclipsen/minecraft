package io.github.la.pvp.match;

import io.github.la.pvp.arena.Arena;
import io.github.la.pvp.bot.BotDifficulty;
import io.github.la.pvp.kit.PvpKit;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import org.bukkit.scheduler.BukkitTask;

public final class Match {
    private final UUID id;
    private final UUID playerA;
    private final UUID playerB;
    private final PvpKit kit;
    private final Arena arena;
    private MatchState state = MatchState.COUNTDOWN;
    private BukkitTask countdownTask;
    private BukkitTask timeoutTask;
    private BukkitTask postMatchTask;
    private final Set<UUID> rematchRequests = new HashSet<>();
    private UUID loser;
    private final UUID botSessionId;
    private final BotDifficulty botDifficulty;

    public Match(UUID id, UUID playerA, UUID playerB, PvpKit kit, Arena arena) {
        this(id, playerA, playerB, kit, arena, null, null);
    }

    public Match(UUID id, UUID playerA, UUID playerB, PvpKit kit, Arena arena, UUID botSessionId, BotDifficulty botDifficulty) {
        this.id = id;
        this.playerA = playerA;
        this.playerB = playerB;
        this.kit = kit;
        this.arena = arena;
        this.botSessionId = botSessionId;
        this.botDifficulty = botDifficulty;
    }

    public UUID id() {
        return this.id;
    }

    public UUID playerA() {
        return this.playerA;
    }

    public UUID playerB() {
        return this.playerB;
    }

    public PvpKit kit() {
        return this.kit;
    }

    public Arena arena() {
        return this.arena;
    }

    public boolean isBotMatch() {
        return this.botSessionId != null;
    }

    public UUID botSessionId() {
        return this.botSessionId;
    }

    public BotDifficulty botDifficulty() {
        return this.botDifficulty;
    }

    public MatchState state() {
        return this.state;
    }

    public void state(MatchState state) {
        this.state = state;
    }

    public BukkitTask countdownTask() {
        return this.countdownTask;
    }

    public void countdownTask(BukkitTask countdownTask) {
        this.countdownTask = countdownTask;
    }

    public BukkitTask timeoutTask() {
        return this.timeoutTask;
    }

    public void timeoutTask(BukkitTask timeoutTask) {
        this.timeoutTask = timeoutTask;
    }

    public BukkitTask postMatchTask() {
        return this.postMatchTask;
    }

    public void postMatchTask(BukkitTask postMatchTask) {
        this.postMatchTask = postMatchTask;
    }

    public UUID loser() {
        return this.loser;
    }

    public void loser(UUID loser) {
        this.loser = loser;
    }

    public boolean requestRematch(UUID uuid) {
        if (!contains(uuid)) {
            return false;
        }
        return this.rematchRequests.add(uuid);
    }

    public boolean bothRequestedRematch() {
        return this.rematchRequests.contains(this.playerA) && this.rematchRequests.contains(this.playerB);
    }

    public boolean contains(UUID uuid) {
        return this.playerA.equals(uuid) || this.playerB.equals(uuid);
    }

    public UUID opponent(UUID uuid) {
        if (this.playerA.equals(uuid)) {
            return this.playerB;
        }
        if (this.playerB.equals(uuid)) {
            return this.playerA;
        }
        return null;
    }

    public void cancelTasks() {
        if (this.countdownTask != null) {
            this.countdownTask.cancel();
        }
        if (this.timeoutTask != null) {
            this.timeoutTask.cancel();
        }
        if (this.postMatchTask != null) {
            this.postMatchTask.cancel();
        }
    }
}
