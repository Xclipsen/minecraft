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
import java.util.Map;
import java.util.OptionalLong;
import java.util.Properties;
import org.bukkit.Difficulty;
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
        assertEquals("true", properties.getProperty("white-list"));
        assertEquals("true", properties.getProperty("enforce-whitelist"));
    }

    @Test
    void removesTemplateLevelSeedForRandomSeedCreates() throws Exception {
        InstanceCreateOptions options = new InstanceCreateOptions(Difficulty.NORMAL, List.of(), Map.of(), OptionalLong.empty(), null, null);

        Properties properties = load(FileChallengeServerController.serverPropertiesWithOptions("server-ip=127.0.0.1\nlevel-seed=old\n", options));

        assertFalse(properties.containsKey("level-seed"));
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
    void enforcesAggregateHeapBudget() throws Exception {
        FileChallengeServerController.ensureHeapCapacity("pvp", 8_192L, 2_048, 10_240);

        ControllerException exception = assertThrows(
            ControllerException.class,
            () -> FileChallengeServerController.ensureHeapCapacity("challenge", 10_240L, 2_048, 10_240)
        );
        assertTrue(exception.getMessage().contains("running instance heap 10240 MiB"));
        assertTrue(exception.getMessage().contains("requested 2048 MiB"));
    }

    private static Properties load(String text) throws Exception {
        Properties properties = new Properties();
        properties.load(new StringReader(text));
        return properties;
    }
}
