package io.github.la.challengehub.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.la.challengehub.seed.SeedFeatureMatch;
import io.github.la.challengehub.seed.SeedSearchCriteria;
import io.github.la.challengehub.seed.SeedSearchResult;
import java.io.StringReader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.ArrayList;
import java.util.Map;
import java.util.OptionalLong;
import java.util.Properties;
import java.util.UUID;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;
import java.util.zip.GZIPOutputStream;
import org.bukkit.Difficulty;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

final class FileChallengeServerControllerTest {
    @TempDir
    Path tempDir;

    @Test
    void writesLevelSeedIntoServerPropertiesWhenPresent() throws Exception {
        SeedSearchCriteria criteria = new SeedSearchCriteria(true, false, true, false, false, 384, 50, 512, 256, 512, 120);
        SeedSearchResult result = new SeedSearchResult(
            123456789L,
            200,
            true,
            List.of(new SeedFeatureMatch("village", "overworld", 10, 64, 20, 30.0D, true)),
            50L,
            "cubiomes"
        );
        InstanceCreateOptions options = new InstanceCreateOptions(Difficulty.HARD, List.of(), Map.of())
            .withSeed(criteria, result);

        Properties properties = load(FileChallengeServerController.serverPropertiesWithOptions("server-ip=127.0.0.1\nlevel-seed=old\n", options));

        assertEquals("123456789", properties.getProperty("level-seed"));
        assertEquals("hard", properties.getProperty("difficulty"));
        assertEquals("false", properties.getProperty("white-list"));
        assertEquals("false", properties.getProperty("enforce-whitelist"));
    }

    @Test
    void removesTemplateLevelSeedForRandomSeedCreates() throws Exception {
        InstanceCreateOptions options = InstanceCreateOptions.defaults();

        Properties properties = load(FileChallengeServerController.serverPropertiesWithOptions("server-ip=127.0.0.1\nlevel-seed=old\n", options));

        assertFalse(properties.containsKey("level-seed"));
    }

    @Test
    void persistsIndependentNetherAndArtificialLavaSetup() throws Exception {
        FileChallengeServerController controller = controllerWithCatalog();
        SeedSearchCriteria criteria = new SeedSearchCriteria(false, true, false, false, true, 384, 50, 512, 256, 512, 120);
        SeedSearchResult result = new SeedSearchResult(
            123456789L,
            OptionalLong.of(987654321L),
            400,
            true,
            List.of(
                new SeedFeatureMatch("spawn", "overworld", 10, 64, 20, 0.0D, false),
                new SeedFeatureMatch("artificial_lava", "overworld", 10, 64, 20, 0.0D, true),
                new SeedFeatureMatch("fortress", "nether", 40, 64, -80, 90.0D, true),
                new SeedFeatureMatch("bastion", "nether", -30, 64, 70, 80.0D, true)
            ),
            25L,
            "cubiomes-mcsr"
        );

        InstanceDescriptor descriptor = controller.createInstance(
            "paper",
            List.of(),
            UUID.randomUUID(),
            "SeedOwner",
            "MCSR Run",
            InstanceCreateOptions.defaults().withSeed(criteria, result)
        );

        Properties metadata = load(descriptor.path().resolve("instance.properties"));
        YamlConfiguration config = YamlConfiguration.loadConfiguration(
            descriptor.path().resolve("plugins/LaChallengePlugin/config.yml").toFile()
        );
        assertEquals("123456789", metadata.getProperty("levelSeed"));
        assertEquals("987654321", metadata.getProperty("netherSeed"));
        assertTrue(config.getBoolean("mcsr-seed.enabled"));
        assertTrue(config.getBoolean("mcsr-seed.nether.enabled"));
        assertEquals(987654321L, config.getLong("mcsr-seed.nether.seed"));
        assertTrue(config.getBoolean("mcsr-seed.artificial-lava.enabled"));
        assertEquals(10, config.getInt("mcsr-seed.artificial-lava.anchor-x"));
        assertEquals(20, config.getInt("mcsr-seed.artificial-lava.anchor-z"));
        assertEquals(3, config.getInt("mcsr-seed.artificial-lava.pool-count"));
    }

