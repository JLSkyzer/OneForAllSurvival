package dev.oneforallsurvival.phone.message;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.oneforallsurvival.phone.message.PhoneMessageActionPacket.Action;
import dev.oneforallsurvival.phone.message.PhoneMessageStatePacket.Chat;
import dev.oneforallsurvival.phone.message.PhoneMessageStatePacket.Kind;
import dev.oneforallsurvival.phone.message.PhoneMessageStatePacket.Line;
import io.netty.buffer.Unpooled;
import io.netty.handler.codec.DecoderException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import org.junit.jupiter.api.Test;

/**
 * Les deux paquets de la messagerie (lot T3, tâche 10) : aller-retour, bornes à la construction (jamais un envoi que la
 * lecture refuse) et à la lecture (un paquet trafiqué ne se lit pas), {@code toString} sans numéro, nom ni texte.
 */
class PhoneMessagePacketsTest {

    private static final String NUMERO = "0612345678";
    private static final String SECRET = "rendez-vous à minuit au phare";

    private static PhoneMessageActionPacket allerRetour(PhoneMessageActionPacket packet) {
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        try {
            packet.encode(buf);
            PhoneMessageActionPacket out = PhoneMessageActionPacket.decode(buf);
            assertEquals(0, buf.readableBytes(), "octets laissés après la lecture");
            return out;
        } finally {
            buf.release();
        }
    }

