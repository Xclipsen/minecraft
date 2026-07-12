package io.github.la.challenge.challenge.impl;

import io.github.la.challenge.challenge.Challenge;
import java.util.List;
import org.bukkit.Material;
import org.bukkit.event.EventHandler;
import org.bukkit.event.player.PlayerMoveEvent;

public final class NoJumpChallenge extends Challenge {
    private static final String CONFIG_PATH = "challenges.no_jump.";

    @Override
    public String id() {
        return "no_jump";
    }

    @Override
    public String displayName() {
        return "No Jump";
    }

    @Override
    public Material icon() {
        return Material.RABBIT_FOOT;
    }

    @Override
    public List<String> description() {
        return List.of("Jumping is blocked", "or kills the player.");
    }

    @EventHandler(ignoreCancelled = true)
    public void onMove(PlayerMoveEvent event) {
        if (!shouldAffect(event.getPlayer()) || event.getTo() == null) {
            return;
        }
        boolean movingUp = event.getTo().getY() > event.getFrom().getY() + 0.25D;
        boolean likelyJump = event.getPlayer().getVelocity().getY() > 0.1D && !event.getPlayer().isFlying();
        if (movingUp && likelyJump) {
            event.setCancelled(true);
            if ("kill".equalsIgnoreCase(mode())) {
                event.getPlayer().damage(Math.max(1000.0D, event.getPlayer().getHealth() + event.getPlayer().getAbsorptionAmount()));
                return;
            }
            event.getPlayer().sendMessage("Jump blocked.");
        }
    }

    private String mode() {
        return context().plugin().getConfig().getString(CONFIG_PATH + "mode", "block");
    }
}
