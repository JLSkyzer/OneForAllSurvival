package dev.oneforallsurvival.townhall;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Le registre public : numéros qui ne reculent jamais, relecture, débordement vers l'archive, rien ne s'efface. */
class TownRecordTest {

    private static final UUID MAIRE = UUID.fromString("00000000-0000-0000-0000-0000000000a1");
    private static final UUID AUTRE = UUID.fromString("00000000-0000-0000-0000-0000000000a2");
    private static final long T0 = 1_765_000_000_000L;

    private static final RecordAuthor ROBIN = new RecordAuthor(MAIRE, "Robin", RecordAuthor.Kind.MAYOR);
    private static final RecordAuthor EQUIPE = new RecordAuthor(null, "", RecordAuthor.Kind.STAFF);

    private static TownRecord.Entry taxe(TownRecord record, int apres) {
        return record.add(ROBIN, RecordSubject.SALES_TAX, "", "0", Integer.toString(apres), 0L, null, "",
                "financer le port", T0);
    }

    @Test
    void leNumeroNeRepartJamaisEnArriere() {
        TownRecord record = TownRecord.detached();
        assertEquals(1L, taxe(record, 1).seq());
        assertEquals(2L, taxe(record, 2).seq());
        assertEquals(3L, taxe(record, 3).seq());
        TownRecord relu = TownRecord.load(record.save(new CompoundTag()));
        assertEquals(3L, relu.lastSeq());
        assertEquals(4L, taxe(relu, 4).seq(), "le numéro suivant continue après le rechargement");
    }

    @Test
    void leNumeroSuitLaPlusHauteLigneSiLeCompteurEstPerdu() {
        TownRecord record = TownRecord.detached();
        taxe(record, 1);
        taxe(record, 2);
        CompoundTag tag = record.save(new CompoundTag());
        tag.remove("next");
        TownRecord relu = TownRecord.load(tag);
        assertEquals(3L, taxe(relu, 3).seq(), "jamais en dessous de la plus haute ligne gardée");
    }

    @Test
    void uneLigneSeRelitTelleQuelle() {
        TownRecord record = TownRecord.detached();
        String motif = "m".repeat(200);
        TownRecord.Entry ecrite = record.add(ROBIN, RecordSubject.TREASURY_SPEND, "Fête", "100", "40", 60L, AUTRE,
                "Maelle", motif, T0 + 5);
        TownRecord.Entry nulle = record.add(EQUIPE, RecordSubject.POWER_REMOVE, "Soleil", "", "", 0L, null, "", "", T0);
        TownRecord relu = TownRecord.load(record.save(new CompoundTag()));
        assertEquals(ecrite, relu.bySeq(1).orElseThrow());
        TownRecord.Entry b = relu.bySeq(2).orElseThrow();
        assertEquals(nulle, b);
        assertNull(b.beneficiary());
        assertNull(b.author().id());
        assertEquals(RecordAuthor.Kind.STAFF, b.author().kind());
        assertEquals(motif, relu.bySeq(1).orElseThrow().reason());
        assertEquals(AUTRE, relu.bySeq(1).orElseThrow().beneficiary());
        assertEquals(MAIRE, relu.bySeq(1).orElseThrow().author().id());
    }

    @Test
    void lesChampsLongsSontCoupesALaConstruction() {
        TownRecord record = TownRecord.detached();
        TownRecord.Entry e = record.add(ROBIN, RecordSubject.TREASURY_SPEND, "c".repeat(100), "b".repeat(100),
                "a".repeat(100), 1L, AUTRE, "n".repeat(100), "r".repeat(500), T0);
        assertEquals(64, e.target().length());
        assertEquals(64, e.before().length());
        assertEquals(64, e.after().length());
        assertEquals(32, e.beneficiaryName().length());
        assertEquals(dev.oneforallsurvival.economy.EconomyLedger.MAX_REASON, e.reason().length());
    }

    @Test
    void unSujetInconnuNePerdPasLaLigne() {
        TownRecord record = TownRecord.detached();
        taxe(record, 5);
        CompoundTag tag = record.save(new CompoundTag());
        tag.getList("lines", 10).getCompound(0).putString("subject", "FUTUR");
        TownRecord relu = TownRecord.load(tag);
        assertEquals(1, relu.size());
        assertEquals("FUTUR", relu.bySeq(1).orElseThrow().subject());
        assertEquals(2L, taxe(relu, 6).seq());
        TownRecord reecrit = TownRecord.load(relu.save(new CompoundTag()));
        assertEquals("FUTUR", reecrit.bySeq(1).orElseThrow().subject(), "gardée avec son nom brut à chaque écriture");
    }

