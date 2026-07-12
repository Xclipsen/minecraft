package io.github.la.challenge.timer;

import io.github.la.challenge.run.ServerFreezeService;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.plugin.java.JavaPlugin;

public final class TimerService {
    private final JavaPlugin plugin;
    private final TimerStyle style;
    private final ServerFreezeService freezeService;
    private BukkitTask task;
    private long elapsedSeconds;
    private long animationFrame;
    private int accumulatedTicks;
    private boolean running;

    public TimerService(JavaPlugin plugin, ServerFreezeService freezeService) {
        this.plugin = plugin;
        this.style = TimerStyle.fromConfig(plugin.getConfig());
        this.freezeService = freezeService;
        this.elapsedSeconds = plugin.getConfig().getLong("timer.elapsed-seconds", 0L);
        this.running = plugin.getConfig().getBoolean("timer.running", false);
    }

    public void startTicker() {
        if (this.task != null) {
            return;
        }
        int intervalTicks = Math.max(1, this.plugin.getConfig().getInt("timer.display.animation-interval-ticks", 5));
        this.task = this.plugin.getServer().getScheduler().runTaskTimer(this.plugin, () -> {
            this.animationFrame++;
            tickElapsedTime(intervalTicks);
            render();
        }, intervalTicks, intervalTicks);
    }

    public void start() {
        this.elapsedSeconds = 0L;
        this.running = true;
        save();
    }

    public void pause() {
        this.running = false;
        save();
    }

    public void resume() {
        this.running = true;
        save();
    }

    public void stop() {
        this.running = false;
        save();
    }

    public void reset() {
        this.elapsedSeconds = 0L;
        this.running = false;
        save();
    }

    public boolean isRunning() {
        return this.running;
    }

    public boolean isActive() {
        return this.running && !isFrozen();
    }

    public boolean isFrozen() {
        return this.running && this.freezeService.isFrozen();
    }

    public long elapsedSeconds() {
        return this.elapsedSeconds;
    }

    public String formatted() {
        return TimerFormatter.format(this.elapsedSeconds);
    }

    public String displayText() {
        if (!this.plugin.getConfig().getBoolean("timer.display.show-day-count", true)) {
            return formatted();
        }
        return TimerFormatter.formatWithDay(worldDay(), this.elapsedSeconds);
    }

    public void shutdown() {
        save();
        if (this.task != null) {
            this.task.cancel();
            this.task = null;
        }
    }

    private void tickElapsedTime(int intervalTicks) {
        if (!isActive()) {
            this.accumulatedTicks = 0;
            return;
        }
        this.accumulatedTicks += intervalTicks;
        while (this.accumulatedTicks >= 20) {
            this.elapsedSeconds++;
            this.accumulatedTicks -= 20;
            if (this.elapsedSeconds % 30 == 0) {
                save();
            }
        }
    }

    private void render() {
        Component label = this.style.render(displayText(), this.animationFrame);
        Bukkit.getOnlinePlayers().forEach(player -> player.sendActionBar(label));
    }

    private long worldDay() {
        if (Bukkit.getWorlds().isEmpty()) {
            return 1L;
        }
        World world = Bukkit.getWorlds().getFirst();
        return Math.max(1L, (world.getFullTime() / 24_000L) + 1L);
    }

    private void save() {
        this.plugin.getConfig().set("timer.elapsed-seconds", this.elapsedSeconds);
        this.plugin.getConfig().set("timer.running", this.running);
        this.plugin.saveConfig();
    }
}
