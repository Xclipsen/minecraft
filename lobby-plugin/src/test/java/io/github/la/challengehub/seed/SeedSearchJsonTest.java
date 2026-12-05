package io.github.la.challengehub.seed;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

final class SeedSearchJsonTest {
    @Test
    void parsesSeedfinderResultWithCandidates() {
        SeedSearchJson.ParsedSeedSearch parsed = SeedSearchJson.parseToolResult("""
            {"seed":123,"netherSeed":456,"score":180,"complete":true,"durationMillis":42,"source":"cubiomes-mcsr","matches":[{"feature":"village","dimension":"overworld","x":1,"y":64,"z":2,"distance":9.5,"required":true}],"candidates":[{"seed":123,"netherSeed":456,"score":180,"complete":true,"matches":[],"source":"cubiomes-mcsr"}]}
            """);

        assertEquals(123L, parsed.best().seed());
        assertEquals(180, parsed.best().score());
        assertEquals(456L, parsed.best().netherSeed().orElseThrow());
        assertEquals(1, parsed.best().matches().size());
        assertEquals("village", parsed.best().matches().getFirst().feature());
        assertEquals(1, parsed.candidates().size());
    }

    @Test
    void reportsTimeoutPayload() {
        SeedSearchJson.ParsedSeedSearch parsed = SeedSearchJson.parseToolResult("""
            {"timeout":true,"message":"No seed matched before timeout."}
            """);

        assertTrue(parsed.timeout());
        assertEquals("No seed matched before timeout.", parsed.message());
    }

    @Test
    void rejectsInvalidJson() {
        assertThrows(SeedSearchException.class, () -> SeedSearchJson.parseToolResult("{invalid"));
    }
}
