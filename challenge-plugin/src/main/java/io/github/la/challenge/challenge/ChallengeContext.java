package io.github.la.challenge.challenge;

import io.github.la.challenge.timer.TimerService;
import org.bukkit.plugin.java.JavaPlugin;

public record ChallengeContext(JavaPlugin plugin, ChallengeManager manager, TimerService timer) {
}