    @Test
    void challengeCreationForcesChallengeCore() throws Exception {
        FileChallengeServerController controller = controllerWithCatalog();

        InstanceDescriptor descriptor = controller.createInstance(
            "paper",
            List.of("modifier"),
            UUID.randomUUID(),
            "ChallengeOwner",
            "Challenge Run",
            InstanceCreateOptions.defaults()
        );

        assertEquals(ChallengeServerController.CHALLENGE_TYPE_ID, descriptor.type());
        assertEquals(List.of("la-challenge.jar", "modifier.jar", "template-extra.jar"), pluginJars(descriptor.path()));
        assertTrue(Files.readString(descriptor.path().resolve("ops.json")).contains("\"level\": 4"));
        assertTrue(Files.isRegularFile(descriptor.path().resolve("plugins/LaChallengePlugin/config.yml")));
    }

    @Test
    void addsPlayerToExistingWhitelist() throws Exception {
        FileChallengeServerController controller = controllerWithCatalog();
        UUID ownerUuid = UUID.randomUUID();
        UUID guestUuid = UUID.randomUUID();
        InstanceDescriptor descriptor = controller.createInstance(
            "paper",
            List.of(),
            ownerUuid,
            "ChallengeOwner",
            "Whitelist Run",
            InstanceCreateOptions.defaults()
        );

        controller.addWhitelistEntry(descriptor.id(), guestUuid, "GuestPlayer");

        String whitelist = Files.readString(descriptor.path().resolve("whitelist.json"));
        assertTrue(whitelist.contains(ownerUuid.toString()));
        assertTrue(whitelist.contains(guestUuid.toString()));
        assertTrue(whitelist.contains("GuestPlayer"));
    }

    @Test
    void listsAndRemovesWhitelistMembersButNeverTheOwner() throws Exception {
        FileChallengeServerController controller = controllerWithCatalog();
        UUID ownerUuid = UUID.randomUUID();
        UUID guestUuid = UUID.randomUUID();
        InstanceDescriptor descriptor = controller.createInstance(
            "paper", List.of(), ownerUuid, "ChallengeOwner", "Access Run", InstanceCreateOptions.defaults()
        );
        controller.addWhitelistEntry(descriptor.id(), guestUuid, "GuestPlayer");

        assertTrue(controller.canAccess(descriptor.id(), ownerUuid));
        assertTrue(controller.canAccess(descriptor.id(), guestUuid));
        assertEquals(List.of(ownerUuid, guestUuid), controller.listWhitelistEntries(descriptor.id()).stream().map(WhitelistEntry::uuid).toList());

        controller.removeWhitelistEntry(descriptor.id(), guestUuid);
        assertFalse(controller.canAccess(descriptor.id(), guestUuid));
        assertThrows(ControllerException.class, () -> controller.removeWhitelistEntry(descriptor.id(), ownerUuid));
        assertTrue(controller.canAccess(descriptor.id(), ownerUuid));
    }

    @Test
    void failsClosedForMalformedWhitelistData() throws Exception {
        FileChallengeServerController controller = controllerWithCatalog();
        InstanceDescriptor descriptor = controller.createInstance(
            "paper", List.of(), UUID.randomUUID(), "ChallengeOwner", "Broken Access", InstanceCreateOptions.defaults()
        );
        Files.writeString(descriptor.path().resolve("whitelist.json"), "[{\"uuid\":\"broken\"}]");

        assertThrows(ControllerException.class, () -> controller.listWhitelistEntries(descriptor.id()));
    }

    @Test
    void createsProtectedNormalSurvivalWithAutomaticTimerAndNoOperator() throws Exception {
        FileChallengeServerController controller = controllerWithCatalog();
        UUID ownerUuid = UUID.randomUUID();

        InstanceDescriptor normal = controller.ensureNormalInstance(ownerUuid, "NormalOwner");
        Properties server = load(normal.path().resolve("server.properties"));
        YamlConfiguration config = YamlConfiguration.loadConfiguration(normal.path().resolve("plugins/LaChallengePlugin/config.yml").toFile());

        assertEquals(ChallengeServerController.NORMAL_TYPE_ID, normal.type());
        assertEquals("[]", Files.readString(normal.path().resolve("ops.json")).trim());
        assertTrue(controller.canAccess(normal.id(), ownerUuid));
        assertEquals("false", server.getProperty("white-list"));
        assertEquals("survival", server.getProperty("gamemode"));
        assertTrue(config.getBoolean("timer.running"));
        assertTrue(config.getBoolean("timer.display.show-day-count"));
        assertTrue(config.getBoolean("management.timer-read-only"));
        assertEquals(ownerUuid.toString(), config.getString("management.owner-uuid"));
        assertEquals("2", load(normal.path().resolve("instance.properties")).getProperty("accessVersion"));
        assertThrows(ControllerException.class, () -> controller.deleteInstance("normal"));
    }

