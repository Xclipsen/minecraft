package io.github.la.challengehub.seed;

import io.github.la.challengehub.controller.NetworkLayout;
import java.io.IOException;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.util.Comparator;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;
import org.bukkit.plugin.java.JavaPlugin;

final class LavaValidationService {
    private final JavaPlugin plugin;
    private final NetworkLayout layout;
    private final SeedFinderConfig config;

    LavaValidationService(JavaPlugin plugin, NetworkLayout layout, SeedFinderConfig config) {
        this.plugin = plugin;
        this.layout = layout;
        this.config = config;
    }

    SeedFeatureMatch validate(UUID ownerUuid, long seed, SeedSearchCriteria criteria) throws IOException, InterruptedException {
        if (!this.config.lavaValidationEnabled()) {
            throw new SeedSearchException("Lava validation is disabled in config.yml.");
        }
        Path serverJar = templateServerJar();
        Path eula = serverJar.getParent().resolve("eula.txt");
        if (!Files.isRegularFile(eula) || !Files.readString(eula).toLowerCase(Locale.ROOT).contains("eula=true")) {
            throw new SeedSearchException("Lava validation needs an accepted template EULA: " + eula);
        }
        if (!Files.isRegularFile(this.config.validatorPluginJar())) {
            throw new SeedSearchException("Lava validator unavailable. Run ./gradlew installLocalNetworkPlugins.");
        }

        Path validationRoot = this.layout.root().resolve("seed-validation").normalize();
        Path job = validationRoot.resolve((ownerUuid == null ? "console" : ownerUuid.toString()) + "-" + System.currentTimeMillis()).normalize();
        if (!job.startsWith(validationRoot)) {
            throw new SeedSearchException("Invalid lava validation path.");
        }
        Files.createDirectories(job.resolve("plugins"));
        Files.createDirectories(job.resolve("logs"));
        Files.copy(serverJar, job.resolve("server.jar"), StandardCopyOption.REPLACE_EXISTING);
        Files.copy(eula, job.resolve("eula.txt"), StandardCopyOption.REPLACE_EXISTING);
        Files.copy(this.config.validatorPluginJar(), job.resolve("plugins").resolve("la-seed-validator.jar"), StandardCopyOption.REPLACE_EXISTING);
        writeServerProperties(job, seed, freePort(), criteria);

        Path result = job.resolve("result.json");
        Path log = job.resolve("logs").resolve("latest.log");
        String javaBinary = Path.of(System.getProperty("java.home"), "bin", "java").toString();
        Process process = new ProcessBuilder(
            javaBinary,
            "-Xms256M",
            "-Xmx1536M",
            "-Dla.seedvalidator.output=" + result,
            "-Dla.seedvalidator.radius=" + criteria.lavaRadius(),
            "-Dla.seedvalidator.timeoutSeconds=" + this.config.lavaValidationTimeoutSeconds(),
            "-jar",
            "server.jar",
            "--nogui"
        )
            .directory(job.toFile())
            .redirectOutput(log.toFile())
            .redirectErrorStream(true)
            .start();

        long deadline = System.nanoTime() + Duration.ofSeconds(this.config.lavaValidationTimeoutSeconds()).toNanos();
        while (System.nanoTime() < deadline) {
            if (Files.isRegularFile(result)) {
                String json = Files.readString(result, StandardCharsets.UTF_8);
                stopProcess(process);
                return SeedSearchJson.parseLavaValidationResult(json);
            }
            if (!process.isAlive()) {
                break;
            }
            Thread.sleep(500L);
        }
        stopProcess(process);
        if (!Files.isRegularFile(result)) {
            this.plugin.getLogger().warning("Lava validation produced no result for seed " + seed + ". Log: " + log);
            return null;
        }
        return SeedSearchJson.parseLavaValidationResult(Files.readString(result, StandardCharsets.UTF_8));
    }

    private Path templateServerJar() throws IOException {
        Path preferred = this.layout.root().resolve("templates").resolve("challenge-paper-26.1.2").resolve("server.jar").normalize();
        if (Files.isRegularFile(preferred)) {
            return preferred;
        }
        Path templates = this.layout.root().resolve("templates").normalize();
        if (!Files.isDirectory(templates)) {
            throw new SeedSearchException("No templates directory exists for lava validation.");
        }
        try (Stream<Path> stream = Files.walk(templates, 2)) {
            Optional<Path> serverJar = stream
                .filter(path -> Files.isRegularFile(path) && path.getFileName().toString().equals("server.jar"))
                .sorted(Comparator.comparing(Path::toString))
                .findFirst();
            return serverJar.orElseThrow(() -> new SeedSearchException("No template server.jar exists for lava validation."));
        }
    }

    private void writeServerProperties(Path job, long seed, int port, SeedSearchCriteria criteria) throws IOException {
        Files.writeString(job.resolve("server.properties"), """
            server-ip=%s
            server-port=%d
            online-mode=false
            enforce-secure-profile=false
            level-seed=%d
            level-name=world
            gamemode=spectator
            difficulty=normal
            generate-structures=true
            max-tick-time=-1
            spawn-protection=0
            view-distance=8
            simulation-distance=4
            max-players=1
            motd=Seed validation
            """.formatted(this.layout.host(), port, seed));
        Files.writeString(job.resolve("validator.properties"), "lavaRadius=" + criteria.lavaRadius() + "\n");
    }

    private static int freePort() throws IOException {
        try (ServerSocket socket = new ServerSocket(0, 0, InetAddress.getByName("127.0.0.1"))) {
            return socket.getLocalPort();
        }
    }

    private static void stopProcess(Process process) throws InterruptedException {
        if (!process.isAlive()) {
            return;
        }
        process.destroy();
        if (!process.waitFor(10, TimeUnit.SECONDS)) {
            process.destroyForcibly();
            process.waitFor(5, TimeUnit.SECONDS);
        }
    }
}
