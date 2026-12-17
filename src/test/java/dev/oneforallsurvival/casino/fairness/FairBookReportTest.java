package dev.oneforallsurvival.casino.fairness;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** La trace des réglages, le calcul du score et le rapport (features 122 et 123). */
class FairBookReportTest {

    private static final long DAY = 24L * 3600L * 1000L;
    private static final RigSetting HOUSE = new RigSetting(RigSetting.Mode.HOUSE, RigSetting.Strength.STRONG, null, "");

    @Test
    void theScoreOfAFairCoinHasMeanZeroAndKnownVariance() {
        long[] values = {0L, 2L};
        long[] weights = {1L, 1L};
        FairMath.Score lost = FairMath.score(values, weights, 0L);
        FairMath.Score won = FairMath.score(values, weights, 2L);
        assertEquals(-0.25D, lost.dev(), 1.0E-9D);
        assertEquals(0.25D, won.dev(), 1.0E-9D);
        assertEquals(1.0D / 16.0D, won.var(), 1.0E-9D);
        assertEquals(0.0D, FairMath.score(values, weights, 7L).var(), 1.0E-9D);
    }

    @Test
    void theVerdictNeedsEnoughRoundsAndBothSidesCount() {
        assertEquals(FairMath.Verdict.TOO_FEW, FairMath.verdict(new FairMath.Score(10.0D, 1.0D), 29));
        assertEquals(FairMath.Verdict.NORMAL, FairMath.verdict(new FairMath.Score(3.0D, 1.0D), 30));
        assertEquals(FairMath.Verdict.SUSPECT, FairMath.verdict(new FairMath.Score(-4.0D, 1.0D), 30));
        assertEquals(FairMath.Verdict.ABNORMAL, FairMath.verdict(new FairMath.Score(-9.0D, 1.0D), 30));
    }

    @Test
    void theTraceStaysWhenTheSettingIsPutBackAndSurvivesTheSave() {
        FairBook book = new FairBook("Lagon", CasinoGame.ROULETTE);
        UUID manager = UUID.randomUUID();
        assertTrue(book.change(HOUSE, DAY, manager, "Maelle", "", false));
        assertFalse(book.change(HOUSE, DAY + 1, manager, "Maelle", "", false));
        assertTrue(book.change(RigSetting.NORMAL, DAY + 2, manager, "Maelle", "", false));
        book.add(new FairBook.Played(DAY, 10L, 20L, 9.7D, 0.2D, 0.08D,
                List.of(new FairBook.Part(manager, "", 10L, 20L, 0.2D, 0.08D))));
        FairBook back = FairBook.fromTag(book.toTag());
        assertEquals(book.changes(), back.changes());
        assertEquals(book.rounds(), back.rounds());
        assertFalse(back.setting().rigged());
    }

    @Test
    void aRecentTraceCannotBePushedOutByMoreChanges() {
        FairBook book = new FairBook("Lagon", CasinoGame.SLOTS);
        for (int i = 0; i < FairBook.MAX_CHANGES; i++) {
            assertTrue(book.change(i % 2 == 0 ? HOUSE : RigSetting.NORMAL, DAY + i, null, "Maelle", "", false));
        }
        assertFalse(book.change(HOUSE, DAY + FairBook.MAX_CHANGES, null, "Maelle", "", false));
        assertEquals(DAY, book.changes().get(0).time());
        assertTrue(book.change(HOUSE, DAY + FairBook.CHANGES_KEPT_MILLIS + 1L, null, "Maelle", "", false));
        assertEquals(FairBook.MAX_CHANGES, book.changes().size());
    }

    @Test
    void onlyTheLastFiveHundredRoundsAreKept() {
        FairBook book = new FairBook("Lagon", CasinoGame.DICE);
        for (int i = 0; i < FairBook.MAX_ROUNDS + 3; i++) {
            book.add(new FairBook.Played(i, 1L, 0L, 1.0D, 0.0D, 0.1D, List.of()));
        }
        assertEquals(FairBook.MAX_ROUNDS, book.rounds().size());
        assertEquals(3L, book.rounds().get(0).time());
    }

    @Test
    void theReportListsThirtyDaysNamesTheWinnerAndSurvivesTheSave() {
        FairBook book = new FairBook("Lagon", CasinoGame.ROULETTE);
        long now = 100L * DAY;
        book.change(HOUSE, now - 40L * DAY, null, "Ancien", "", false);
        book.change(RigSetting.NORMAL, now - 2L * DAY, null, "Maelle", "", false);
        book.change(HOUSE, now - DAY, null, "Maelle", "", false);
        UUID lucky = UUID.randomUUID();
        for (int i = 0; i < 40; i++) {
            book.add(new FairBook.Played(now, 10L, 20L, 9.7D, 0.3D, 0.08D,
                    List.of(new FairBook.Part(lucky, "Robin", 10L, 20L, 0.3D, 0.08D))));
        }
        FairBook gone = new FairBook("Lagon", CasinoGame.ROULETTE);
        gone.change(HOUSE, now - 3L * DAY, null, "Maelle", "", false);
        gone.retire(now - 3L * DAY + 1L);
        FairReport report = FairReport.of(book, List.of(gone), "1 2 3", now, "Robin");
        assertEquals("Maelle", report.setBy());
        assertEquals(now - DAY, report.setAt());
        assertEquals(4, report.history().size());
        assertEquals(2, report.history().stream().filter(FairReport.Line::removedGame).count());
        assertEquals(200.0D, report.returnPercent(), 1.0E-9D);
        assertEquals(97.0D, report.normalPercent(), 1.0E-9D);
        assertEquals(FairMath.Verdict.ABNORMAL, report.verdict());
        assertEquals(1, report.winners().size());
        assertEquals("Robin", report.winners().get(0).name());
        FairReport sealed = report.sealed("2026-7");
        assertEquals(sealed, FairReport.fromTag(sealed.toTag()));
    }
}
