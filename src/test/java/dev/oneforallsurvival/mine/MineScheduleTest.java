package dev.oneforallsurvival.mine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import org.junit.jupiter.api.Test;

class MineScheduleTest {

    private static final ZoneId PARIS = ZoneId.of("Europe/Paris");

    private static Instant at(int month, int day, int hour, int minute) {
        return ZonedDateTime.of(2026, month, day, hour, minute, 0, 0, PARIS).toInstant();
    }

    @Test
    void beforeTheHourTheLastBoundaryIsYesterday() {
        assertEquals(at(12, 19, 4, 0), MineSchedule.lastBoundary(at(12, 20, 3, 59), PARIS, 4, 24));
        assertEquals(at(12, 20, 4, 0), MineSchedule.nextBoundary(at(12, 20, 3, 59), PARIS, 4, 24));
    }

    @Test
    void afterTheHourTheLastBoundaryIsToday() {
        assertEquals(at(12, 20, 4, 0), MineSchedule.lastBoundary(at(12, 20, 4, 0), PARIS, 4, 24));
        assertEquals(at(12, 21, 4, 0), MineSchedule.nextBoundary(at(12, 20, 4, 0), PARIS, 4, 24));
        assertEquals(at(12, 20, 4, 0), MineSchedule.lastBoundary(at(12, 20, 23, 0), PARIS, 4, 24));
    }

    @Test
    void aMineResetBeforeTheBoundaryIsStaleAfterIt() {
        Instant now = at(12, 20, 9, 0);
        assertTrue(MineSchedule.isStale(at(12, 20, 3, 59).toEpochMilli(), now, PARIS, 4, 24));
        assertFalse(MineSchedule.isStale(at(12, 20, 4, 0).toEpochMilli(), now, PARIS, 4, 24));
        assertFalse(MineSchedule.isStale(at(12, 20, 8, 0).toEpochMilli(), now, PARIS, 4, 24));
    }

    @Test
    void aServerOffAcrossTheHourFindsTheMineStale() {
        long lastReset = at(12, 19, 5, 0).toEpochMilli();
        assertFalse(MineSchedule.isStale(lastReset, at(12, 20, 3, 0), PARIS, 4, 24));
        assertTrue(MineSchedule.isStale(lastReset, at(12, 20, 4, 1), PARIS, 4, 24));
        assertTrue(MineSchedule.isStale(lastReset, at(12, 23, 12, 0), PARIS, 4, 24));
    }

    @Test
    void theHourStaysFixedAcrossTheDaylightSavingChange() {
        // Passage à l'heure d'hiver : 25 octobre 2026.
        Instant now = at(10, 25, 12, 0);
        ZonedDateTime last = MineSchedule.lastBoundary(now, PARIS, 4, 24).atZone(PARIS);
        assertEquals(4, last.getHour());
        assertEquals(25, last.getDayOfMonth());
        ZonedDateTime next = MineSchedule.nextBoundary(now, PARIS, 4, 24).atZone(PARIS);
        assertEquals(4, next.getHour());
        assertEquals(26, next.getDayOfMonth());
    }

    @Test
    void shorterIntervalsStepFromTheFixedHour() {
        assertEquals(at(12, 20, 4, 0), MineSchedule.lastBoundary(at(12, 20, 9, 0), PARIS, 4, 12));
        assertEquals(at(12, 20, 16, 0), MineSchedule.lastBoundary(at(12, 20, 17, 0), PARIS, 4, 12));
        assertEquals(at(12, 21, 4, 0), MineSchedule.nextBoundary(at(12, 20, 17, 0), PARIS, 4, 12));
    }

    @Test
    void everyOtherDayIsAlignedOnTheCalendar() {
        Instant a = MineSchedule.lastBoundary(at(12, 20, 12, 0), PARIS, 4, 48);
        Instant b = MineSchedule.lastBoundary(at(12, 21, 12, 0), PARIS, 4, 48);
        assertTrue(a.equals(b) || MineSchedule.nextBoundary(a, PARIS, 4, 48).equals(b));
        assertEquals(2, java.time.Duration.between(a, MineSchedule.nextBoundary(a, PARIS, 4, 48)).toDays());
    }

    @Test
    void warningsComeOnceEachInOrder() {
        int sent = 0;
        assertEquals(0, MineSchedule.dueWarning(3600, sent));
        assertEquals(600, MineSchedule.dueWarning(600, sent));
        sent = MineSchedule.markSent(sent, 600);
        assertEquals(0, MineSchedule.dueWarning(599, sent));
        assertEquals(60, MineSchedule.dueWarning(60, sent));
        sent = MineSchedule.markSent(sent, 60);
        assertEquals(10, MineSchedule.dueWarning(10, sent));
        sent = MineSchedule.markSent(sent, 10);
        assertEquals(0, MineSchedule.dueWarning(0, sent));
    }

    @Test
    void aLateTickSendsOnlyTheSmallestReachedWarningAndSilencesTheLarger() {
        int sent = 0;
        assertEquals(10, MineSchedule.dueWarning(5, sent));
        sent = MineSchedule.markSent(sent, 10);
        assertEquals(0, MineSchedule.dueWarning(5, sent));
    }
}
