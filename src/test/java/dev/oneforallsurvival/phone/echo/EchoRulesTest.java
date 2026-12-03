package dev.oneforallsurvival.phone.echo;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.ZoneId;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Les règles pures d'Écho : mentions, instants, jour du quota officiel, suspension. */
class EchoRulesTest {

    @Test
    void uneMentionSeTrouveApresUnArobaseEtFinitALaPonctuation() {
        assertEquals(List.of("Ines"), EchoRules.mentionNames("Salut @Ines, ça va ?", 5));
        assertEquals(List.of("Ines"), EchoRules.mentionNames("@Ines", 5));
        assertEquals(List.of("Ines"), EchoRules.mentionNames("(@Ines)", 5));
        assertEquals(List.of("Ines"), EchoRules.mentionNames("merci @Ines.", 5));
        assertEquals(List.of("a_b"), EchoRules.mentionNames("@a_b-c", 5), "le tiret finit le nom");
    }

    @Test
    void laCasseNeCompteQuePourLaPremiereEcritureEtLesDoublonsSontUnis() {
        assertEquals(List.of("Ines", "LEO"), EchoRules.mentionNames("@Ines @LEO @ines @leo", 5));
        assertEquals(List.of("ines"), EchoRules.mentionNames("@ines @INES", 5), "la première écriture est gardée");
    }

    @Test
    void cinqNomsAuPlusEtLaLimiteSeRegle() {
        String t = "@aaa @bbb @ccc @ddd @eee @fff @ggg";
        assertEquals(List.of("aaa", "bbb", "ccc", "ddd", "eee"), EchoRules.mentionNames(t, 5));
        assertEquals(List.of("aaa", "bbb"), EchoRules.mentionNames(t, 2));
        assertEquals(List.of(), EchoRules.mentionNames(t, 0));
        assertEquals(List.of(), EchoRules.mentionNames(t, -1));
    }

    @Test
    void cePuNEstPasUneMentionUneAdresseUnNomTropCourtOuTropLong() {
        assertEquals(List.of(), EchoRules.mentionNames("ecrire a ines@exemple.fr", 5));
        assertEquals(List.of(), EchoRules.mentionNames("@ab", 5), "moins de 3 caractères");
        assertEquals(List.of(), EchoRules.mentionNames("@abcdefghijklmnopq", 5), "17 caractères : pas un nom");
        assertEquals(List.of("abcdefghijklmnop"), EchoRules.mentionNames("@abcdefghijklmnop", 5), "16 : un nom");
        assertEquals(List.of(), EchoRules.mentionNames("@@@", 5));
        assertEquals(List.of(), EchoRules.mentionNames("", 5));
        assertEquals(List.of(), EchoRules.mentionNames(null, 5));
        assertEquals(List.of(), EchoRules.mentionNames("pas de mention ici", 5));
    }

    @Test
    void unEspaceOuUnAccentFinitLeNom() {
        assertEquals(List.of("Ines"), EchoRules.mentionNames("@Ines\nbonjour", 5));
        assertEquals(List.of(), EchoRules.mentionNames("@Inès", 5), "l'accent finit le nom à deux lettres : pas un nom");
    }

    @Test
    void lHeureSeLitALaMinute() {
        assertEquals(120_000L, EchoRules.minute(179_999L));
        assertEquals(0L, EchoRules.minute(59_999L));
        assertEquals(0L, EchoRules.minute(-5L));
    }

    @Test
    void unInstantNeSortJamaisDeZeroANow() {
        assertEquals(0L, EchoRules.clampAt(-4L, 1_000L));
        assertEquals(1_000L, EchoRules.clampAt(9_999L, 1_000L), "une horloge qui a reculé : pas dans le futur");
        assertEquals(500L, EchoRules.clampAt(500L, 1_000L));
        assertEquals(0L, EchoRules.clampAt(5L, -3L));
    }

    @Test
    void unePublicationPerimeAuDelaDesJoursGardes() {
        long day = EchoRules.DAY;
        assertFalse(EchoRules.expired(0, 30 * day, 30), "exactement 30 jours : encore gardée");
        assertTrue(EchoRules.expired(0, 30 * day + 1, 30));
        assertTrue(EchoRules.expired(0, 1, 0), "0 jour : tout est périmé");
        assertFalse(EchoRules.expired(5_000, 1_000, 30), "née dans le futur : pas périmée");
    }

    @Test
    void leJourDuQuotaSuitLeCalendrierDeLaZone() {
        ZoneId paris = ZoneId.of("Europe/Paris");
        long minuitMoinsUne = java.time.ZonedDateTime.of(2026, 12, 3, 23, 59, 0, 0, paris).toInstant().toEpochMilli();
        long minuitPlusUne = java.time.ZonedDateTime.of(2026, 12, 4, 0, 1, 0, 0, paris).toInstant().toEpochMilli();
        assertEquals(EchoRules.dayOf(minuitMoinsUne, paris) + 1, EchoRules.dayOf(minuitPlusUne, paris));
        assertEquals(EchoRules.dayOf(minuitMoinsUne, paris), EchoRules.dayOf(minuitMoinsUne - 3_600_000L, paris));
    }

    @Test
    void uneSuspensionFinitALHeureOuNeFinitPas() {
        assertTrue(EchoRules.suspended(2_000, 1_000));
        assertFalse(EchoRules.suspended(1_000, 1_000), "l'instant de fin est levé");
        assertFalse(EchoRules.suspended(500, 1_000));
        assertTrue(EchoRules.suspended(EchoRules.FOREVER, Long.MAX_VALUE - 1));
        long fin = EchoRules.suspensionUntil(1_000, 2);
        assertEquals(1_000 + 2 * 3_600_000L, fin);
    }

    @Test
    void uneSuspensionNeDepasseJamaisLaPlusLongueDureePermise() {
        long fin = EchoRules.suspensionUntil(0, 1_000_000_000L);
        assertTrue(fin <= EchoRules.MAX_SUSPENSION_MILLIS, "saturée à la plus longue durée : " + fin);
        assertEquals(0L, EchoRules.suspensionUntil(0, -4), "durée négative : aucune");
        // Une fin lue du disque bien au-delà de ce qu'on peut poser, une fois l'horloge revenue très en arrière :
        // elle est encore une suspension, mais ramenée à la durée maximale à partir d'à présent.
        long loin = EchoRules.MAX_SUSPENSION_MILLIS * 5;
        assertTrue(EchoRules.suspended(loin, 0));
        assertFalse(EchoRules.suspended(loin, loin), "passé l'instant, levée");
    }
}
