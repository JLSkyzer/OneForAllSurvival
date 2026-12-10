package dev.oneforallsurvival.medical.record;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.netty.buffer.Unpooled;
import io.netty.handler.codec.DecoderException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.network.FriendlyByteBuf;
import org.junit.jupiter.api.Test;

/** Lot M3, tâche 7 : les paquets du dossier, bornés et muets au journal ; une ligne sans l'identifiant de son auteur. */
class RecordPacketsTest {

    private static final UUID PATIENT = UUID.fromString("11111111-2222-3333-4444-555555555555");
    private static final UUID AUTEUR = UUID.fromString("99999999-8888-7777-6666-555555555555");

    private static RecordLine note(String texte) {
        return new RecordLine(5, 6, 7, RecordKind.NOTE, AUTEUR, "Robin", "record.oneforallsurvival.note",
                List.of(texte));
    }

    private static FriendlyByteBuf tampon() {
        return new FriendlyByteBuf(Unpooled.buffer());
    }

    @Test
    void unePageSeReliteSansLIdentifiantDeLAuteur() {
        FriendlyByteBuf buf = tampon();
        new RecordPackets.Open(PATIENT, "Dupont", false, 3, 1, 2, 200, true, List.of(note("secret"))).encode(buf);
        RecordPackets.Open lu = RecordPackets.Open.decode(buf);
        assertEquals(0, buf.readableBytes());
        assertEquals("Dupont", lu.name());
        assertTrue(lu.refresh() && !lu.self() && lu.total() == 3 && lu.page() == 1 && lu.pages() == 2);
        assertEquals(RecordLine.NOBODY, lu.lines().get(0).author());
        assertEquals(List.of("secret"), lu.lines().get(0).args());
        assertEquals("Robin", lu.lines().get(0).authorName());
    }

    @Test
    void lesBornesTiennent() {
        List<RecordLine> trop = new ArrayList<>();
        for (int i = 0; i < 80; i++) {
            trop.add(note("x".repeat(900)));
        }
        RecordPackets.Open o = new RecordPackets.Open(PATIENT, "n".repeat(200), false, 80, 9, 2, 9000, false, trop);
        assertEquals(RecordPackets.PAGE, o.lines().size());
        assertEquals(RecordPackets.MAX_NOTE, o.lines().get(0).args().get(0).length());
        assertEquals(RecordPackets.MAX_NAME, o.name().length());
        assertEquals(1, o.page());
        assertEquals(RecordPackets.MAX_NOTE, o.noteMax());
        assertEquals(RecordPackets.MAX_NOTE, new RecordPackets.AddNote(PATIENT, "y".repeat(900)).text().length());
        FriendlyByteBuf buf = tampon();
        buf.writeUUID(PATIENT);
        buf.writeUtf("y".repeat(501), 600);
        assertThrows(DecoderException.class, () -> RecordPackets.AddNote.decode(buf));
    }

    @Test
    void rienNiPersonneAuJournal() {
        String tout = new RecordPackets.Open(PATIENT, "Dupont", false, 1, 0, 1, 200, false, List.of(note("secret")))
                + " " + new RecordPackets.AddNote(PATIENT, "secret") + new RecordPackets.GiveCopy(PATIENT)
                + new RecordPackets.AskPage(PATIENT, 1) + new RecordPackets.Notice(PATIENT, "k")
                + new RecordSnapshot("Dupont", "Robin", 1, 2, List.of(note("secret")));
        for (String interdit : List.of("Dupont", "Robin", "secret", "11111111", "99999999")) {
            assertFalse(tout.contains(interdit), interdit + " : " + tout);
        }
    }

    @Test
    void unDelaiEstUnDelai() {
        assertFalse(RecordRules.tooSoon(null, 100, 600));
        assertTrue(RecordRules.tooSoon(100L, 100, 600));
        assertTrue(RecordRules.tooSoon(100L, 699, 600));
        assertFalse(RecordRules.tooSoon(100L, 700, 600));
        assertFalse(RecordRules.tooSoon(1000L, 10, 600), "une horloge qui recule ne bloque pas");
    }
}
