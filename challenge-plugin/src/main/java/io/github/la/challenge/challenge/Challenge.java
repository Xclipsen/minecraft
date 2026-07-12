package io.github.la.challenge.challenge;

import java.util.List;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.Listener;

public abstract class Challenge implements Listener {
    private ChallengeContext context;

    public abstract String id();

    public abstract String displayName();

    public abstract Material icon();

    public abstract List<String> description();

    public final void bind(ChallengeContext context) {
        this.context = context;
    }

    protected final ChallengeContext context() {
        if (this.context == null) {
            throw new IllegalStateException("Challenge has not been registered: " + id());
        }
        return this.context;
    }

    protected final boolean shouldAffect(Player player) {
        return context().manager().isEnabled(id())
            && context().timer().isActive()
            && !context().manager().isExcluded(player)
            && player.getGameMode() != GameMode.SPECTATOR;
    }

    public void onActivated() {
    }

    public void onDeactivated() {
    }
}