    @Test
    void preservesPersistentWhitelistAcrossEnsureAndHardcoreReset() throws Exception {
        FileChallengeServerController controller = controllerWithCatalog();
        UUID hardcoreOwner = UUID.randomUUID();
        UUID hardcoreGuest = UUID.randomUUID();
        UUID pvpOwner = UUID.randomUUID();
        UUID pvpGuest = UUID.randomUUID();
        InstanceDescriptor hardcore = controller.ensureHardcoreInstance(hardcoreOwner, "HardcoreOwner");
        InstanceDescriptor pvp = controller.ensurePvpInstance(pvpOwner, "PvpOwner");
        controller.addWhitelistEntry(hardcore.id(), hardcoreGuest, "HardcoreGuest");
        controller.addWhitelistEntry(pvp.id(), pvpGuest, "PvpGuest");

        controller.resetHardcoreInstance();
        controller.ensurePvpInstance(UUID.randomUUID(), "DifferentCaller");

        assertTrue(controller.canAccess(hardcore.id(), hardcoreGuest));
        assertTrue(controller.canAccess(pvp.id(), pvpGuest));
        assertEquals("[]", Files.readString(hardcore.path().resolve("ops.json")).trim());
        assertEquals("[]", Files.readString(pvp.path().resolve("ops.json")).trim());
        assertEquals("2", load(hardcore.path().resolve("instance.properties")).getProperty("accessVersion"));
        assertEquals("2", load(pvp.path().resolve("instance.properties")).getProperty("accessVersion"));
    }

    @Test
    void refreshesChallengeCoreForStoredDynamicType() throws Exception {
        FileChallengeServerController controller = controllerWithCatalog();
        InstanceDescriptor challenge = controller.createInstance(
            "paper",
            List.of("modifier"),
            UUID.randomUUID(),
            "ChallengeOwner",
            "Challenge Refresh",
            InstanceCreateOptions.defaults()
        );
        controller.refreshInstancePlugins(challenge.path(), load(challenge.path().resolve("instance.properties")));

        assertEquals(List.of("la-challenge.jar", "modifier.jar", "template-extra.jar"), pluginJars(challenge.path()));
        assertFalse(Files.exists(challenge.path().resolve("plugins/lod-server-support.jar")));
        assertFalse(Files.exists(challenge.path().resolve("plugins/chunky.jar")));
    }

