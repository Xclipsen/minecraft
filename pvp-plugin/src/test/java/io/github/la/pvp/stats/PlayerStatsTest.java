package io.github.la.pvp.stats;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.la.pvp.bot.BotDifficulty;
import org.junit.jupiter.api.Test;

final class PlayerStatsTest {
    @Test
    void keepsTrainingResultsSeparateFromCompetitiveRecord() {
        PlayerStats stats = new PlayerStats("Player");

        stats.recordTraining("crystal", BotDifficulty.HARD, true);
        stats.recordTraining("crystal", BotDifficulty.HARD, false);
        stats.recordTraining("mace", BotDifficulty.EASY, true);

        assertEquals(0, stats.wins());
        assertEquals(0, stats.losses());
        assertEquals(2, stats.trainingWins());
        assertEquals(1, stats.trainingLosses());
        assertEquals(1, stats.trainingRecord("crystal", BotDifficulty.HARD).wins());
        assertEquals(1, stats.trainingRecord("crystal", BotDifficulty.HARD).losses());
        assertEquals(1, stats.trainingRecord("mace", BotDifficulty.EASY).wins());
        assertEquals(0, stats.trainingRecord("mace", BotDifficulty.EASY).losses());
    }

    @Test
    void restoresPersistedTrainingRecordKeys() {
        PlayerStats stats = new PlayerStats("Player");

        stats.trainingWins(7);
        stats.trainingLosses(3);
        stats.trainingRecord("bow_crossbow.normal", 4, 2);

        assertEquals(7, stats.trainingWins());
        assertEquals(3, stats.trainingLosses());
        assertEquals(4, stats.trainingRecord("bow_crossbow", BotDifficulty.NORMAL).wins());
        assertEquals(2, stats.trainingRecord("bow_crossbow", BotDifficulty.NORMAL).losses());
    }

    @Test
    void tracksCompetitiveResultsPerKitAndInGlobalTotals() {
        PlayerStats stats = new PlayerStats("Player");

        stats.recordWin("crystal", true);
        stats.recordLoss("crystal", false);
        stats.recordWin("uhc", false);

        assertEquals(2, stats.wins());
        assertEquals(1, stats.losses());
        assertEquals(1, stats.kills());
        assertEquals(0, stats.deaths());
        assertEquals(new PlayerStats.CompetitiveRecord(1, 1), stats.competitiveRecord("CRYSTAL"));
        assertEquals(new PlayerStats.CompetitiveRecord(1, 0), stats.competitiveRecord("uhc"));
    }

    @Test
    void keepsTrainingAndCompetitiveKitRecordsSeparate() {
        PlayerStats stats = new PlayerStats("Player");

        stats.recordTraining("mace", BotDifficulty.HARD, true);
        stats.recordWin("mace", false);

        assertEquals(new PlayerStats.CompetitiveRecord(1, 0), stats.competitiveRecord("mace"));
        assertEquals(1, stats.trainingRecord("mace", BotDifficulty.HARD).wins());
    }

    @Test
    void missingCompetitiveRecordDoesNotMutatePersistedRecords() {
        PlayerStats stats = new PlayerStats("Player");

        assertEquals(new PlayerStats.CompetitiveRecord(0, 0), stats.competitiveRecord("smp_op"));
        assertTrue(stats.competitiveRecords().isEmpty());
    }

    @Test
    void restoresCompetitiveRecordsBeforeFurtherUpdates() {
        PlayerStats stats = new PlayerStats("Player");

        stats.competitiveRecord("bow_crossbow", 4, 2);
        stats.recordLoss("bow_crossbow", true);

        assertEquals(new PlayerStats.CompetitiveRecord(4, 3), stats.competitiveRecord("bow_crossbow"));
        assertEquals(1, stats.losses());
        assertEquals(1, stats.deaths());
    }
}