    @Test
    void debordeVersLArchiveSansPerte(@TempDir Path dossier) throws IOException {
        Path fichier = dossier.resolve("oneforallsurvival").resolve("registre-mairie.txt");
        TownRecord record = TownRecord.detached(3, new TownRecordArchive(fichier));
        for (int i = 1; i <= 5; i++) {
            taxe(record, i);
        }
        assertEquals(3, record.size());
        assertEquals(5L, record.lastSeq());
        assertEquals(List.of(5L, 4L, 3L), record.latest(10).stream().map(TownRecord.Entry::seq).toList());
        List<String> archive = Files.readAllLines(fichier, StandardCharsets.UTF_8);
        assertEquals(2, archive.size(), "deux lignes passées à l'archive");
        assertTrue(archive.get(0).startsWith("n° 1 — "), archive.get(0));
        assertTrue(archive.get(1).startsWith("n° 2 — "), archive.get(1));
        taxe(record, 6);
        assertEquals(3, Files.readAllLines(fichier, StandardCharsets.UTF_8).size(), "l'archive ne se réécrit jamais");
        assertEquals(6L, record.lastSeq());
    }

    @Test
    void unEchecDEcritureGardeLaLigneEnMemoire(@TempDir Path dossier) throws IOException {
        // Le « fichier » est un dossier : l'écriture échoue, rien ne doit se perdre.
        Path impossible = dossier.resolve("registre");
        Files.createDirectories(impossible);
        TownRecord record = TownRecord.detached(2, new TownRecordArchive(impossible));
        for (int i = 1; i <= 4; i++) {
            taxe(record, i);
        }
        assertEquals(4, record.size(), "dépassement toléré, aucune ligne perdue");
        assertEquals(1L, record.bySeq(1).orElseThrow().seq());
    }

    @Test
    void aucuneMethodePubliqueNeRetire() {
        for (Method m : TownRecord.class.getMethods()) {
            if (m.getDeclaringClass() != TownRecord.class) {
                continue;
            }
            String nom = m.getName().toLowerCase(Locale.ROOT);
            for (String interdit : List.of("remove", "clear", "delete", "set")) {
                assertFalse(nom.startsWith(interdit), "méthode publique qui retire ou réécrit : " + m);
            }
        }
    }

    @Test
    void uneCorrectionCiteSaLigne() {
        TownRecord record = TownRecord.detached();
        taxe(record, 1);
        taxe(record, 2);
        TownRecord.Entry c = record.correct(EQUIPE, 2, "erreur de frappe", T0 + 9);
        assertEquals(3L, c.seq());
        assertEquals(2L, c.corrects());
        assertEquals(RecordSubject.CORRECTION.name(), c.subject());
        assertEquals("erreur de frappe", c.reason());
        assertEquals(-1L, record.bySeq(1).orElseThrow().corrects());
        assertEquals(3, record.size(), "la ligne corrigée reste");
        assertThrows(IllegalArgumentException.class, () -> record.correct(EQUIPE, 99, "x", T0));
        assertEquals(3, record.size(), "une correction refusée n'écrit rien");
    }

    @Test
    void pageLaPlusRecenteDAbord() {
        TownRecord record = TownRecord.detached();
        for (int i = 1; i <= 10; i++) {
            taxe(record, i);
        }
        assertEquals(2, record.pageCount());
        List<TownRecord.Entry> p0 = record.page(0);
        assertEquals(TownRecord.PAGE_SIZE, p0.size());
        assertEquals(10L, p0.get(0).seq());
        assertEquals(3L, p0.get(7).seq());
        assertEquals(List.of(2L, 1L), record.page(1).stream().map(TownRecord.Entry::seq).toList());
        assertTrue(record.page(2).isEmpty());
        assertTrue(record.page(-1).isEmpty());
        assertEquals(1, TownRecord.detached().pageCount(), "au moins une page, même vide");
    }

    @Test
    void laDepenseDuJourNeCompteQueSonAuteur() {
        TownRecord record = TownRecord.detached();
        long midi = T0;
        record.add(ROBIN, RecordSubject.TREASURY_SPEND, "", "", "", 600L, MAIRE, "Robin", "a", midi);
        record.add(ROBIN, RecordSubject.TREASURY_SPEND, "", "", "", 500L, MAIRE, "Robin", "b", midi + 60_000L);
        record.add(new RecordAuthor(AUTRE, "Maelle", RecordAuthor.Kind.MAYOR), RecordSubject.TREASURY_SPEND, "", "", "",
                300L, AUTRE, "Maelle", "c", midi);
        record.add(ROBIN, RecordSubject.TREASURY_TAKE, "", "", "", 700L, null, "", "d", midi);
        record.add(ROBIN, RecordSubject.TREASURY_SPEND, "", "", "", 40L, MAIRE, "Robin", "hier", midi - 86_400_000L);
        assertEquals(1100L, record.spentToday(MAIRE, midi + 120_000L, ZoneOffset.UTC));
        assertEquals(300L, record.spentToday(AUTRE, midi, ZoneOffset.UTC));
        assertEquals(40L, record.spentToday(MAIRE, midi - 86_400_000L, ZoneOffset.UTC));
    }

    @Test
    void toStringNeDitPasLesIdentifiants() {
        TownRecord record = TownRecord.detached();
        TownRecord.Entry e = record.add(ROBIN, RecordSubject.TREASURY_SPEND, "", "", "", 5L, AUTRE, "Maelle", "r", T0);
        assertFalse(e.toString().contains(MAIRE.toString()), e.toString());
        assertFalse(e.toString().contains(AUTRE.toString()), e.toString());
        assertFalse(ROBIN.toString().contains(MAIRE.toString()), ROBIN.toString());
    }
}
