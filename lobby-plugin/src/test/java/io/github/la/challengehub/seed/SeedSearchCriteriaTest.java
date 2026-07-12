package io.github.la.challengehub.seed;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import org.junit.jupiter.api.Test;

final class SeedSearchCriteriaTest {
    @Test
    void clampsTimeoutAndRadiiToConfigLimits() {
        SeedFinderConfig config = new SeedFinderConfig(
            true,
            "1.21",
            1,
            120,
            300,
            384,
            50,
            512,
            256,
            512,
            true,
            10,
            20,
            Path.of("seedfinder"),
            Path.of("validator.jar")
        );
        SeedSearchCriteria criteria = new SeedSearchCriteria(true, true, true, true, true, 9999, 9999, 9999, 9999, 9999, 9999)
            .clamped(config);

        assertEquals(384, criteria.spawnRadius());
        assertEquals(50, criteria.villageRadius());
        assertEquals(512, criteria.structureRadius());
        assertEquals(256, criteria.lavaRadius());
        assertEquals(512, criteria.netherRadius());
        assertEquals(300, criteria.timeoutSeconds());
    }

    @Test
    void serializesCriteriaForInstanceMetadata() {
        SeedSearchCriteria criteria = new SeedSearchCriteria(true, false, true, false, true, 384, 50, 512, 256, 512, 120);

        String metadata = criteria.toMetadataString();

        assertTrue(metadata.contains("village=true"));
        assertTrue(metadata.contains("villageRadius=50"));
        assertTrue(metadata.contains("lavaPool=false"));
        assertTrue(metadata.contains("ruinedPortal=true"));
        assertTrue(metadata.contains("goodNether=true"));
        assertTrue(metadata.contains("timeoutSeconds=120"));
    }
}