    private static PhoneMessageStatePacket allerRetour(PhoneMessageStatePacket packet) {
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        try {
            packet.encode(buf);
            PhoneMessageStatePacket out = PhoneMessageStatePacket.decode(buf);
            assertEquals(0, buf.readableBytes(), "octets laissés après la lecture");
            return out;
        } finally {
            buf.release();
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Geste
    // ---------------------------------------------------------------------------------------------

    @Test
    void chaqueGesteFaitLAllerRetour() {
        for (Action action : Action.values()) {
            PhoneMessageActionPacket geste = new PhoneMessageActionPacket(7, action, NUMERO, SECRET);
            assertEquals(geste, allerRetour(geste), action.name());
        }
        PhoneMessageActionPacket borne = new PhoneMessageActionPacket(Integer.MAX_VALUE, Action.SEND,
                "1".repeat(PhoneMessageActionPacket.MAX_NUMBER), "é".repeat(MessageRules.MAX_TEXT));
        assertEquals(borne, allerRetour(borne));
        PhoneMessageActionPacket nuls = new PhoneMessageActionPacket(1, Action.LIST, null, null);
        assertEquals("", nuls.number());
        assertEquals("", nuls.text());
        assertEquals(280, PhoneMessageActionPacket.MAX_TEXT);
        assertEquals(32, PhoneMessageActionPacket.MAX_NUMBER);
    }

    /** Un texte trop long est coupé à la construction, sans jamais couper un caractère en deux. */
    @Test
    void unGesteTropLongEstCoupeALaConstruction() {
        PhoneMessageActionPacket long_ = new PhoneMessageActionPacket(1, Action.SEND, "1".repeat(500),
                "x".repeat(MessageRules.MAX_TEXT + 40));
        assertEquals(PhoneMessageActionPacket.MAX_NUMBER, long_.number().length());
        assertEquals(MessageRules.MAX_TEXT, long_.text().length());
        assertEquals(long_, allerRetour(long_));
        // 279 caractères puis un emoji (deux unités) : l'emoji tomberait à cheval sur la borne, il ne part pas à moitié.
        PhoneMessageActionPacket emoji = new PhoneMessageActionPacket(1, Action.SEND, NUMERO,
                "a".repeat(MessageRules.MAX_TEXT - 1) + "😀");
        assertEquals("a".repeat(MessageRules.MAX_TEXT - 1), emoji.text());
        assertEquals(emoji, allerRetour(emoji));
    }

    @Test
    void unGesteTrafiqueNeSeLitPas() {
        FriendlyByteBuf trop = new FriendlyByteBuf(Unpooled.buffer());
        try {
            trop.writeVarInt(1);
            trop.writeByte(Action.SEND.ordinal());
            trop.writeUtf(NUMERO);
            trop.writeUtf("x".repeat(MessageRules.MAX_TEXT + 1), 1000);
            assertThrows(DecoderException.class, () -> PhoneMessageActionPacket.decode(trop));
        } finally {
            trop.release();
        }
        FriendlyByteBuf numeroLong = new FriendlyByteBuf(Unpooled.buffer());
        try {
            numeroLong.writeVarInt(1);
            numeroLong.writeByte(Action.OPEN.ordinal());
            numeroLong.writeUtf("1".repeat(PhoneMessageActionPacket.MAX_NUMBER + 1), 1000);
            numeroLong.writeUtf("");
            assertThrows(DecoderException.class, () -> PhoneMessageActionPacket.decode(numeroLong));
        } finally {
            numeroLong.release();
        }
        FriendlyByteBuf inconnu = new FriendlyByteBuf(Unpooled.buffer());
        try {
            inconnu.writeVarInt(1);
            inconnu.writeByte(Action.values().length);
            inconnu.writeUtf("");
            inconnu.writeUtf("");
            assertThrows(DecoderException.class, () -> PhoneMessageActionPacket.decode(inconnu));
        } finally {
            inconnu.release();
        }
    }

    @Test
    void unGesteSansActionEstRefuse() {
        assertThrows(IllegalArgumentException.class, () -> new PhoneMessageActionPacket(1, null, "", ""));
    }

    @Test
    void leToStringDUnGesteMasqueNumeroEtTexte() {
        String s = new PhoneMessageActionPacket(3, Action.SEND, NUMERO, SECRET).toString();
        assertFalse(s.contains(NUMERO) || s.contains("minuit") || s.contains(SECRET), s);
        assertTrue(s.contains("SEND") && s.contains("session=3"), s);
    }

    // ---------------------------------------------------------------------------------------------
    // État
    // ---------------------------------------------------------------------------------------------

    private static Chat chat(int i) {
        return new Chat("06" + String.format("%08d", i), i % 2 == 0 ? "Maman" : "", "Salut " + i, 1_000L + i,
                i % 2 == 0, i % 3 == 0, i % 5);
    }

    @Test
    void laListeFaitLAllerRetour() {
        List<Chat> chats = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            chats.add(chat(i));
        }
        PhoneMessageStatePacket liste = PhoneMessageStatePacket.list(chats);
        PhoneMessageStatePacket relu = allerRetour(liste);
        assertEquals(Kind.LIST, relu.kind());
        assertEquals(chats, relu.chats());
        assertEquals(liste, relu);
    }

    @Test
    void leFilFaitLAllerRetour() {
        List<Line> lines = List.of(
                new Line(UUID.randomUUID(), false, "Bonjour\nça va ?", 5L, false),
                new Line(UUID.randomUUID(), true, "😀 oui", 6L, false),
                new Line(UUID.randomUUID(), true, "x".repeat(MessageRules.MAX_TEXT), 7L, true));
        PhoneMessageStatePacket fil = PhoneMessageStatePacket.thread(NUMERO, "Maman", lines);
        PhoneMessageStatePacket relu = allerRetour(fil);
        assertEquals(Kind.THREAD, relu.kind());
        assertEquals(NUMERO, relu.number());
        assertEquals("Maman", relu.name());
        assertEquals(lines, relu.lines());
    }

    @Test
    void lIssueEtLaSaisieFontLAllerRetour() {
        for (MessageService.Outcome outcome : MessageService.Outcome.values()) {
            PhoneMessageStatePacket issue = PhoneMessageStatePacket.outcome(NUMERO,
                    new MessageService.Send(outcome, Component.translatable("message.oneforallsurvival.message.full")));
            PhoneMessageStatePacket relu = allerRetour(issue);
            assertEquals(Kind.OUTCOME, relu.kind());
            assertEquals(outcome, relu.outcome(), outcome.name());
            assertEquals(NUMERO, relu.number());
            assertEquals(issue.message(), relu.message());
        }
        PhoneMessageStatePacket sans = allerRetour(
                PhoneMessageStatePacket.outcome(NUMERO, new MessageService.Send(MessageService.Outcome.DELIVERED, null)));
        assertEquals(Component.empty(), sans.message());
        PhoneMessageStatePacket ecrit = allerRetour(PhoneMessageStatePacket.typing(NUMERO, "Maman"));
        assertEquals(Kind.TYPING, ecrit.kind());
        assertEquals(NUMERO, ecrit.number());
        assertEquals("Maman", ecrit.name());
    }

    /** Les listes sont bornées dès la construction : jamais un envoi que la lecture refuse. */
    @Test
    void lesListesSontBorneesALaConstruction() {
        List<Chat> beaucoup = new ArrayList<>();
        for (int i = 0; i < MessageRules.MAX_CONVERSATIONS + 20; i++) {
            beaucoup.add(chat(i));
        }
        PhoneMessageStatePacket liste = PhoneMessageStatePacket.list(beaucoup);
        assertEquals(MessageRules.MAX_CONVERSATIONS, liste.chats().size());
        assertEquals(liste, allerRetour(liste));

        List<Line> lines = new ArrayList<>();
        for (int i = 0; i < MessageRules.MAX_MESSAGES + 30; i++) {
            lines.add(new Line(UUID.randomUUID(), i % 2 == 0, "m" + i, i, false));
        }
        PhoneMessageStatePacket fil = PhoneMessageStatePacket.thread(NUMERO, "x".repeat(200), lines);
        assertEquals(MessageRules.MAX_MESSAGES, fil.lines().size());
        // Un fil trop long perd ses plus anciens messages : le dernier reste.
        assertEquals("m" + (MessageRules.MAX_MESSAGES + 29), fil.lines().get(fil.lines().size() - 1).text());
        assertEquals(PhoneMessageStatePacket.MAX_NAME, fil.name().length());
        assertEquals(fil, allerRetour(fil));

        Chat longue = new Chat(NUMERO, "n".repeat(100), "p".repeat(500), -5L, false, false, 99999);
        assertEquals(PhoneMessageStatePacket.MAX_NAME, longue.name().length());
        assertEquals(PhoneMessageStatePacket.MAX_PREVIEW, longue.preview().length());
        assertEquals(0L, longue.atMillis());
        assertEquals(MessageRules.MAX_MESSAGES, longue.unread());
        Line trop = new Line(UUID.randomUUID(), true, "y".repeat(900), 1L, false);
        assertEquals(MessageRules.MAX_TEXT, trop.text().length());
    }

    @Test
    void unEtatTrafiqueNeSeLitPas() {
        FriendlyByteBuf genre = new FriendlyByteBuf(Unpooled.buffer());
        try {
            genre.writeByte(Kind.values().length);
            assertThrows(DecoderException.class, () -> PhoneMessageStatePacket.decode(genre));
        } finally {
            genre.release();
        }
        FriendlyByteBuf liste = new FriendlyByteBuf(Unpooled.buffer());
        try {
            liste.writeByte(Kind.LIST.ordinal());
            liste.writeVarInt(MessageRules.MAX_CONVERSATIONS + 1);
            assertThrows(DecoderException.class, () -> PhoneMessageStatePacket.decode(liste));
        } finally {
            liste.release();
        }
        FriendlyByteBuf fil = new FriendlyByteBuf(Unpooled.buffer());
        try {
            fil.writeByte(Kind.THREAD.ordinal());
            fil.writeUtf(NUMERO);
            fil.writeUtf("");
            fil.writeVarInt(MessageRules.MAX_MESSAGES + 1);
            assertThrows(DecoderException.class, () -> PhoneMessageStatePacket.decode(fil));
        } finally {
            fil.release();
        }
        FriendlyByteBuf negatif = new FriendlyByteBuf(Unpooled.buffer());
        try {
            negatif.writeByte(Kind.LIST.ordinal());
            negatif.writeVarInt(-1);
            assertThrows(DecoderException.class, () -> PhoneMessageStatePacket.decode(negatif));
        } finally {
            negatif.release();
        }
        FriendlyByteBuf issue = new FriendlyByteBuf(Unpooled.buffer());
        try {
            issue.writeByte(Kind.OUTCOME.ordinal());
            issue.writeUtf(NUMERO);
            issue.writeByte(MessageService.Outcome.values().length);
            assertThrows(DecoderException.class, () -> PhoneMessageStatePacket.decode(issue));
        } finally {
            issue.release();
        }
    }

    @Test
    void leToStringDUnEtatNeMontreQueDesTailles() {
        PhoneMessageStatePacket fil = PhoneMessageStatePacket.thread(NUMERO, "Maman",
                List.of(new Line(UUID.randomUUID(), true, SECRET, 1L, false)));
        String s = fil.toString();
        assertFalse(s.contains(NUMERO) || s.contains("Maman") || s.contains("minuit"), s);
        assertTrue(s.contains("lines=1"), s);
        PhoneMessageStatePacket liste = PhoneMessageStatePacket.list(List.of(chat(2)));
        assertFalse(liste.toString().contains("Salut") || liste.toString().contains("Maman"), liste.toString());
        PhoneMessageStatePacket issue = PhoneMessageStatePacket.outcome(NUMERO, new MessageService.Send(
                MessageService.Outcome.UNDELIVERED, Component.translatable("message.oneforallsurvival.message.full")));
        assertTrue(issue.toString().contains("message.oneforallsurvival.message.full"), issue.toString());
        assertFalse(issue.toString().contains(NUMERO), issue.toString());
    }


    // ---------------------------------------------------------------------------------------------
    // Photos (lot T4, tâche 7)
    // ---------------------------------------------------------------------------------------------

    @Test
    void envoyerUnePhotoFaitLAllerRetourEtSeulCeGestePorteUnePhoto() {
        UUID photo = UUID.randomUUID();
        PhoneMessageActionPacket envoi = new PhoneMessageActionPacket(4, Action.SEND_PHOTO, NUMERO, SECRET, photo);
        assertEquals(envoi, allerRetour(envoi));
        assertEquals(photo, allerRetour(envoi).photo());
        PhoneMessageActionPacket sansLegende = new PhoneMessageActionPacket(4, Action.SEND_PHOTO, NUMERO, "", photo);
        assertEquals(sansLegende, allerRetour(sansLegende));
        // Un autre geste ne porte jamais de photo, même si on lui en passe une.
        assertEquals(null, new PhoneMessageActionPacket(4, Action.SEND, NUMERO, SECRET, photo).photo());
        assertEquals(null, new PhoneMessageActionPacket(4, Action.LIST, "", "", photo).photo());
        // Le geste sans photo (anciens appelants) garde son sens.
        assertEquals(null, new PhoneMessageActionPacket(4, Action.SEND, NUMERO, SECRET).photo());
    }

    @Test
    void leToStringDUnGestePhotoMasqueTout() {
        UUID photo = UUID.randomUUID();
        String s = new PhoneMessageActionPacket(3, Action.SEND_PHOTO, NUMERO, SECRET, photo).toString();
        assertFalse(s.contains(NUMERO) || s.contains(SECRET) || s.contains(photo.toString()), s);
        assertTrue(s.contains("SEND_PHOTO") && s.contains("photo=***"), s);
    }

    @Test
    void uneLigneAvecPhotoFaitLAllerRetourEtSonToStringNeDitPasLIdentifiant() {
        UUID photo = UUID.randomUUID();
        List<Line> lignes = List.of(
                new Line(UUID.randomUUID(), true, "", 5L, false, photo, false),
                new Line(UUID.randomUUID(), false, "regarde", 6L, false, UUID.randomUUID(), true),
                new Line(UUID.randomUUID(), false, "sans photo", 7L, false));
        PhoneMessageStatePacket fil = PhoneMessageStatePacket.thread(NUMERO, "Maman", lignes);
        PhoneMessageStatePacket relu = allerRetour(fil);
        assertEquals(fil.lines(), relu.lines());
        assertEquals(photo, relu.lines().get(0).photo());
        assertFalse(relu.lines().get(0).photoGone());
        assertTrue(relu.lines().get(1).photoGone());
        assertEquals(null, relu.lines().get(2).photo());
        assertFalse(fil.toString().contains(photo.toString()), fil.toString());
        // Sans photo, « retirée » ne veut rien dire : jamais vrai.
        assertFalse(new Line(UUID.randomUUID(), true, "x", 1L, false, null, true).photoGone());
    }

    @Test
    void laListeDitSiLeDernierMessageEstUnePhoto() {
        Chat photo = new Chat(NUMERO, "Maman", "", 9L, true, false, 0, true);
        PhoneMessageStatePacket liste = PhoneMessageStatePacket.list(List.of(photo, chat(1)));
        PhoneMessageStatePacket relue = allerRetour(liste);
        assertEquals(liste.chats(), relue.chats());
        assertTrue(relue.chats().get(0).photo());
        assertFalse(relue.chats().get(1).photo());
    }

    @Test
    void lIssueSansPhotoEstUneIssueDeLEnumeration() {
        PhoneMessageStatePacket issue = PhoneMessageStatePacket.outcome(NUMERO,
                new MessageService.Send(MessageService.Outcome.NO_PHOTO, Component.literal("x")));
        assertEquals(MessageService.Outcome.NO_PHOTO, allerRetour(issue).outcome());
        assertEquals(Kind.OUTCOME, allerRetour(issue).kind());
    }
}
