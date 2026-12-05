package io.github.la.challengehub.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.la.challengehub.controller.InstanceMode;
import org.bukkit.Difficulty;
import org.junit.jupiter.api.Test;

final class CreatorDraftTest {
    @Test
    void staysInChallengeMode() {
        CreatorDraft draft = new CreatorDraft("Private Run");
        draft.toggleSeedFinder();
        draft.toggleChallenge("random-effect");
        draft.cycleDifficulty();

        assertEquals(InstanceMode.CHALLENGE, draft.mode());
        assertEquals(Difficulty.HARD, draft.difficulty());
        assertTrue(draft.seedFinderEnabled());

        draft.cycleMode();
        assertEquals(InstanceMode.CHALLENGE, draft.mode());
        assertEquals(Difficulty.HARD, draft.difficulty());
        assertTrue(draft.seedFinderEnabled());
        assertTrue(draft.isChallengeEnabled("random-effect"));
    }
}
