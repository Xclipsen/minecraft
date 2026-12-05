package io.github.la.challenge;

import io.github.la.challenge.challenge.ChallengeManager;
import io.github.la.challenge.challenge.impl.NoJumpChallenge;
import io.github.la.challenge.challenge.impl.RandomDropsChallenge;
import io.github.la.challenge.challenge.impl.SameChunksChallenge;
import io.github.la.challenge.command.CommandRouter;
import io.github.la.challenge.command.UtilityCommandRouter;
import io.github.la.challenge.gui.ChallengeMenuListener;
import io.github.la.challenge.run.DeathSpectatorListener;
import io.github.la.challenge.run.ServerFreezeService;
import io.github.la.challenge.run.TestingBossBarService;
import io.github.la.challenge.seed.McsrSeedService;
import io.github.la.challenge.timer.TimerService;
import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;

public final class LaChallengePlugin extends JavaPlugin {
    private ServerFreezeService freezeService;
    private TestingBossBarService testingBossBarService;
    private TimerService timerService;
    private ChallengeManager challengeManager;
    private McsrSeedService mcsrSeedService;

    @Override
    public void onEnable() {
        saveDefaultConfig();

        this.freezeService = new ServerFreezeService(this);
        this.testingBossBarService = new TestingBossBarService(this);
        this.timerService = new TimerService(this, this.freezeService);
        this.challengeManager = new ChallengeManager(this, this.timerService);
        this.challengeManager.register(new NoJumpChallenge());
        this.challengeManager.register(new RandomDropsChallenge());
        this.challengeManager.register(new SameChunksChallenge());
        this.mcsrSeedService = new McsrSeedService(this);

        getServer().getPluginManager().registerEvents(this.freezeService, this);
        getServer().getPluginManager().registerEvents(this.testingBossBarService, this);
        getServer().getPluginManager().registerEvents(new ChallengeMenuListener(this, this.challengeManager, this.timerService), this);
        getServer().getPluginManager().registerEvents(new DeathSpectatorListener(this, this.timerService), this);
        getServer().getPluginManager().registerEvents(this.mcsrSeedService, this);

        CommandRouter commandRouter = new CommandRouter(this, this.challengeManager, this.timerService);
        PluginCommand command = getCommand("challenge");
        if (command != null) {
            command.setExecutor(commandRouter);
            command.setTabCompleter(commandRouter);
        }
        UtilityCommandRouter utilityCommandRouter = new UtilityCommandRouter();
        getServer().getPluginManager().registerEvents(utilityCommandRouter, this);
        registerUtilityCommand("ping", utilityCommandRouter);
        registerUtilityCommand("tps", utilityCommandRouter);

        this.timerService.startTicker();
        this.freezeService.start();
        this.testingBossBarService.start();
        this.mcsrSeedService.start();
        getLogger().info("Challenge system enabled.");
    }

    private void registerUtilityCommand(String name, UtilityCommandRouter router) {
        PluginCommand command = getCommand(name);
        if (command != null) {
            command.setExecutor(router);
            command.setTabCompleter(router);
        }
    }

    @Override
    public void onDisable() {
        if (this.challengeManager != null) {
            this.challengeManager.disableAll();
        }
        if (this.timerService != null) {
            this.timerService.shutdown();
        }
        if (this.freezeService != null) {
            this.freezeService.shutdown();
        }
        if (this.testingBossBarService != null) {
            this.testingBossBarService.shutdown();
        }
    }
}