    @Test
    void installsLodServerSupportOnlyForHardcore() throws Exception {
        FileChallengeServerController controller = controllerWithCatalog();

        InstanceDescriptor hardcore = controller.ensureHardcoreInstance(UUID.randomUUID(), "HardcoreOwner");
        InstanceDescriptor challenge = controller.createInstance(
            "paper",
            List.of(),
            UUID.randomUUID(),
            "ChallengeOwner",
            "Regular Run",
            InstanceCreateOptions.defaults()
        );
        InstanceDescriptor pvp = controller.ensurePvpInstance(UUID.randomUUID(), "PvpOwner");
        UUID hardcoreGuest = UUID.randomUUID();
        controller.addWhitelistEntry(hardcore.id(), hardcoreGuest, "HardcoreGuest");
        controller.refreshInstancePlugins(hardcore.path(), load(hardcore.path().resolve("instance.properties")));

        assertTrue(Files.isRegularFile(hardcore.path().resolve("plugins/lod-server-support.jar")));
        assertEquals("lod-runtime", Files.readString(hardcore.path().resolve("plugins/lod-server-support.jar")));
        assertEquals("chunky-runtime", Files.readString(hardcore.path().resolve("plugins/chunky.jar")));
        assertEquals("xp-clumps-runtime", Files.readString(hardcore.path().resolve("plugins/pvp-clumps.jar")));
        assertTrue(Files.size(hardcore.path().resolve("plugins/hardcore.jar")) > 0L);
        assertFalse(Files.exists(hardcore.path().resolve("plugins/la-challenge.jar")));
        assertTrue(Files.readString(hardcore.path().resolve("plugins/Chunky/config.yml")).contains("continue-on-restart: true"));
        String permissions = Files.readString(hardcore.path().resolve("permissions.yml"));
        assertTrue(permissions.contains("chunky.chunky: true"));
        Properties hardcoreProperties = load(hardcore.path().resolve("server.properties"));
        assertEquals("0", hardcoreProperties.getProperty("pause-when-empty-seconds"));
        assertEquals("32", hardcoreProperties.getProperty("view-distance"));
        assertEquals("12", hardcoreProperties.getProperty("simulation-distance"));
        YamlConfiguration paperConfig = YamlConfiguration.loadConfiguration(
            hardcore.path().resolve("config/paper-global.yml").toFile()
        );
        assertFalse(paperConfig.getBoolean("unsupported-settings.update-equipment-on-player-actions", true));
        YamlConfiguration netherConfig = YamlConfiguration.loadConfiguration(
            hardcore.path().resolve("world/dimensions/minecraft/the_nether/paper-world.yml").toFile()
        );
        assertEquals(70, netherConfig.getInt("entities.spawning.spawn-limits.monster"));
        assertEquals("[]", Files.readString(hardcore.path().resolve("ops.json")).trim());
        assertTrue(Files.readString(hardcore.path().resolve("whitelist.json")).contains(hardcoreGuest.toString()));
        assertFalse(Files.exists(challenge.path().resolve("plugins/lod-server-support.jar")));
        assertFalse(Files.exists(challenge.path().resolve("plugins/chunky.jar")));
        assertFalse(Files.exists(challenge.path().resolve("plugins/pvp-clumps.jar")));
        assertFalse(Files.exists(pvp.path().resolve("plugins/lod-server-support.jar")));
        assertFalse(Files.exists(pvp.path().resolve("plugins/chunky.jar")));
        assertFalse(Files.exists(pvp.path().resolve("plugins/pvp-clumps.jar")));
    }

    @Test
    void rejectsMissingHardcoreLodRuntimeJar() throws Exception {
        Path source = Files.createDirectories(this.tempDir.resolve("hardcore-jars"));
        Path target = this.tempDir.resolve("instance/plugins");
        Files.writeString(source.resolve("hardcore.jar"), "hardcore-runtime");
        Files.writeString(source.resolve("chunky.jar"), "chunky-runtime");
        Files.writeString(source.resolve("pvp-clumps.jar"), "xp-clumps-runtime");

        ControllerException exception = assertThrows(
            ControllerException.class,
            () -> FileChallengeServerController.copyHardcoreRuntimePlugins(source, target)
        );

        assertTrue(exception.getMessage().contains(source.resolve("lod-server-support.jar").toString()));
        assertTrue(exception.getMessage().contains("Supply it separately"));
        assertFalse(Files.exists(target.resolve("lod-server-support.jar")));
        assertFalse(Files.exists(target.resolve("chunky.jar")));
    }

    @Test
    void rejectsMissingHardcoreXpClumpsRuntimeJar() throws Exception {
        Path source = Files.createDirectories(this.tempDir.resolve("hardcore-jars"));
        Path target = this.tempDir.resolve("instance/plugins");
        Files.writeString(source.resolve("hardcore.jar"), "hardcore-runtime");
        Files.writeString(source.resolve("lod-server-support.jar"), "lod-runtime");
        Files.writeString(source.resolve("chunky.jar"), "chunky-runtime");

        ControllerException exception = assertThrows(
            ControllerException.class,
            () -> FileChallengeServerController.copyHardcoreRuntimePlugins(source, target)
        );

        assertTrue(exception.getMessage().contains(source.resolve("pvp-clumps.jar").toString()));
        assertTrue(exception.getMessage().contains("Supply it separately"));
        assertFalse(Files.exists(target.resolve("pvp-clumps.jar")));
    }

    @Test
    void migratesExistingHardcoreDataDirectoryWithoutResettingTimer() throws Exception {
        FileChallengeServerController controller = controllerWithCatalog();
        InstanceDescriptor hardcore = controller.ensureHardcoreInstance(UUID.randomUUID(), "HardcoreOwner");
        Path current = hardcore.path().resolve("plugins/Hardcore");
        Path legacy = hardcore.path().resolve("plugins/LaChallengePlugin");
        Files.move(current, legacy);
        Path config = legacy.resolve("config.yml");
        YamlConfiguration saved = YamlConfiguration.loadConfiguration(config.toFile());
        saved.set("timer.elapsed-seconds", 12_345L);
        saved.save(config.toFile());

        controller.refreshInstancePlugins(hardcore.path(), load(hardcore.path().resolve("instance.properties")));

        assertFalse(Files.exists(legacy));
        YamlConfiguration migrated = YamlConfiguration.loadConfiguration(current.resolve("config.yml").toFile());
        assertEquals(12_345L, migrated.getLong("timer.elapsed-seconds"));
    }

