package io.github.la.challengehub.seed;

import io.github.la.challengehub.controller.NetworkLayout;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import org.bukkit.plugin.java.JavaPlugin;

public final class NativeSeedFinderService implements SeedFinderService {
    private final JavaPlugin plugin;
    private final SeedFinderConfig config;
    private final LavaValidationService lavaValidationService;
    private final ExecutorService executor;
    private final Semaphore permits;
    private final ConcurrentHashMap<UUID, RunningJob> jobs = new ConcurrentHashMap<>();

    public NativeSeedFinderService(JavaPlugin plugin, NetworkLayout layout, SeedFinderConfig config) {
        this.plugin = plugin;
        this.config = config;
        this.lavaValidationService = new LavaValidationService(plugin, layout, config);
        this.executor = Executors.newFixedThreadPool(config.maxConcurrentJobs(), runnable -> {
            Thread thread = new Thread(runnable, "challengehub-seedfinder");
            thread.setDaemon(true);
            return thread;
        });
        this.permits = new Semaphore(config.maxConcurrentJobs());
    }

    @Override
    public boolean isAvailable() {
        return this.config.enabled() && Files.isRegularFile(this.config.seedfinderBinary()) && Files.isExecutable(this.config.seedfinderBinary());
    }

    @Override
    public CompletableFuture<SeedSearchResult> findSeed(UUID ownerUuid, SeedSearchCriteria criteria) {
        UUID jobOwner = ownerUuid == null ? new UUID(0L, 0L) : ownerUuid;
        RunningJob previous = this.jobs.remove(jobOwner);
        if (previous != null) {
            previous.cancel();
        }

        CompletableFuture<SeedSearchResult> future = new CompletableFuture<>();
        RunningJob runningJob = new RunningJob(future);
        this.jobs.put(jobOwner, runningJob);
        this.executor.execute(() -> runSearch(jobOwner, criteria, runningJob));
        return future;
    }

    @Override
    public void cancel(UUID ownerUuid) {
        RunningJob job = this.jobs.remove(ownerUuid);
        if (job != null) {
            job.cancel();
        }
    }

    @Override
    public void shutdown() {
        for (RunningJob job : this.jobs.values()) {
            job.cancel();
        }
        this.jobs.clear();
        this.executor.shutdownNow();
    }

    private void runSearch(UUID ownerUuid, SeedSearchCriteria rawCriteria, RunningJob runningJob) {
        boolean acquired = false;
        try {
            if (!this.config.enabled()) {
                throw new SeedSearchException("Seedfinder is disabled in config.yml.");
            }
            if (!isAvailable()) {
                throw new SeedSearchException("Seedfinder unavailable. Run ./gradlew installLocalNetworkPlugins.");
            }
            if (!this.permits.tryAcquire()) {
                throw new SeedSearchException("Another seed search is already running.");
            }
            acquired = true;

            SeedSearchCriteria criteria = (rawCriteria == null ? this.config.defaultCriteria() : rawCriteria).clamped(this.config);
            SeedSearchJson.ParsedSeedSearch parsed = runNativeTool(criteria, runningJob);
            if (parsed.timeout()) {
                throw new SeedSearchException(parsed.message().isBlank() ? "Seed search timed out." : parsed.message());
            }
            SeedSearchResult result = parsed.best();
            if (criteria.lavaPool()) {
                result = validateLava(ownerUuid, criteria, parsed.candidates());
            }
            runningJob.future().complete(result);
        } catch (Throwable throwable) {
            if (throwable instanceof InterruptedException) {
                Thread.currentThread().interrupt();
            }
            runningJob.future().completeExceptionally(throwable instanceof CompletionException ? throwable.getCause() : throwable);
        } finally {
            if (acquired) {
                this.permits.release();
            }
            this.jobs.remove(ownerUuid, runningJob);
        }
    }

