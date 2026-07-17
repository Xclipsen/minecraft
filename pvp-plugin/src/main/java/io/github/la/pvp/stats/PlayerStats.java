package io.github.la.pvp.stats;

import io.github.la.pvp.bot.BotDifficulty;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

public final class PlayerStats {
    private String name;
    private int wins;
    private int losses;
    private int kills;
    private int deaths;
    private int streak;
    private int bestStreak;
    private int trainingWins;
    private int trainingLosses;
    private final Map<String, CompetitiveRecord> competitiveRecords = new LinkedHashMap<>();
    private final Map<String, TrainingRecord> trainingRecords = new LinkedHashMap<>();

    public PlayerStats(String name) {
        this.name = name;
    }

    public String name() {
        return this.name;
    }

    public void name(String name) {
        if (name != null && !name.isBlank()) {
            this.name = name;
        }
    }

    public int wins() {
        return this.wins;
    }

    public int losses() {
        return this.losses;
    }

    public int kills() {
        return this.kills;
    }

    public int deaths() {
        return this.deaths;
    }

    public int streak() {
        return this.streak;
    }

    public int bestStreak() {
        return this.bestStreak;
    }

    public int trainingWins() {
        return this.trainingWins;
    }

    public int trainingLosses() {
        return this.trainingLosses;
    }

    public Map<String, CompetitiveRecord> competitiveRecords() {
        return Map.copyOf(this.competitiveRecords);
    }

    public CompetitiveRecord competitiveRecord(String kitId) {
        return this.competitiveRecords.getOrDefault(normalizeKitId(kitId), new CompetitiveRecord(0, 0));
    }

    public Map<String, TrainingRecord> trainingRecords() {
        return Map.copyOf(this.trainingRecords);
    }

    public TrainingRecord trainingRecord(String kitId, BotDifficulty difficulty) {
        return this.trainingRecords.computeIfAbsent(trainingKey(kitId, difficulty), ignored -> new TrainingRecord());
    }

    public void wins(int wins) {
        this.wins = wins;
    }

    public void losses(int losses) {
        this.losses = losses;
    }

    public void kills(int kills) {
        this.kills = kills;
    }

    public void deaths(int deaths) {
        this.deaths = deaths;
    }

    public void streak(int streak) {
        this.streak = streak;
    }

    public void bestStreak(int bestStreak) {
        this.bestStreak = bestStreak;
    }

    public void trainingWins(int trainingWins) {
        this.trainingWins = trainingWins;
    }

    public void trainingLosses(int trainingLosses) {
        this.trainingLosses = trainingLosses;
    }

    public void trainingRecord(String key, int wins, int losses) {
        this.trainingRecords.put(key, new TrainingRecord(wins, losses));
    }

    public void competitiveRecord(String kitId, int wins, int losses) {
        this.competitiveRecords.put(normalizeKitId(kitId), new CompetitiveRecord(wins, losses));
    }

    public void recordWin(boolean kill) {
        this.wins++;
        if (kill) {
            this.kills++;
        }
        this.streak++;
        this.bestStreak = Math.max(this.bestStreak, this.streak);
    }

    public void recordLoss(boolean death) {
        this.losses++;
        if (death) {
            this.deaths++;
        }
        this.streak = 0;
    }

    public void recordWin(String kitId, boolean kill) {
        recordWin(kill);
        CompetitiveRecord current = competitiveRecord(kitId);
        competitiveRecord(kitId, current.wins() + 1, current.losses());
    }

    public void recordLoss(String kitId, boolean death) {
        recordLoss(death);
        CompetitiveRecord current = competitiveRecord(kitId);
        competitiveRecord(kitId, current.wins(), current.losses() + 1);
    }

    public void recordTraining(String kitId, BotDifficulty difficulty, boolean won) {
        TrainingRecord record = trainingRecord(kitId, difficulty);
        if (won) {
            this.trainingWins++;
            record.wins++;
        } else {
            this.trainingLosses++;
            record.losses++;
        }
    }

    public static String trainingKey(String kitId, BotDifficulty difficulty) {
        return kitId + "." + difficulty.name().toLowerCase(java.util.Locale.ROOT);
    }

    private static String normalizeKitId(String kitId) {
        if (kitId == null || kitId.isBlank()) {
            throw new IllegalArgumentException("Kit id must not be blank");
        }
        return kitId.toLowerCase(Locale.ROOT);
    }

    public record CompetitiveRecord(int wins, int losses) {
    }

    public static final class TrainingRecord {
        private int wins;
        private int losses;

        public TrainingRecord() {
        }

        private TrainingRecord(int wins, int losses) {
            this.wins = wins;
            this.losses = losses;
        }

        public int wins() {
            return this.wins;
        }

        public int losses() {
            return this.losses;
        }
    }
}
