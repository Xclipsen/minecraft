package io.github.la.challenge.seed;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import java.util.List;
import org.junit.jupiter.api.Test;

final class McsrSeedServiceTest {
    @Test
    void createsThreeDeterministicDistinctPoolTargetsAroundAnchor() {
        List<McsrSeedService.HorizontalPosition> first = McsrSeedService.poolTargets(100, -50, 12345L, 3);
        List<McsrSeedService.HorizontalPosition> second = McsrSeedService.poolTargets(100, -50, 12345L, 3);

        assertEquals(first, second);
        assertEquals(3, first.size());
        assertEquals(3, first.stream().distinct().count());
        assertNotEquals(first, McsrSeedService.poolTargets(100, -50, 12346L, 3));
    }
}
