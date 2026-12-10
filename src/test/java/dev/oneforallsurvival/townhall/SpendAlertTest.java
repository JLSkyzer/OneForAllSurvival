package dev.oneforallsurvival.townhall;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.ZoneId;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** La règle de l'alerte de dépense : le seuil, la dépense découpée, une seule fois par jour, le seuil coupé. */
class SpendAlertTest {

    @Test
    void leSeuilSeulPrevient() {
        assertFalse(SpendAlert.alert(999L, 0L, 1_000L), "999 sous le seuil de 1 000 : rien");
        assertTrue(SpendAlert.alert(1_000L, 0L, 1_000L), "1 000 pile : alerte");
        assertTrue(SpendAlert.alert(5_000L, 0L, 1_000L), "bien au-dessus : alerte");
    }

    @Test
    void uneDepenseDecoupeePrevientQuandLeTotalFranchitLeSeuil() {
        assertFalse(SpendAlert.alert(600L, 0L, 1_000L), "600 : pas encore");
        assertTrue(SpendAlert.alert(500L, 600L, 1_000L), "500 après 600 : le total passe 1 000");
        assertTrue(SpendAlert.alert(400L, 600L, 1_000L), "400 après 600 : le total vaut pile le seuil");
    }

    @Test
    void apresLeSeuilLeTotalNePreviendPlusUneDepensePetite() {
        assertFalse(SpendAlert.alert(500L, 1_100L, 1_000L), "500 après 1 100 : déjà franchi, une seule fois");
        assertFalse(SpendAlert.alert(1L, 1_000L, 1_000L), "1 après 1 000 : déjà franchi");
        assertTrue(SpendAlert.alert(1_000L, 1_100L, 1_000L), "mais une grosse dépense prévient toujours");
    }

    @Test
    void unSeuilNulOuNegatifCoupeLAlerte() {
        assertFalse(SpendAlert.alert(1_000_000L, 0L, 0L));
        assertFalse(SpendAlert.alert(1_000_000L, 0L, -5L));
    }

    @Test
    void unTotalQuiDebordeNeFaussePas() {
        assertFalse(SpendAlert.alert(10L, Long.MAX_VALUE - 1L, 1_000L), "déjà bien au-delà du seuil");
        assertTrue(SpendAlert.alert(10L, 999L, 1_000L), "999 puis 10 : franchi");
        assertFalse(SpendAlert.alert(0L, 0L, 1_000L), "rien dépensé : rien");
    }

    @Test
    void leMotifFacultatifVideVautSansMotif() {
        // TownHall.reason ne touche ni Minecraft ni la configuration pour les cas sans motif.
        assertEquals(Optional.of(""), TownHall.reason(null));
        assertEquals(Optional.of(""), TownHall.reason("   "));
        assertEquals("abc", TownHall.clean("a" + (char) 0xA7 + "b" + (char) 10 + "c"),
                "ni signe de mise en forme ni saut de ligne dans une ligne du registre");
    }

    @Test
    void leTotalDuJourNeCompteQueSonAuteurEtQueLesDepenses() {
        UUID a = UUID.fromString("00000000-0000-0000-0000-0000000000a1");
        UUID b = UUID.fromString("00000000-0000-0000-0000-0000000000b2");
        ZoneId zone = ZoneId.of("Europe/Paris");
        long midi = java.time.ZonedDateTime.of(2026, 12, 9, 12, 0, 0, 0, zone).toInstant().toEpochMilli();
        long hier = midi - 86_400_000L;
        TownRecord registre = TownRecord.detached(100, null);
        registre.add(new RecordAuthor(a, "A", RecordAuthor.Kind.MAYOR), RecordSubject.TREASURY_SPEND, "", "", "", 600L,
                a, "A", "x", midi);
        registre.add(new RecordAuthor(b, "B", RecordAuthor.Kind.MAYOR), RecordSubject.TREASURY_SPEND, "", "", "", 500L,
                b, "B", "y", midi);
        registre.add(new RecordAuthor(a, "A", RecordAuthor.Kind.MAYOR), RecordSubject.TREASURY_SPEND, "", "", "", 70L,
                a, "A", "hier", hier);
        registre.add(new RecordAuthor(a, "A", RecordAuthor.Kind.MAYOR), RecordSubject.POWER_TAX, "", "0", "5", 40L,
                null, "", "taxe", midi);
        assertEquals(600L, registre.spentToday(a, midi, zone), "A : ses 600 d'aujourd'hui, ni B, ni hier, ni une taxe");
        assertEquals(500L, registre.spentToday(b, midi, zone), "B : ses 500");
    }
}
