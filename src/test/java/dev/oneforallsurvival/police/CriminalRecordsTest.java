package dev.oneforallsurvival.police;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;

/** Le casier : une liste par personne, plafond, effacement d'une ligne, numéros d'affaire par année. */
class CriminalRecordsTest {

    private static final UUID FLIC = UUID.fromString("00000000-0000-0000-0000-0000000000a1");
    private static final UUID ALICE = UUID.fromString("00000000-0000-0000-0000-0000000000b1");
    private static final UUID BOB = UUID.fromString("00000000-0000-0000-0000-0000000000b2");

    private static CriminalRecords.Line ligne(String texte) {
        return new CriminalRecords.Line(0, 5_000L, PoliceAction.RECORD_NOTE, FLIC, "Agent", texte);
    }

    @Test
    void casierParPersonne() {
        CriminalRecords casiers = new CriminalRecords();
        casiers.add(ALICE, ligne("a1"), 10);
        casiers.add(BOB, ligne("b1"), 10);
        casiers.add(ALICE, ligne("a2"), 10);
        assertEquals(2, casiers.lines(ALICE).size());
        assertEquals("a1", casiers.lines(ALICE).get(0).text());
        assertEquals(1, casiers.lines(BOB).size());
        assertTrue(casiers.lines(UUID.randomUUID()).isEmpty(), "qui n'a pas de casier n'a aucune ligne");
        assertEquals(2L, casiers.lines(BOB).get(0).seq(), "le numéro vient du registre, pas de l'appelant");
    }

    @Test
    void lePlafondRetireLaPlusAncienneDeLaPersonneSeulement() {
        CriminalRecords casiers = new CriminalRecords();
        for (int i = 0; i < 4; i++) {
            casiers.add(ALICE, ligne("a" + i), 3);
        }
        casiers.add(BOB, ligne("b0"), 3);
        assertEquals(3, casiers.lines(ALICE).size());
        assertEquals("a1", casiers.lines(ALICE).get(0).text());
        assertEquals(1, casiers.lines(BOB).size());
    }

    @Test
    void effacerUneLigne() {
        CriminalRecords casiers = new CriminalRecords();
        CriminalRecords.Line gardee = casiers.add(ALICE, ligne("garde"), 10);
        CriminalRecords.Line effacee = casiers.add(ALICE, ligne("efface"), 10);
        assertFalse(casiers.erase(BOB, effacee.seq()), "pas dans le casier d'un autre");
        assertFalse(casiers.erase(ALICE, 999L));
        assertTrue(casiers.erase(ALICE, effacee.seq()));
        assertEquals(1, casiers.lines(ALICE).size());
        assertEquals(gardee.seq(), casiers.lines(ALICE).get(0).seq());
        assertFalse(casiers.erase(ALICE, effacee.seq()), "déjà effacée");
    }

    @Test
    void numeroDAffaireMonteEtChangeDAnnee() {
        CriminalRecords casiers = new CriminalRecords();
        assertEquals("2026-0001", casiers.nextCaseNumber(2026));
        assertEquals("2026-0002", casiers.nextCaseNumber(2026));
        assertEquals("2027-0001", casiers.nextCaseNumber(2027));
        assertEquals("2026-0003", casiers.nextCaseNumber(2026), "l'année passée garde son compteur");
    }

    @Test
    void aRelireDuDisque() {
        CriminalRecords casiers = new CriminalRecords();
        casiers.add(ALICE, ligne("a1"), 10);
        CriminalRecords.Line b = casiers.add(BOB, ligne("b1"), 10);
        casiers.nextCaseNumber(2026);
        casiers.nextCaseNumber(2026);
        CriminalRecords relu = CriminalRecords.load(casiers.save(new CompoundTag()));
        assertEquals("a1", relu.lines(ALICE).get(0).text());
        assertEquals(PoliceAction.RECORD_NOTE, relu.lines(BOB).get(0).action());
        assertEquals(b.seq(), relu.lines(BOB).get(0).seq());
        assertEquals("2026-0003", relu.nextCaseNumber(2026), "le compteur d'affaires survit");
        assertEquals(3L, relu.add(ALICE, ligne("a2"), 10).seq(), "les numéros de ligne aussi");
    }

    @Test
    void leNomSeRetrouveSansEgardALaCasseEtSurvit() {
        CriminalRecords casiers = new CriminalRecords();
        casiers.remember(ALICE, "Alice");
        assertTrue(casiers.find("alice").isEmpty(), "sans casier, le nom ne sert à rien");
        CriminalRecords.Line l = casiers.add(ALICE, ligne("a1"), 10);
        CriminalRecords relu = CriminalRecords.load(casiers.save(new CompoundTag()));
        assertEquals(ALICE, relu.find("ALICE").orElseThrow().getId());
        assertEquals("Alice", relu.find("alice").orElseThrow().getName());
        assertTrue(relu.erase(ALICE, l.seq()));
        assertTrue(relu.find("Alice").isEmpty(), "casier vidé");
    }

    @Test
    void uneActionInconnueEstIgnoreeSansCasserLeReste() {
        CriminalRecords casiers = new CriminalRecords();
        casiers.add(ALICE, ligne("a1"), 10);
        casiers.add(ALICE, ligne("a2"), 10);
        CompoundTag tag = casiers.save(new CompoundTag());
        tag.getList("people", 10).getCompound(0).getList("lines", 10).getCompound(0).putString("a", "DISPARUE");
        CriminalRecords relu = CriminalRecords.load(tag);
        assertEquals(1, relu.lines(ALICE).size());
        assertEquals("a2", relu.lines(ALICE).get(0).text());
    }
}
