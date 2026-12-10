package dev.oneforallsurvival.townhall;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/** Les règles d'une annonce : « titre | texte », nettoyage, coupe, jour du plafond. */
class AnnouncementRulesTest {

    @Test
    void leTitreEtLeTexteSeSeparentAuPremierTrait() {
        assertTrue(AnnouncementRules.split("Fête du port samedi").isEmpty(), "sans « | »");
        assertTrue(AnnouncementRules.split(null).isEmpty());
        assertArrayEquals(new String[] {"Fête ", " samedi | midi"},
                AnnouncementRules.split("Fête | samedi | midi").orElseThrow());
    }

    @Test
    void leTexteEstNettoyeEnUneSeuleLigne() {
        assertEquals(Optional.of("cRouge ligne un ligne deux"),
                AnnouncementRules.cleanText("§cRouge\r\nligne un\nligne\u0000 deux  ", 280));
        assertEquals(Optional.of("a b"), AnnouncementRules.cleanTitle("a\tb‮", 48));
        assertEquals(Optional.of(""), AnnouncementRules.cleanTitle("  § \n ", 48), "rien ne reste");
        assertEquals(Optional.of(""), AnnouncementRules.cleanTitle(null, 48));
    }

    @Test
    void lesBornesRefusentSansCouper() {
        assertTrue(AnnouncementRules.cleanTitle("a".repeat(48), 48).isPresent());
        assertTrue(AnnouncementRules.cleanTitle("a".repeat(49), 48).isEmpty(), "49 : refusé");
        assertTrue(AnnouncementRules.cleanText("a".repeat(280), 280).isPresent());
        assertTrue(AnnouncementRules.cleanText("a".repeat(281), 280).isEmpty(), "281 : refusé");
    }

    @Test
    void uneCoupeFinitParPointsDeSuspensionSansCasserUnePaire() {
        assertEquals("abcde", AnnouncementRules.shorten("abcde", 5));
        assertEquals("abcd…", AnnouncementRules.shorten("abcdef", 5));
        assertEquals("abc…", AnnouncementRules.shorten("abc😀xyz", 5));
    }

    @Test
    void leJourEstCalendaireDansLaZone() {
        ZoneId paris = ZoneId.of("Europe/Paris");
        long soir = ZonedDateTime.of(2026, 12, 5, 23, 59, 0, 0, paris).toInstant().toEpochMilli();
        long jour = AnnouncementRules.dayOf(soir, paris);
        assertEquals(jour + 1, AnnouncementRules.dayOf(soir + 120_000L, paris), "minuit passé");
        assertEquals(jour, AnnouncementRules.dayOf(soir + 120_000L, ZoneId.of("UTC")), "mais pas à Greenwich");
    }
}