    @Test
    void rejectsReservedFixedInstanceIdsAfterSanitizingNames() throws Exception {
        FileChallengeServerController controller = controllerWithCatalog();

        ControllerException hardcore = assertThrows(
            ControllerException.class,
            () -> controller.createInstance("paper", List.of(), UUID.randomUUID(), "Owner", "Hardcore", InstanceCreateOptions.defaults())
        );
        ControllerException pvp = assertThrows(
            ControllerException.class,
            () -> controller.createInstance("paper", List.of(), UUID.randomUUID(), "Owner", "PVP!!", InstanceCreateOptions.defaults())
        );
        ControllerException normal = assertThrows(
            ControllerException.class,
            () -> controller.createInstance("paper", List.of(), UUID.randomUUID(), "Owner", "Normal", InstanceCreateOptions.defaults())
        );

        assertTrue(hardcore.getMessage().contains("Reserved instance ID: hardcore"));
        assertTrue(pvp.getMessage().contains("Reserved instance ID: pvp"));
        assertTrue(normal.getMessage().contains("Reserved instance ID: normal"));
        assertFalse(Files.exists(this.tempDir.resolve("instances/hardcore")));
        assertFalse(Files.exists(this.tempDir.resolve("instances/pvp")));
    }

    @Test
    void protectedFixedInstancesCannotBeDeletedThroughSanitizedAliases() throws Exception {
        FileChallengeServerController controller = controllerWithCatalog();
        Path hardcore = Files.createDirectories(this.tempDir.resolve("instances/hardcore"));
        Path pvp = Files.createDirectories(this.tempDir.resolve("instances/pvp"));
        Path normal = Files.createDirectories(this.tempDir.resolve("instances/normal"));

        assertThrows(ControllerException.class, () -> controller.deleteInstance("hardcore!!"));
        assertThrows(ControllerException.class, () -> controller.deleteInstance("pvp!!"));
        assertThrows(ControllerException.class, () -> controller.deleteInstance("normal!!"));

        assertTrue(Files.isDirectory(hardcore));
        assertTrue(Files.isDirectory(pvp));
        assertTrue(Files.isDirectory(normal));
    }

    @Test
    void copiesPvpPluginAndCitizensRuntimeJar() throws Exception {
        Path source = Files.createDirectories(this.tempDir.resolve("pvp-jars"));
        Path target = this.tempDir.resolve("instance/plugins");
        Files.writeString(source.resolve("la-pvp.jar"), "pvp");
        Files.writeString(source.resolve("citizens.jar"), "citizens");

        FileChallengeServerController.copyPvpRuntimePlugins(source, target);

        assertEquals("pvp", Files.readString(target.resolve("la-pvp.jar")));
        assertEquals("citizens", Files.readString(target.resolve("citizens.jar")));
    }

    @Test
    void rejectsMissingCitizensRuntimeJarBeforeCopyingPvpPlugin() throws Exception {
        Path source = Files.createDirectories(this.tempDir.resolve("pvp-jars"));
        Path target = this.tempDir.resolve("instance/plugins");
        Files.writeString(source.resolve("la-pvp.jar"), "pvp");

        ControllerException exception = assertThrows(
            ControllerException.class,
            () -> FileChallengeServerController.copyPvpRuntimePlugins(source, target)
        );

        assertTrue(exception.getMessage().contains(source.resolve("citizens.jar").toString()));
        assertTrue(exception.getMessage().contains("Supply it separately"));
        assertFalse(Files.exists(target.resolve("la-pvp.jar")));
    }

    @Test
    void selectsHeapProfileFromInstanceType() {
        Properties standard = new Properties();
        Properties pvp = new Properties();
        pvp.setProperty("type", "pvp");
        Properties hardcore = new Properties();
        hardcore.setProperty("type", "hardcore");

        assertEquals(FileChallengeServerController.HeapProfile.STANDARD, FileChallengeServerController.heapProfile(standard));
        assertEquals(FileChallengeServerController.HeapProfile.STANDARD, FileChallengeServerController.heapProfile(pvp));
        assertEquals(FileChallengeServerController.HeapProfile.HARDCORE, FileChallengeServerController.heapProfile(hardcore));
    }

