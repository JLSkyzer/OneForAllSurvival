package dev.oneforallsurvival.phone.apps;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import org.junit.jupiter.api.Test;

/** Les notes de chaque téléphone : liées au phone_id, bornées, extraits, disque, textes masqués. */
class NotesBookTest {

    private static final UUID TEL_A = new UUID(1, 1);
    private static final UUID TEL_B = new UUID(2, 2);

    private static NotesBook.Note note(int n, String text, long at) {
        return new NotesBook.Note(new UUID(7, n), text, at);
    }

    @Test
    void chaqueTelephoneASesNotesLaPlusRecenteDAbord() {
        NotesBook book = new NotesBook();
        book.put(TEL_A, note(1, "un", 10));
        book.put(TEL_A, note(2, "deux", 20));
        book.put(TEL_B, note(3, "trois", 30));
        assertEquals(List.of("deux", "un"), book.list(TEL_A).stream().map(NotesBook.Note::text).toList());
        assertEquals(2, book.count(TEL_A));
        assertTrue(book.get(TEL_B, new UUID(7, 1)).isEmpty(), "la note d'un autre téléphone ne se lit pas");
        book.put(TEL_A, note(1, "un bis", 40));
        assertEquals(List.of("un bis", "deux"), book.list(TEL_A).stream().map(NotesBook.Note::text).toList());
        assertEquals(2, book.count(TEL_A), "réécrire ne crée pas de note");
    }

    @Test
    void supprimerEtEffacer() {
        NotesBook book = new NotesBook();
        book.put(TEL_A, note(1, "un", 10));
        assertFalse(book.remove(TEL_B, new UUID(7, 1)));
        assertTrue(book.remove(TEL_A, new UUID(7, 1)));
        assertEquals(0, book.phones(), "un téléphone sans note ne reste pas");
        book.put(TEL_A, note(1, "un", 10));
        book.put(TEL_B, note(2, "deux", 10));
        assertTrue(book.erase(TEL_A));
        assertFalse(book.erase(TEL_A));
        assertEquals(1, book.phones());
    }

    @Test
    void leNombreDeTelephonesEstBorneSansEffacerPersonne() {
        NotesBook book = new NotesBook(1);
        assertFalse(book.noRoomFor(TEL_A));
        book.put(TEL_A, note(1, "un", 10));
        assertFalse(book.noRoomFor(TEL_A), "un téléphone qui a des notes en écrit encore");
        assertTrue(book.noRoomFor(TEL_B));
    }

    @Test
    void lExtraitEstLaPremiereLigneBornee() {
        assertEquals("Courses", NotesBook.excerpt("Courses\ndu pain"));
        assertEquals(NotesBook.EXCERPT, NotesBook.excerpt("a".repeat(200)).length());
        // Jamais une demi-paire de substitution à la coupe.
        String emoji = "a".repeat(NotesBook.EXCERPT - 1) + "😀";
        assertEquals("a".repeat(NotesBook.EXCERPT - 1), NotesBook.excerpt(emoji));
    }

    @Test
    void disqueAllerRetourEtCorruption() {
        NotesBook book = new NotesBook();
        book.put(TEL_A, note(1, "un", 10));
        book.put(TEL_A, note(2, "deux", 20));
        NotesBook back = NotesBook.load(book.save(new CompoundTag()));
        assertEquals(book.list(TEL_A), back.list(TEL_A));

        CompoundTag bad = new CompoundTag();
        bad.putString("phones", "x");
        assertEquals(0, NotesBook.load(bad).phones());

        ListTag notes = new ListTag();
        notes.add(new CompoundTag());
        CompoundTag enorme = new CompoundTag();
        enorme.putUUID("id", new UUID(7, 9));
        enorme.putString("text", "x".repeat(21_000));
        enorme.putLong("at", -3);
        notes.add(enorme);
        CompoundTag phone = new CompoundTag();
        phone.putUUID("phone", TEL_A);
        phone.put("notes", notes);
        ListTag phones = new ListTag();
        phones.add(phone);
        phones.add(new CompoundTag());
        CompoundTag tag = new CompoundTag();
        tag.put("phones", phones);
        NotesBook cut = NotesBook.load(tag);
        assertEquals(1, cut.count(TEL_A));
        assertEquals(NotesBook.HARD_MAX_TEXT, cut.list(TEL_A).get(0).text().length());
        assertEquals(0, cut.list(TEL_A).get(0).at());
    }

    @Test
    void aucunTexteDansUnToString() {
        NotesBook book = new NotesBook();
        book.put(TEL_A, note(1, "mot de passe du coffre", 10));
        String all = book + " " + book.list(TEL_A);
        assertFalse(all.contains("coffre"));
        assertFalse(all.contains(TEL_A.toString()));
    }
}
