package io.github.la.pvp.bot;

final class BotActionWindup {
    private final long readyAt;
    private final long expiresAt;

    BotActionWindup(long startedAt, int windupTicks, int maximumLookTicks) {
        this.readyAt = startedAt + Math.max(0, windupTicks);
        this.expiresAt = this.readyAt + Math.max(1, maximumLookTicks);
    }

    Status status(long now, boolean aligned) {
        if (now > this.expiresAt) {
            return Status.EXPIRED;
        }
        if (now >= this.readyAt && aligned) {
            return Status.READY;
        }
        return Status.WAITING;
    }

    enum Status {
        WAITING,
        READY,
        EXPIRED
    }
}
