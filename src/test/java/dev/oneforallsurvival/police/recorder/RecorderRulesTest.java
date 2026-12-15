package dev.oneforallsurvival.police.recorder;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.oneforallsurvival.police.recorder.RecorderLog.Entry;
import dev.oneforallsurvival.police.recorder.RecorderLog.Kind;
import dev.oneforallsurvival.police.recorder.RecorderLog.Seen;
import dev.oneforallsurvival.police.recorder.RecorderRules.Zone;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

/** Les règles pures de l'enregistreur de passage : zone, droits, registre et trous (lot P5, tâche 5). */
class RecorderRulesTest {

    private static final long GAP = 10_000;
    private static final UUID A = new UUID(0, 1);
    private static final UUID B = new UUID(0, 2);

    private static Seen seen(UUID id, String name, boolean masked) {
        return new Seen(id, name, masked);
    }

    @Test
    void laZoneEstBorneEtNeSeVidePas() {
        assertEquals(new Zone(8, 4, 8), RecorderRules.clamp(99, 99, 99, 8, 4, 8));
        assertEquals(new Zone(1, 1, 1), RecorderRules.clamp(-5, 0, -1, 8, 4, 8));
    }

    @Test
    void laBoiteEstCentreeSurLeBloc() {
        var box = RecorderRules.box(new BlockPos(10, 64, 10), new Zone(4, 2, 6));
        assertEquals(8.5, box.minX, 1e-9);
        assertEquals(12.5, box.maxX, 1e-9);
        assertEquals(7.5, box.minZ, 1e-9);
        assertEquals(13.5, box.maxZ, 1e-9);
        assertEquals(63.5, box.minY, 1e-9);
    }

    @Test
    void lesDroits() {
        assertTrue(RecorderRules.mayRead(true, false, false));
        assertTrue(RecorderRules.mayRead(false, true, false));
        assertTrue(RecorderRules.mayRead(false, false, true));
        assertFalse(RecorderRules.mayRead(false, false, false));
        assertTrue(RecorderRules.mayConfigure(true, false));
        assertTrue(RecorderRules.mayConfigure(false, true));
        assertFalse(RecorderRules.mayConfigure(false, false));
        assertTrue(RecorderRules.journalsRead(false, true));
        assertFalse(RecorderRules.journalsRead(true, true));
        assertFalse(RecorderRules.journalsRead(false, false));
    }

    @Test
    void uneEntreeEstNoteeUneSeuleFois() {
        RecorderLog log = new RecorderLog();
        assertEquals(0, log.step(0, true, List.of(), GAP, 200));
        assertEquals(1, log.step(100, true, List.of(seen(A, "Alice", false)), GAP, 200));
        assertEquals(0, log.step(200, true, List.of(seen(A, "Alice", false)), GAP, 200));
        assertEquals(0, log.step(300, true, List.of(), GAP, 200));
        assertEquals(1, log.step(400, true, List.of(seen(A, "Alice", false)), GAP, 200));
        assertEquals(2, log.entries().size());
    }

    @Test
    void unMasqueNeLaissePasSonNom() {
        RecorderLog log = new RecorderLog();
        log.step(0, true, List.of(), GAP, 200);
        log.step(100, true, List.of(seen(B, "Bob", true)), GAP, 200);
        Entry e = log.entries().get(0);
        assertTrue(e.masked());
        assertEquals("", e.name());
        assertFalse(e.toString().contains("Bob"));
    }

    @Test
    void uneCoupureLongueLaisseUnTrouEtNeNotePasLesPresents() {
        RecorderLog log = new RecorderLog();
        log.step(0, true, List.of(), GAP, 200);
        log.step(1_000, false, List.of(), GAP, 200);
        log.step(20_000, false, List.of(), GAP, 200);
        // reprise : B est déjà dedans, il n'est pas « entré » devant l'enregistreur
        assertEquals(0, log.step(30_000, true, List.of(seen(B, "Bob", true)), GAP, 200));
        assertEquals(1, log.entries().size());
        Entry gap = log.entries().get(0);
        assertEquals(Kind.GAP, gap.kind());
        assertEquals(1_000, gap.from());
        assertEquals(20_000, gap.to());
        // et rien de plus tant que B reste
        assertEquals(0, log.step(31_000, true, List.of(seen(B, "Bob", true)), GAP, 200));
    }

    @Test
    void uneCoupureCourteNeFaitPasDeTrou() {
        RecorderLog log = new RecorderLog();
        log.step(0, true, List.of(), GAP, 200);
        log.step(1_000, false, List.of(), GAP, 200);
        log.step(3_000, false, List.of(), GAP, 200);
        log.step(4_000, true, List.of(), GAP, 200);
        assertTrue(log.entries().isEmpty());
    }

    @Test
    void sansAvoirJamaisTourneIlNeNoteAucunTrou() {
        RecorderLog log = new RecorderLog();
        log.step(0, false, List.of(), GAP, 200);
        log.step(50_000, false, List.of(), GAP, 200);
        log.step(60_000, true, List.of(), GAP, 200);
        assertTrue(log.entries().isEmpty());
        assertTrue(log.armed());
    }

    @Test
    void auPlafondLaPlusAncienneLignePart() {
        RecorderLog log = new RecorderLog();
        log.step(0, true, List.of(), GAP, 3);
        for (int i = 0; i < 6; i++) {
            log.step(100 + i * 100L, true, List.of(seen(A, "A", false)), GAP, 3);
            log.step(150 + i * 100L, true, List.of(), GAP, 3);
        }
        assertEquals(3, log.entries().size());
        assertEquals(400, log.entries().get(0).from());
    }

    @Test
    void lePremierPasApresUnChargementNeNoteRien() {
        RecorderLog log = new RecorderLog();
        assertEquals(0, log.step(0, true, List.of(seen(A, "Alice", false)), GAP, 200));
        assertTrue(log.entries().isEmpty());
    }

    @Test
    void leRegistreSeSauvegardeEtSeRelit() {
        RecorderLog log = new RecorderLog();
        log.step(0, true, List.of(), GAP, 200);
        log.step(100, true, List.of(seen(A, "Alice", false), seen(B, "Bob", true)), GAP, 200);
        log.step(200, false, List.of(), GAP, 200);
        RecorderLog back = RecorderLog.load(log.save());
        assertEquals(log.entries(), back.entries());
        assertTrue(back.armed());
        assertTrue(back.gapOpen());
    }
}
