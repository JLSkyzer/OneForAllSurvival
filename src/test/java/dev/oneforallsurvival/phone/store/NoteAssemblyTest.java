package dev.oneforallsurvival.phone.store;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Le recollage d'une note envoyée en morceaux (lot T5, tâche 8). */
class NoteAssemblyTest {

    private final NoteAssembly assembly = new NoteAssembly();
    private final UUID joueur = UUID.randomUUID();
    private final UUID note = UUID.randomUUID();

    @Test
    void lesMorceauxDansLOrdreRendentLaNoteUneSeuleFois() {
        assertEquals(Optional.of("seul"), assembly.add(joueur, 1, null, 0, 1, "seul"));
        assertTrue(assembly.add(joueur, 1, note, 0, 3, "a").isEmpty());
        assertTrue(assembly.add(joueur, 1, note, 1, 3, "b").isEmpty());
        assertEquals(Optional.of("abc"), assembly.add(joueur, 1, note, 2, 3, "c"));
        assertTrue(assembly.add(joueur, 1, note, 2, 3, "c").isEmpty(), "le même morceau rejoué ne rend rien");
        assertEquals(0, assembly.pending());
    }

    @Test
    void unMorceauQuiNeSuitPasJetteLEnvoi() {
        assembly.add(joueur, 1, note, 0, 3, "a");
        assertTrue(assembly.add(joueur, 1, note, 2, 3, "c").isEmpty(), "un trou");
        assertTrue(assembly.add(joueur, 1, note, 1, 3, "b").isEmpty());
        assembly.add(joueur, 1, note, 0, 2, "a");
        assertTrue(assembly.add(joueur, 2, note, 1, 2, "b").isEmpty(), "une autre session");
        assembly.add(joueur, 1, note, 0, 2, "a");
        assertTrue(assembly.add(joueur, 1, null, 1, 2, "b").isEmpty(), "une autre note");
        assembly.add(joueur, 1, note, 0, 2, "a");
        assertTrue(assembly.add(joueur, 1, note, 1, 3, "b").isEmpty(), "un autre nombre de morceaux");
        assembly.add(joueur, 1, note, 0, 2, "a");
        assembly.drop(joueur);
        assertTrue(assembly.add(joueur, 1, note, 1, 2, "b").isEmpty(), "joueur parti");
        assertEquals(0, assembly.pending());
    }

    @Test
    void lEnvoiNeRetientJamaisPlusQueLaBorne() {
        String gros = "x".repeat(PhoneStoreActionPacket.MAX_PART);
        for (int i = 0; i < PhoneStoreActionPacket.MAX_PARTS - 1; i++) {
            assembly.add(joueur, 1, note, i, PhoneStoreActionPacket.MAX_PARTS, gros);
        }
        String rendu = assembly.add(joueur, 1, note, PhoneStoreActionPacket.MAX_PARTS - 1,
                PhoneStoreActionPacket.MAX_PARTS, gros).orElseThrow();
        assertEquals(PhoneStoreActionPacket.MAX_NOTE_RAW, rendu.length());
        assertTrue(assembly.add(joueur, 1, note, 0, PhoneStoreActionPacket.MAX_PARTS + 1, "a").isEmpty());
        assertEquals(0, assembly.pending());
    }
}
