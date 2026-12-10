package dev.oneforallsurvival.townhall;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.oneforallsurvival.economy.EconomyCalendar;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;

/** Les annonces gardées : refus, plafond du jour, frein automatique, fenêtre de connexion, relecture. */
class AnnouncementsTest {

    private static final long HEURE = 3_600_000L;
    private static final RecordAuthor MAIRE = new RecordAuthor(UUID.randomUUID(), "Robin", RecordAuthor.Kind.MAYOR);

    private static long midi() {
        ZoneId zone = EconomyCalendar.configuredZone();
        return LocalDate.of(2026, 12, 5).atTime(12, 0).atZone(zone).toInstant().toEpochMilli();
    }

    private static Announcements.Outcome publie(Announcements a, String titre, String texte, long now) {
        return a.publish(MAIRE, titre, texte, now).outcome();
    }

    private static List<String> titres(List<Announcements.Announcement> list) {
        return list.stream().map(Announcements.Announcement::title).toList();
    }

    @Test
    void unRefusNEcritNiNeCompte() {
        Announcements a = Announcements.detached();
        long t = midi();
        assertEquals(Announcements.Outcome.EMPTY, publie(a, "  ", "texte", t));
        assertEquals(Announcements.Outcome.EMPTY, publie(a, "titre", "§", t));
        assertEquals(Announcements.Outcome.TOO_LONG, publie(a, "t".repeat(49), "texte", t));
        assertEquals(Announcements.Outcome.TOO_LONG, publie(a, "titre", "t".repeat(281), t));
        Announcements.Published systeme = a.publish(RecordAuthor.system(), "titre", "texte", t);
        assertEquals(Announcements.Outcome.NOT_ALLOWED, systeme.outcome());
        assertNull(systeme.announcement());
        assertTrue(a.latest().isEmpty());
        assertEquals(0, a.manualToday(t));
    }

    @Test
    void troisParJourPuisLeLendemain() {
        Announcements a = Announcements.detached();
        long t = midi();
        for (int i = 1; i <= 3; i++) {
            assertEquals(Announcements.Outcome.PUBLISHED, publie(a, "n" + i, "x", t + i));
        }
        assertEquals(Announcements.Outcome.DAILY_LIMIT, publie(a, "n4", "x", t + 4));
        assertEquals("n3", a.latest().orElseThrow().title());
        assertEquals(Announcements.Outcome.PUBLISHED, publie(a, "n5", "x", t + 24 * HEURE));
        assertEquals(1, a.manualToday(t + 24 * HEURE));
    }

    @Test
    void leFreinAutomatiqueTientSurUneHeureSansToucherAuPlafondDuMaire() {
        Announcements a = Announcements.detached();
        long t = midi();
        for (int i = 0; i < 6; i++) {
            assertTrue(a.automatic("auto", "x", t + i).isPresent(), "automatique " + i);
        }
        assertTrue(a.automatic("auto", "x", t + 10).isEmpty(), "la septième de l'heure");
        assertEquals(0, a.manualToday(t), "le plafond du maire n'est pas touché");
        assertEquals(Announcements.Outcome.PUBLISHED, publie(a, "maire", "x", t + 11));
        assertTrue(a.automatic("auto", "x", t + HEURE + 100).isPresent(), "une heure après");
    }

    @Test
    void laFenetreDeConnexionNeSeRouvrePas() {
        Announcements a = Announcements.detached();
        UUID absent = UUID.randomUUID();
        long t = midi();
        publie(a, "A", "x", t);
        assertEquals(List.of("A"), titres(a.dueAtLogin(absent, t + 24 * HEURE - 1)));
        a.markSeen(absent, a.latest().orElseThrow().seq());
        assertTrue(a.dueAtLogin(absent, t + 24 * HEURE - 1).isEmpty(), "jamais deux fois");
        publie(a, "B", "x", t + 24 * HEURE - 1);
        assertEquals(List.of("B"), titres(a.dueAtLogin(UUID.randomUUID(), t + 24 * HEURE + 1)), "A est close");
        assertEquals(List.of("B"), titres(a.dueAtLogin(UUID.randomUUID(), t + HEURE)),
                "horloge reculée : A ne revient pas");
    }

    @Test
    void seRelitDuDisque() {
        Announcements a = Announcements.detached();
        UUID vu = UUID.randomUUID();
        long t = midi();
        publie(a, "Fête", "Samedi.", t);
        a.markSeen(vu, 1L);
        a.automatic("auto", "x", t);
        publie(a, "deux", "x", t);
        publie(a, "trois", "x", t);
        Announcements relu = Announcements.load(a.save(new CompoundTag()));
        assertEquals(a.recent(10), relu.recent(10));
        assertEquals(3, relu.manualToday(t), "le compte du jour survit");
        assertTrue(relu.dueAtLogin(vu, t + 1).stream().noneMatch(x -> x.seq() == 1L), "les vues aussi");
        assertEquals(5L, relu.automatic("auto", "x", t + 1).orElseThrow().seq(), "le numéro ne repart pas");
    }

    @Test
    void centSeulementRestent() {
        Announcements a = Announcements.detached();
        long t = midi();
        for (int i = 0; i < Announcements.MAX_KEPT + 20; i++) {
            a.automatic("n" + i, "x", t + i * HEURE);
        }
        assertEquals(Announcements.MAX_KEPT, a.recent(1_000).size());
        assertEquals("n119", a.latest().orElseThrow().title());
    }

    @Test
    void leTexteDUneAnnonceTientEntierAuRegistre() {
        TownRecord record = TownRecord.detached();
        record.add(MAIRE, RecordSubject.ANNOUNCEMENT, "Fête", "", "", 0L, null, "", "y".repeat(280), midi());
        record.add(MAIRE, RecordSubject.SALES_TAX, "", "0", "1", 0L, null, "", "y".repeat(280), midi());
        TownRecord relu = TownRecord.load(record.save(new CompoundTag()));
        assertEquals(280, relu.bySeq(1L).orElseThrow().reason().length(), "le texte de l'annonce entier");
        assertEquals(200, relu.bySeq(2L).orElseThrow().reason().length(), "un motif reste borné à 200");
    }
}
