package dev.oneforallsurvival.medical.record;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.oneforallsurvival.medical.CareLevel;
import dev.oneforallsurvival.role.Role;
import dev.oneforallsurvival.role.RoleBook;
import java.util.List;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import org.junit.jupiter.api.Test;

/** Les règles pures du dossier médical : plafond, note nettoyée, qui lit, premier secours ou soin. */
class RecordRulesTest {

    private static RecordLine ligne(RecordKind kind, long time) {
        return new RecordLine(time, time, time, kind, RecordLine.NOBODY, "", "k", List.of());
    }

    private static List<Long> instants(List<RecordLine> lines) {
        return lines.stream().map(RecordLine::gameTime).toList();
    }

    @Test
    void lesPlusAnciennesPartent() {
        List<RecordLine> lines = new java.util.ArrayList<>();
        for (int i = 0; i < 7; i++) {
            lines.add(ligne(RecordKind.CARE, i));
        }
        assertEquals(List.of(2L, 3L, 4L, 5L, 6L), instants(RecordRules.trim(lines, 5)));
        assertEquals(7, lines.size(), "la liste donnée n'est pas modifiée");
    }

    @Test
    void lesNotesPartentEnDernier() {
        List<RecordLine> lines = List.of(ligne(RecordKind.NOTE, 0), ligne(RecordKind.CARE, 1),
                ligne(RecordKind.DOWNED, 2), ligne(RecordKind.REVIVED, 3));
        assertEquals(List.of(0L, 3L), instants(RecordRules.trim(lines, 2)));
    }

    @Test
    void desNotesSeulesPerdentLaPlusAncienne() {
        List<RecordLine> lines = List.of(ligne(RecordKind.NOTE, 0), ligne(RecordKind.NOTE, 1),
                ligne(RecordKind.NOTE, 2));
        assertEquals(List.of(1L, 2L), instants(RecordRules.trim(lines, 2)));
    }

    /** Un dossier plein de notes continue de se remplir : la ligne qui vient d'arriver ne part jamais. */
    @Test
    void laLigneQuiArriveNePartJamais() {
        List<RecordLine> lines = List.of(ligne(RecordKind.NOTE, 0), ligne(RecordKind.NOTE, 1),
                ligne(RecordKind.CARE, 2));
        assertEquals(List.of(1L, 2L), instants(RecordRules.trim(lines, 2)));
    }

    @Test
    void uneNoteEstNettoyee() {
        assertEquals("Attention allergie forte",
                RecordRules.clean("  §cAttention\nallergie\r\n §lforte§r  ", 200));
        assertEquals("fin", RecordRules.clean("fin§", 200), "un § seul au bout");
        assertEquals("a b", RecordRules.clean("a\tb\u0000", 200), "caractères de contrôle");
        assertEquals("", RecordRules.clean(" §a\n§b ", 200));
        assertEquals("", RecordRules.clean(null, 200));
    }

    @Test
    void uneNoteEstBornee() {
        assertEquals(200, RecordRules.clean("a".repeat(500), 200).length());
        assertEquals("abc", RecordRules.clean("abc def", 4), "pas d'espace au bout");
        String emoji = "ab😀cd";
        assertEquals("ab", RecordRules.clean(emoji, 3), "jamais une moitié de caractère");
        assertEquals("ab😀", RecordRules.clean(emoji, 4));
    }

    @Test
    void seulLeMedecinLit() {
        assertTrue(RecordRules.mayRead(role(RoleBook.DOCTOR_ROLE_ID)));
        assertFalse(RecordRules.mayRead(role(RoleBook.DEFAULT_ROLE_ID)));
        assertFalse(RecordRules.mayRead(role(RoleBook.POLICE_ROLE_ID)));
        assertFalse(RecordRules.mayRead(null));
    }

    private static Role role(String id) {
        return new Role(id, id, ChatFormatting.WHITE, true);
    }

    @Test
    void premierSecoursOuSoin() {
        assertEquals(RecordKind.FIRST_AID, RecordRules.kindOf(CareLevel.FIRST_AID));
        assertEquals(RecordKind.CARE, RecordRules.kindOf(CareLevel.MEDICAL));
        assertTrue(new RecordLine(0, 0, 0, RecordKind.NOTE, UUID.randomUUID(), "Robin", "k", List.of("secret"))
                .toString().indexOf("secret") < 0);
    }
}
