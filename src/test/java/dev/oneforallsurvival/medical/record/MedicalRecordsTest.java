package dev.oneforallsurvival.medical.record;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.oneforallsurvival.client.tab.TabRules;
import dev.oneforallsurvival.medical.CareLevel;
import dev.oneforallsurvival.medical.DownedService;
import java.util.List;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

/** Le registre des dossiers : plafond, ordre, un dossier par patient, relecture NBT, aucune ligne qui nomme un agresseur. */
class MedicalRecordsTest {

    private static final UUID PATIENT = UUID.fromString("00000000-0000-0000-0000-0000000000a1");
    private static final UUID OTHER = UUID.fromString("00000000-0000-0000-0000-0000000000a2");
    private static final UUID DOC = UUID.fromString("00000000-0000-0000-0000-0000000000d1");
    private static final ResourceLocation BANDAGE = new ResourceLocation("firstaid", "bandage");

    private static RecordText.Stamp at(long time) {
        return new RecordText.Stamp(time, 24_000L + time, 1_000L + time);
    }

    private static RecordLine care(long time) {
        return RecordText.care(at(time), DOC, "Robin", CareLevel.MEDICAL, BANDAGE, "left_arm");
    }

    @Test
    void lePlafondEstDur() {
        MedicalRecords records = new MedicalRecords();
        for (int i = 0; i < 201; i++) {
            records.append(PATIENT, care(i), 200);
        }
        assertEquals(200, records.lines(PATIENT).size());
        assertEquals(1L, records.lines(PATIENT).get(0).gameTime(), "la première est partie");
        assertEquals(200L, records.lines(PATIENT).get(199).gameTime(), "la plus récente est en dernier");
        assertTrue(records.isDirty());
    }

    @Test
    void unDossierParPatient() {
        MedicalRecords records = new MedicalRecords();
        records.append(PATIENT, care(1), 200);
        records.append(OTHER, care(2), 200);
        assertEquals(1, records.lines(PATIENT).size());
        assertEquals(2L, records.lines(OTHER).get(0).gameTime());
        assertTrue(records.lines(DOC).isEmpty());
    }

    @Test
    void ilSeRelitTelQuel() {
        MedicalRecords records = new MedicalRecords();
        records.remember(PATIENT, "Elio");
        records.append(PATIENT, care(1), 200);
        records.append(PATIENT, RecordText.downed(at(2)), 200);
        records.append(PATIENT, RecordText.revived(at(3), DownedService.Revival.DOCTOR, DOC, "Robin"), 200);
        records.append(PATIENT, RecordText.note(at(4), DOC, "Robin", "Allergique à la morphine"), 200);

        MedicalRecords read = MedicalRecords.load(records.save(new CompoundTag()));

        assertEquals(records.lines(PATIENT), read.lines(PATIENT));
        assertEquals(PATIENT, read.find("elio").orElseThrow(), "le nom du patient est gardé");
    }

    @Test
    void uneLigneCorrompueEstIgnoree() {
        MedicalRecords records = new MedicalRecords();
        for (int i = 0; i < 4; i++) {
            records.append(PATIENT, care(i), 200);
        }
        CompoundTag saved = records.save(new CompoundTag());
        ListTag lines = saved.getList("patients", Tag.TAG_COMPOUND).getCompound(0).getList("lines", Tag.TAG_COMPOUND);
        lines.getCompound(0).putString("k", "INCONNU");
        lines.getCompound(1).remove("t");
        lines.getCompound(2).remove("a");

        List<RecordLine> read = MedicalRecords.load(saved).lines(PATIENT);

        assertEquals(1, read.size());
        assertEquals(3L, read.get(0).gameTime());
        assertTrue(MedicalRecords.load(new CompoundTag()).lines(PATIENT).isEmpty());
    }

    /** Une mise à terre n'a ni auteur ni argument : rien où écrire le nom d'un agresseur. */
    @Test
    void uneMiseATerreNeNommePersonne() {
        RecordLine line = RecordText.downed(at(5));
        assertEquals(RecordKind.DOWNED, line.kind());
        assertEquals(RecordLine.NOBODY, line.author());
        assertEquals("", line.authorName());
        assertTrue(line.args().isEmpty());
    }

    @Test
    void leRelevageSeulOuParLEquipeNeNommePersonne() {
        for (DownedService.Revival how : List.of(DownedService.Revival.GUARD, DownedService.Revival.STAFF)) {
            RecordLine line = RecordText.revived(at(1), how, DOC, "Robin");
            assertEquals(RecordLine.NOBODY, line.author(), how.name());
            assertEquals("", line.authorName(), how.name());
        }
        assertEquals("Robin",
                RecordText.revived(at(1), DownedService.Revival.DEFIBRILLATOR, DOC, "Robin").authorName());
    }

    @Test
    void premierSecoursEtSoinNOntPasLeMemeTexte() {
        RecordLine first = RecordText.care(at(1), DOC, "Robin", CareLevel.FIRST_AID, BANDAGE, "left_arm");
        RecordLine medical = care(1);
        assertEquals(RecordKind.FIRST_AID, first.kind());
        assertEquals("record.oneforallsurvival.first_aid", first.textKey());
        assertEquals("record.oneforallsurvival.care", medical.textKey());
        assertEquals(List.of("firstaid:bandage", "left_arm"), first.args());
        RecordLine whole = RecordText.care(at(1), DOC, "Robin", CareLevel.MEDICAL, BANDAGE, null);
        assertEquals("record.oneforallsurvival.care_whole", whole.textKey());
        assertEquals(List.of("firstaid:bandage"), whole.args());
    }

    /** Le jour écrit au dossier est celui que la liste des joueurs montre. */
    @Test
    void leJourEstCeluiDuTab() {
        for (long dayTime : new long[] {0, 17_999, 18_000, 24_000, 1_234_567}) {
            assertEquals(TabRules.day(dayTime), RecordText.day(dayTime));
        }
        assertFalse(care(1).toString().contains("Robin"));
    }
}