    private SeedSearchJson.ParsedSeedSearch runNativeTool(SeedSearchCriteria criteria, RunningJob runningJob) throws IOException, InterruptedException {
        List<String> command = nativeCommand(criteria);
        Process process = new ProcessBuilder(command)
            .directory(this.config.seedfinderBinary().getParent().toFile())
            .redirectErrorStream(true)
            .start();
        runningJob.process().set(process);

        long waitSeconds = Math.max(1L, criteria.timeoutSeconds() + 5L);
        boolean finished = process.waitFor(waitSeconds, TimeUnit.SECONDS);
        byte[] outputBytes = process.getInputStream().readAllBytes();
        String output = new String(outputBytes, StandardCharsets.UTF_8).trim();
        if (!finished) {
            process.destroyForcibly();
            throw new SeedSearchException("Seed search timed out after " + criteria.timeoutSeconds() + "s.");
        }
        if (output.isBlank()) {
            throw new SeedSearchException("Seedfinder returned no output.");
        }
        SeedSearchJson.ParsedSeedSearch parsed;
        try {
            parsed = SeedSearchJson.parseToolResult(output);
        } catch (SeedSearchException exception) {
            throw new SeedSearchException("Seedfinder returned invalid JSON: " + output, exception);
        }
        if (process.exitValue() != 0 && !parsed.timeout()) {
            throw new SeedSearchException("Seedfinder failed with exit " + process.exitValue() + ": " + output);
        }
        return parsed;
    }

    private SeedSearchResult validateLava(UUID ownerUuid, SeedSearchCriteria criteria, List<SeedSearchResult> candidates) {
        List<SeedSearchResult> limited = candidates.stream()
            .limit(this.config.lavaValidationMaxCandidates())
            .toList();
        for (SeedSearchResult candidate : limited) {
            try {
                SeedFeatureMatch lava = this.lavaValidationService.validate(ownerUuid, candidate.seed(), criteria);
                if (lava == null) {
                    continue;
                }
                List<SeedFeatureMatch> matches = new ArrayList<>();
                for (SeedFeatureMatch match : candidate.matches()) {
                    if (!"lava_pool_candidate".equals(match.feature())) {
                        matches.add(match);
                    }
                }
                matches.add(lava);
                return candidate.withMatches(matches);
            } catch (SeedSearchException exception) {
                throw exception;
            } catch (IOException | InterruptedException exception) {
                if (exception instanceof InterruptedException) {
                    Thread.currentThread().interrupt();
                }
                throw new SeedSearchException("Lava validation failed: " + exception.getMessage(), exception);
            }
        }
        throw new SeedSearchException("No validated surface lava pool found after checking " + limited.size()
            + " seed candidates. Try again or disable Lava Pool for this create.");
    }

    private List<String> nativeCommand(SeedSearchCriteria criteria) {
        List<String> command = new ArrayList<>();
        command.add(this.config.seedfinderBinary().toString());
        command.add("--minecraft-version");
        command.add(this.config.minecraftVersion());
        command.add("--spawn-radius");
        command.add(Integer.toString(criteria.spawnRadius()));
        command.add("--village-radius");
        command.add(Integer.toString(criteria.villageRadius()));
        command.add("--structure-radius");
        command.add(Integer.toString(criteria.structureRadius()));
        command.add("--lava-radius");
        command.add(Integer.toString(criteria.lavaRadius()));
        command.add("--nether-radius");
        command.add(Integer.toString(criteria.netherRadius()));
        command.add("--timeout");
        command.add(Integer.toString(criteria.timeoutSeconds()));
        command.add("--candidates");
        command.add(Integer.toString(criteria.lavaPool() ? lavaCandidateCount(criteria) : 1));
        if (criteria.village()) {
            command.add("--village");
        }
        if (criteria.lavaPool()) {
            command.add("--lava-pool");
        }
        if (criteria.ruinedPortal()) {
            command.add("--ruined-portal");
        }
        if (criteria.ocean()) {
            command.add("--ocean");
        }
        if (criteria.goodNether()) {
            command.add("--good-nether");
        }
        return command;
    }

    private int lavaCandidateCount(SeedSearchCriteria criteria) {
        int timeoutScaled = Math.max(4, criteria.timeoutSeconds() / 30);
        return Math.min(this.config.lavaValidationMaxCandidates(), timeoutScaled);
    }

    private record RunningJob(CompletableFuture<SeedSearchResult> future, AtomicReference<Process> process) {
        RunningJob(CompletableFuture<SeedSearchResult> future) {
            this(future, new AtomicReference<>());
        }

        void cancel() {
            this.future.cancel(true);
            Process process = this.process.get();
            if (process != null && process.isAlive()) {
                process.destroyForcibly();
            }
        }
    }
}
