package dev.oneforallsurvival.farm.granary;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class GranaryRulesTest {

    private static final UUID QUI = UUID.fromString("00000000-0000-0000-0000-000000000001");

    @Test
    void leRetraitSuitLeRoleOuLeNom() {
        assertFalse(GranaryRules.canWithdraw(false, "citoyen", QUI, Set.of("agriculteur"), Set.of()));
        assertTrue(GranaryRules.canWithdraw(false, "agriculteur", QUI, Set.of("agriculteur"), Set.of()));
        assertTrue(GranaryRules.canWithdraw(false, "citoyen", QUI, Set.of("agriculteur"), Set.of(QUI)));
        assertTrue(GranaryRules.canWithdraw(true, "citoyen", QUI, Set.of(), Set.of()));
    }

    @Test
    void lesRolesSeReglentParUnAgriculteurEtLesNomsAussiParLeMaire() {
        assertFalse(GranaryRules.canSetRoles(false, false));
        assertTrue(GranaryRules.canSetRoles(false, true));
        assertFalse(GranaryRules.canName(false, false, false));
        assertTrue(GranaryRules.canName(false, false, true));
        assertTrue(GranaryRules.canName(true, false, false));
    }

    private static GranaryLedger.Line ligne(long temps, GranaryLedger.Kind genre, int n) {
        return new GranaryLedger.Line(temps, 1L, QUI, "Qui", genre, "minecraft:wheat", n);
    }

    @Test
    void deuxGestesRapprochesNeFontQueLeNet() {
        GranaryLedger registre = new GranaryLedger();
        registre.record(ligne(0, GranaryLedger.Kind.WITHDRAW, 10), 100);
        registre.record(ligne(500, GranaryLedger.Kind.DEPOSIT, 10), 100);
        assertEquals(0, registre.size(), "déplacer une pile ne laisse rien");
        registre.record(ligne(1_000, GranaryLedger.Kind.WITHDRAW, 10), 100);
        registre.record(ligne(2_000, GranaryLedger.Kind.DEPOSIT, 4), 100);
        assertEquals(GranaryLedger.Kind.WITHDRAW, registre.newest(0, 1).get(0).kind());
        assertEquals(6, registre.newest(0, 1).get(0).count());
    }

    @Test
    void apresDixSecondesLesLignesRestentEtLaPlusVieillePart() {
        GranaryLedger registre = new GranaryLedger();
        registre.record(ligne(0, GranaryLedger.Kind.DEPOSIT, 1), 2);
        registre.record(ligne(20_000, GranaryLedger.Kind.DEPOSIT, 2), 2);
        registre.record(ligne(40_000, GranaryLedger.Kind.DEPOSIT, 3), 2);
        assertEquals(List.of(3, 2), registre.newest(0, 5).stream().map(GranaryLedger.Line::count).toList());
        GranaryLedger relu = new GranaryLedger();
        relu.load(registre.save());
        assertEquals(registre.newest(0, 5), relu.newest(0, 5));
    }
}
