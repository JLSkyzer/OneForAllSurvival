package dev.oneforallsurvival.police;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import org.junit.jupiter.api.Test;

/** Le journal de la police : plafond, numéros qui ne reviennent jamais, pages, relecture du disque. */
class PoliceJournalTest {

    private static final UUID FLIC = UUID.fromString("00000000-0000-0000-0000-0000000000a1");
    private static final UUID AUTRE = UUID.fromString("00000000-0000-0000-0000-0000000000a2");
    private static final UUID CIBLE = UUID.fromString("00000000-0000-0000-0000-0000000000b1");

    private static PoliceJournal.Entry ajouter(PoliceJournal journal, UUID auteur, UUID cible, int max) {
        return journal.add(1_000L, PoliceAction.CUFF, auteur, "Agent", cible, cible == null ? "" : "Cible",
                "minecraft:overworld", 1, 64, -3, "detail", max);
    }

    @Test
    void plafondRetireLaPlusAncienne() {
        PoliceJournal journal = new PoliceJournal();
        for (int i = 0; i < 6; i++) {
            ajouter(journal, FLIC, CIBLE, 5);
        }
        assertEquals(5, journal.entryCount());
        assertEquals(2L, journal.all().get(0).seq(), "la première ligne est partie");
        assertEquals(7L, ajouter(journal, FLIC, CIBLE, 5).seq(), "un numéro ne revient jamais");
        assertEquals(3L, journal.all().get(0).seq());
    }

    @Test
    void lesPagesVontDuPlusRecentAuPlusAncien() {
        PoliceJournal journal = new PoliceJournal();
        for (int i = 0; i < 12; i++) {
            ajouter(journal, i % 2 == 0 ? FLIC : AUTRE, CIBLE, 100);
        }
        List<PoliceJournal.Entry> page1 = journal.latest(1, null);
        assertEquals(PoliceJournal.PAGE_SIZE, page1.size());
        assertEquals(12L, page1.get(0).seq());
        assertEquals(2, journal.latest(2, null).size());
        assertEquals(1L, journal.latest(2, null).get(1).seq());
        assertTrue(journal.latest(3, null).isEmpty());
        assertEquals(6, journal.count(FLIC), "lignes dont FLIC est l'auteur");
        assertEquals(12, journal.count(CIBLE), "lignes dont CIBLE est la cible");
        assertTrue(journal.latest(1, FLIC).stream().allMatch(e -> FLIC.equals(e.author())));
    }

    @Test
    void aRelireDuDisque() {
        PoliceJournal journal = new PoliceJournal();
        ajouter(journal, FLIC, CIBLE, 100);
        ajouter(journal, FLIC, null, 100);
        CompoundTag tag = journal.save(new CompoundTag());
        // Une ligne d'une action qui n'existe plus : ignorée, sans casser le reste.
        ListTag lines = tag.getList("lines", 10);
        CompoundTag ancienne = lines.getCompound(0).copy();
        ancienne.putString("a", "ACTION_DISPARUE");
        ancienne.putLong("s", 50L);
        lines.add(ancienne);
        PoliceJournal relu = PoliceJournal.load(tag);
        assertEquals(2, relu.entryCount());
        PoliceJournal.Entry premiere = relu.all().get(0);
        assertEquals(PoliceAction.CUFF, premiere.action());
        assertEquals(FLIC, premiere.author());
        assertEquals(CIBLE, premiere.target());
        assertEquals("minecraft:overworld", premiere.dimension());
        assertEquals(-3, premiere.z());
        assertNull(relu.all().get(1).target(), "une ligne sans cible reste sans cible");
        assertEquals(3L, ajouter(relu, FLIC, CIBLE, 100).seq(), "le compteur suit ce qui a été écrit");
    }

    @Test
    void leCompteurSurvitAuVidage() {
        PoliceJournal journal = new PoliceJournal();
        for (int i = 0; i < 3; i++) {
            ajouter(journal, FLIC, CIBLE, 1);
        }
        PoliceJournal relu = PoliceJournal.load(journal.save(new CompoundTag()));
        assertEquals(4L, ajouter(relu, FLIC, CIBLE, 1).seq(), "le numéro 4, pas 2");
    }

    @Test
    void leToStringNeDonneAucunIdentifiant() {
        PoliceJournal.Entry e = ajouter(new PoliceJournal(), FLIC, CIBLE, 5);
        assertTrue(!e.toString().contains(FLIC.toString()) && !e.toString().contains(CIBLE.toString()), e.toString());
    }
}
