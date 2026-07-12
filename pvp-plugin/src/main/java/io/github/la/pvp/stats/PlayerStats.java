package io.github.la.pvp.stats;

public final class PlayerStats {
    private String name;
    private int wins;
    private int losses;
    private int kills;
    private int deaths;
    private int streak;
    private int bestStreak;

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
}