    @Test
    void rendersHeapProfileInStartScript() {
        String standard = FileChallengeServerController.startScript("/usr/bin/java", FileChallengeServerController.HeapProfile.STANDARD);
        String hardcore = FileChallengeServerController.startScript("/usr/bin/java", FileChallengeServerController.HeapProfile.HARDCORE);

        assertTrue(standard.contains("-Xms512M -Xmx2G"));
        assertTrue(hardcore.contains("-Xms2G -Xmx8G"));
    }

    @Test
    void keepsDoneMarkerVisibleAfterLongRuntimeLogs() throws Exception {
        Path log = Files.createDirectories(this.tempDir.resolve("logs")).resolve("latest.log");
        Files.writeString(log, "Done (1.0s)!\n" + "runtime noise\n".repeat(10_000));

        assertTrue(FileChallengeServerController.hasDoneMarker(log, 0L));
    }

    @Test
    void findsDoneMarkerAfterVerboseStartupOutput() throws Exception {
        Path log = Files.createDirectories(this.tempDir.resolve("logs")).resolve("latest.log");
        Files.writeString(log, "startup noise\n".repeat(20_000) + "Done (18.0s)!\n");

        assertTrue(FileChallengeServerController.hasDoneMarker(log, 0L));
    }

    @Test
    void findsDoneMarkerAfterDailyLogRotation() throws Exception {
        Path logs = Files.createDirectories(this.tempDir.resolve("logs"));
        Path latest = logs.resolve("latest.log");
        Files.writeString(latest, "runtime noise\n");
        try (var output = new GZIPOutputStream(Files.newOutputStream(logs.resolve("2026-07-24-1.log.gz")))) {
            output.write("Starting server\nDone (12.410s)! For help, type help\n".getBytes(java.nio.charset.StandardCharsets.UTF_8));
        }

        assertTrue(FileChallengeServerController.hasDoneMarker(latest, 0L));
    }

    @Test
    void enforcesAggregateHeapBudget() throws Exception {
        FileChallengeServerController.ensureHeapCapacity("pvp", 8_192L, 2_048, 10_240);

        ControllerException exception = assertThrows(
            ControllerException.class,
            () -> FileChallengeServerController.ensureHeapCapacity("challenge", 10_240L, 2_048, 10_240)
        );
        assertTrue(exception.getMessage().contains("running instance heap 10240 MiB"));
        assertTrue(exception.getMessage().contains("requested 2048 MiB"));
    }

    @Test
    void globalHardcoreTestingRequiresEnabledModeAndAllowedOwner() {
        UUID owner = UUID.randomUUID();
        Properties properties = new Properties();
        properties.setProperty("type", "hardcore");
        properties.setProperty("ownerUuid", owner.toString());
        YamlConfiguration config = new YamlConfiguration();
        config.set("testing.allowed-player-uuids", List.of(owner.toString()));
        assertFalse(FileChallengeServerController.isGlobalHardcoreTesting(config, properties));
        config.set("testing.enabled", true);
        assertTrue(FileChallengeServerController.isGlobalHardcoreTesting(config, properties));
        config.set("testing.allowed-player-uuids", List.of(UUID.randomUUID().toString()));
        assertFalse(FileChallengeServerController.isGlobalHardcoreTesting(config, properties));
        config.set("testing.allowed-player-uuids", List.of(owner.toString()));
        properties.setProperty("type", "pvp");
        assertFalse(FileChallengeServerController.isGlobalHardcoreTesting(config, properties));
    }

