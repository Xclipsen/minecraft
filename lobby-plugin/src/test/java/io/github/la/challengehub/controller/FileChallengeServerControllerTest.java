package io.github.la.challengehub.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import io.github.la.challengehub.seed.SeedFeatureMatch;
import io.github.la.challengehub.seed.SeedSearchCriteria;
import io.github.la.challengehub.seed.SeedSearchResult;
import java.io.StringReader;
import java.util.List;
import java.util.Map;
import java.util.OptionalLong;
import java.util.Properties;
import org.bukkit.Difficulty;
import org.junit.jupiter.api.Test;

final class FileChallengeServerControllerTest {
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

    private static Properties load(String text) throws Exception {
        Properties properties = new Properties();
        properties.load(new StringReader(text));
        return properties;
    }
}