    @Test
    void preparesIsolatedHardcoreTestingCopy() throws Exception {
        FileChallengeServerController controller = controllerWithCatalog();
        UUID originalOwner = UUID.randomUUID();
        UUID operator = UUID.randomUUID();
        InstanceDescriptor hardcore = controller.ensureHardcoreInstance(originalOwner, "OriginalOwner");
        Files.createDirectories(hardcore.path().resolve("world/region"));
        Files.writeString(hardcore.path().resolve("world/region/r.0.0.mca"), "original-world");
        Files.writeString(hardcore.path().resolve("logs/latest.log"), "old log");

        Path testing = this.tempDir.resolve("instances/hardcore-testing");
        List<TestingCopyProgress> progress = new ArrayList<>();
        long totalBytes;
        try (var paths = Files.walk(hardcore.path())) {
            totalBytes = paths
                .filter(Files::isRegularFile)
                .filter(path -> !hardcore.path().relativize(path).startsWith("logs"))
                .mapToLong(path -> {
                    try {
                        return Files.size(path);
                    } catch (Exception exception) {
                        throw new RuntimeException(exception);
                    }
                })
                .sum();
        }
        controller.prepareHardcoreTestingCopy(
            hardcore.path(),
            testing,
            26009,
            operator,
            "Xclipsen",
            totalBytes,
            System.currentTimeMillis(),
            progress::add
        );

        Properties originalMetadata = load(hardcore.path().resolve("instance.properties"));
        Properties testingMetadata = load(testing.resolve("instance.properties"));
        Properties testingServer = load(testing.resolve("server.properties"));
        YamlConfiguration testingConfig = YamlConfiguration.loadConfiguration(testing.resolve("plugins/Hardcore/config.yml").toFile());
        assertEquals(ChallengeServerController.HARDCORE_INSTANCE_ID, originalMetadata.getProperty("id"));
        assertEquals(ChallengeServerController.HARDCORE_TESTING_INSTANCE_ID, testingMetadata.getProperty("id"));
        assertEquals("26009", testingMetadata.getProperty("port"));
        assertFalse(testingMetadata.containsKey("pid"));
        assertEquals("26009", testingServer.getProperty("server-port"));
        assertTrue(Files.readString(testing.resolve("ops.json")).contains(operator.toString()));
        assertFalse(Files.readString(testing.resolve("ops.json")).contains(originalOwner.toString()));
        assertTrue(Files.readString(testing.resolve("whitelist.json")).contains(operator.toString()));
        assertEquals("original-world", Files.readString(testing.resolve("world/region/r.0.0.mca")));
        assertTrue(testingConfig.getBoolean("testing.enabled"));
        assertEquals("fawe-runtime", Files.readString(testing.resolve("plugins/FastAsyncWorldEdit-Paper.jar")));
        assertTrue(Files.isDirectory(testing.resolve("logs")));
        try (var logs = Files.list(testing.resolve("logs"))) {
            assertEquals(0L, logs.count());
        }
        Files.writeString(testing.resolve("ops.json"), "[]\n");
        Files.delete(testing.resolve("plugins/FastAsyncWorldEdit-Paper.jar"));
        controller.refreshInstancePlugins(testing, testingMetadata);
        controller.refreshInstancePlugins(testing, testingMetadata);
        assertTrue(Files.readString(testing.resolve("ops.json")).contains(operator.toString()));
        assertFalse(Files.readString(testing.resolve("ops.json")).contains(originalOwner.toString()));
        assertTrue(YamlConfiguration.loadConfiguration(testing.resolve("plugins/Hardcore/config.yml").toFile()).getBoolean("testing.enabled"));
        assertEquals("fawe-runtime", Files.readString(testing.resolve("plugins/FastAsyncWorldEdit-Paper.jar")));
        assertEquals("[]\n", Files.readString(hardcore.path().resolve("ops.json")));
        assertFalse(Files.exists(hardcore.path().resolve("plugins/FastAsyncWorldEdit-Paper.jar")));
        assertFalse(progress.isEmpty());
        assertEquals(TestingCopyProgress.Phase.COPYING, progress.get(progress.size() - 1).phase());
        assertEquals(totalBytes, progress.get(progress.size() - 1).copiedBytes());
        assertThrows(ControllerException.class, () -> controller.startInstance(ChallengeServerController.HARDCORE_INSTANCE_ID));
        assertThrows(ControllerException.class, () -> controller.restartInstance(ChallengeServerController.HARDCORE_INSTANCE_ID));
        assertThrows(ControllerException.class, controller::resetHardcoreInstance);
    }

    @Test
    void rejectsSymlinksInHardcoreSnapshots() throws Exception {
        FileChallengeServerController controller = controllerWithCatalog();
        InstanceDescriptor hardcore = controller.ensureHardcoreInstance(UUID.randomUUID(), "Owner");
        Path external = Files.writeString(this.tempDir.resolve("external.dat"), "outside");
        Files.createSymbolicLink(hardcore.path().resolve("linked.dat"), external);

        ControllerException exception = assertThrows(
            ControllerException.class,
            () -> controller.prepareHardcoreTestingCopy(
                hardcore.path(),
                this.tempDir.resolve("instances/hardcore-testing"),
                26009,
                UUID.randomUUID(),
                "Xclipsen"
            )
        );

        assertTrue(exception.getMessage().contains("symbolic link"));
    }

    @Test
    void refusesBlankInstanceDeletionWithoutTouchingInstancesRoot() throws Exception {
        FileChallengeServerController controller = controllerWithCatalog();
        Path marker = Files.writeString(Files.createDirectories(this.tempDir.resolve("instances")).resolve("keep.txt"), "keep");

        assertThrows(ControllerException.class, () -> controller.deleteInstance("..."));

        assertTrue(Files.isRegularFile(marker));
    }

    private static Properties load(String text) throws Exception {
        Properties properties = new Properties();
        properties.load(new StringReader(text));
        return properties;
    }

    private static Properties load(Path path) throws Exception {
        Properties properties = new Properties();
        try (var input = Files.newInputStream(path)) {
            properties.load(input);
        }
        return properties;
    }

    private FileChallengeServerController controllerWithCatalog() throws Exception {
        Path templatePlugins = Files.createDirectories(this.tempDir.resolve("templates/paper/plugins"));
        Files.writeString(this.tempDir.resolve("templates/paper/server.properties.template"), """
            motd=Template {instance_id}
            server-ip={host}
            server-port={port}
            level-seed=template-seed
            """);
        Files.writeString(templatePlugins.resolve("la-challenge.jar"), "template challenge");
        Files.writeString(templatePlugins.resolve("template-extra.jar"), "template extra");
        Files.writeString(templatePlugins.resolve("lod-server-support.jar"), "leaked lod");
        Files.writeString(templatePlugins.resolve("chunky.jar"), "leaked chunky");
        Files.writeString(templatePlugins.resolve("pvp-clumps.jar"), "leaked clumps");
        Files.createDirectories(templatePlugins.resolve("LaChallengePlugin"));
        Files.writeString(templatePlugins.resolve("LaChallengePlugin/config.yml"), "stale: true\n");

        Path pluginJars = Files.createDirectories(this.tempDir.resolve("plugin-jars"));
        writeChallengeJar(pluginJars.resolve("la-challenge.jar"));
        Files.writeString(pluginJars.resolve("modifier.jar"), "modifier");
        Path hardcoreJars = Files.createDirectories(this.tempDir.resolve("hardcore-jars"));
        writeChallengeJar(hardcoreJars.resolve("hardcore.jar"));
        Files.writeString(hardcoreJars.resolve("lod-server-support.jar"), "lod-runtime");
        Files.writeString(hardcoreJars.resolve("chunky.jar"), "chunky-runtime");
        Files.writeString(hardcoreJars.resolve("pvp-clumps.jar"), "xp-clumps-runtime");
        Path pvpJars = Files.createDirectories(this.tempDir.resolve("pvp-jars"));
        Files.writeString(pvpJars.resolve("la-pvp.jar"), "pvp-runtime");
        Files.writeString(pvpJars.resolve("citizens.jar"), "citizens-runtime");
        Path lobbyPlugins = Files.createDirectories(this.tempDir.resolve("servers/lobby/plugins"));
        Files.writeString(lobbyPlugins.resolve("FastAsyncWorldEdit-Paper.jar"), "fawe-runtime");

        return new FileChallengeServerController(null, new NetworkLayout(this.tempDir, "127.0.0.7", 26000, 8, 10_240));
    }

    private static void writeChallengeJar(Path target) throws Exception {
        try (JarOutputStream output = new JarOutputStream(Files.newOutputStream(target))) {
            output.putNextEntry(new JarEntry("config.yml"));
            output.write("""
                commands: {}
                challenges:
                  random-effect:
                    enabled: true
                """.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            output.closeEntry();
        }
    }

    private static List<String> pluginJars(Path instance) throws Exception {
        try (var stream = Files.list(instance.resolve("plugins"))) {
            return stream
                .filter(Files::isRegularFile)
                .map(path -> path.getFileName().toString())
                .filter(name -> name.endsWith(".jar"))
                .sorted()
                .toList();
        }
    }
}
