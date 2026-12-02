package dev.oneforallsurvival.phone.message;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.oneforallsurvival.phone.message.Message.Direction;
import dev.oneforallsurvival.phone.message.Message.Status;
import dev.oneforallsurvival.phone.message.PhoneMessages.Conversation;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import org.junit.jupiter.api.Test;

/** Les conversations d'une carte SIM. NBT seulement, pas de monde. */
class PhoneMessagesTest {

    private static final UUID SIM = uuid(1);
    private static final UUID OTHER = uuid(2);
    private static final String ALICE = "0611111111";
    private static final String BOB = "0622222222";

    private static UUID uuid(int n) {
        return UUID.fromString(String.format(Locale.ROOT, "00000000-0000-0000-0000-%012d", n));
    }

    private static String number(int n) {
        return String.format(Locale.ROOT, "06%08d", n);
    }

    private static Message in(String text, long at) {
        return new Message(UUID.randomUUID(), Direction.IN, text, at, Status.SENT);
    }

    private static Message out(String text, long at) {
        return new Message(UUID.randomUUID(), Direction.OUT, text, at, Status.SENT);
    }

    private static PhoneMessages reload(PhoneMessages messages) {
        return PhoneMessages.load(messages.save(new CompoundTag()));
    }

    private static List<String> numbers(PhoneMessages messages, UUID simId) {
        return messages.conversations(simId).stream().map(Conversation::number).toList();
    }

    // ---------------------------------------------------------------------------------------------
    // Lecture, tri, non lus
    // ---------------------------------------------------------------------------------------------

    @Test
    void uneCarteInconnueAUneMessagerieVide() {
        PhoneMessages messages = new PhoneMessages();
        assertEquals(List.of(), messages.conversations(SIM));
        assertEquals(List.of(), messages.thread(SIM, ALICE));
        assertEquals(0, messages.unread(SIM));
        assertEquals(0, messages.unread(SIM, ALICE));
        assertFalse(messages.delete(SIM, ALICE));
        assertFalse(messages.resendable(SIM, ALICE, UUID.randomUUID()));
    }

    @Test
    void lesConversationsVontDuPlusRecentAuPlusAncien() {
        PhoneMessages messages = new PhoneMessages();
        assertTrue(messages.add(SIM, ALICE, in("a1", 1_000), true));
        assertTrue(messages.add(SIM, BOB, in("b1", 3_000), true));
        assertTrue(messages.add(SIM, number(33), in("c1", 2_000), true));
        assertEquals(List.of(BOB, number(33), ALICE), numbers(messages, SIM));
        // Un message plus récent remonte sa conversation en tête.
        assertTrue(messages.add(SIM, ALICE, out("a2", 4_000), false));
        assertEquals(List.of(ALICE, BOB, number(33)), numbers(messages, SIM));
        assertEquals("a2", messages.conversations(SIM).get(0).last().text());
    }

    @Test
    void aInstantEgalLaDerniereEcriteEstEnTete() {
        PhoneMessages messages = new PhoneMessages();
        messages.add(SIM, ALICE, in("x", 5_000), true);
        messages.add(SIM, BOB, in("y", 5_000), true);
        assertEquals(List.of(BOB, ALICE), numbers(messages, SIM));
        messages.add(SIM, ALICE, in("z", 5_000), true);
        assertEquals(List.of(ALICE, BOB), numbers(messages, SIM));
    }

    @Test
    void unFilSeLitDuPlusAncienAuPlusRecentAvecOuSansEspaces() {
        PhoneMessages messages = new PhoneMessages();
        messages.add(SIM, ALICE, in("un", 1), true);
        messages.add(SIM, ALICE, out("deux", 2), false);
        messages.add(SIM, ALICE, in("trois", 3), true);
        assertEquals(List.of("un", "deux", "trois"),
                messages.thread(SIM, "06 11 11 11 11").stream().map(Message::text).toList());
        assertEquals(List.of(), messages.thread(SIM, BOB));
        assertEquals(List.of(), messages.thread(OTHER, ALICE));
    }

    @Test
    void lesNonLusSeComptentParConversationEtEnTout() {
        PhoneMessages messages = new PhoneMessages();
        messages.add(SIM, ALICE, in("a", 1), true);
        messages.add(SIM, ALICE, in("b", 2), true);
        messages.add(SIM, ALICE, out("moi", 3), false);
        messages.add(SIM, BOB, in("c", 4), true);
        assertEquals(2, messages.unread(SIM, ALICE));
        assertEquals(1, messages.unread(SIM, BOB));
        assertEquals(3, messages.unread(SIM));
        assertEquals(0, messages.unread(OTHER));
        assertEquals(2, messages.conversations(SIM).stream().filter(c -> c.number().equals(ALICE)).findFirst()
                .orElseThrow().unread());
    }

    @Test
    void marquerLuRemetLaConversationAZeroSansToucherLesAutres() {
        PhoneMessages messages = new PhoneMessages();
        messages.add(SIM, ALICE, in("a", 1), true);
        messages.add(SIM, BOB, in("b", 2), true);
        messages.markRead(SIM, "06 11 11 11 11");
        assertEquals(0, messages.unread(SIM, ALICE));
        assertEquals(1, messages.unread(SIM, BOB));
        assertEquals(1, messages.unread(SIM));
        // Sans conversation, rien ne casse.
        messages.markRead(SIM, number(9));
        messages.markRead(OTHER, ALICE);
    }

    @Test
    void effacerUneConversationLaRetireEtLeNumeroSecritAvecOuSansEspaces() {
        PhoneMessages messages = new PhoneMessages();
        messages.add(SIM, ALICE, in("a", 1), true);
        messages.add(SIM, BOB, in("b", 2), true);
        assertTrue(messages.delete(SIM, "06 11 11 11 11"));
        assertEquals(List.of(BOB), numbers(messages, SIM));
        assertFalse(messages.delete(SIM, ALICE));
        assertFalse(messages.delete(SIM, "pas un numero"));
        assertTrue(messages.delete(SIM, BOB));
        assertEquals(List.of(), messages.conversations(SIM));
    }

    // ---------------------------------------------------------------------------------------------
    // Plafonds
    // ---------------------------------------------------------------------------------------------

    @Test
    void auPlafondDeMessagesLePlusAncienTombe() {
        PhoneMessages messages = new PhoneMessages();
        for (int i = 1; i <= MessageRules.MAX_MESSAGES; i++) {
            messages.add(SIM, ALICE, in("m" + i, i), true);
        }
        assertEquals(200, messages.thread(SIM, ALICE).size());
        assertEquals("m1", messages.thread(SIM, ALICE).get(0).text());
        assertEquals(200, messages.unread(SIM, ALICE));
        // Le 201e fait tomber le premier ; les non lus restent plafonnés par le fil.
        messages.add(SIM, ALICE, in("m201", 201), true);
        assertEquals(200, messages.thread(SIM, ALICE).size());
        assertEquals("m2", messages.thread(SIM, ALICE).get(0).text());
        assertEquals("m201", messages.thread(SIM, ALICE).get(199).text());
        assertEquals(200, messages.unread(SIM, ALICE));
        messages.add(SIM, ALICE, in("m202", 202), true);
        assertEquals("m3", messages.thread(SIM, ALICE).get(0).text());
    }

    @Test
    void auPlafondDeConversationsUnEnvoiEstRefuseEtUneReceptionFaitTomberLaPlusAncienneLue() {
        PhoneMessages messages = new PhoneMessages();
        for (int i = 1; i <= MessageRules.MAX_CONVERSATIONS; i++) {
            assertTrue(messages.add(SIM, number(i), out("m" + i, i * 10L), false), "conversation " + i);
        }
        assertEquals(50, messages.conversations(SIM).size());
        // Le 51e correspondant : un message envoyé est refusé, rien ne change.
        assertEquals(PhoneMessages.Room.CONVERSATIONS_FULL, messages.room(SIM, number(99), Direction.OUT));
        assertFalse(messages.add(SIM, number(99), out("refus", 1_000), false));
        assertEquals(50, messages.conversations(SIM).size());
        assertEquals(List.of(), messages.thread(SIM, number(99)));
        // Une conversation existante reste ouverte.
        assertEquals(PhoneMessages.Room.YES, messages.room(SIM, number(7), Direction.OUT));
        assertTrue(messages.add(SIM, number(7), out("encore", 2_000), false));
        // Reçu d'un 51e : la plus ancienne des lues tombe (la conversation 1, dont le dernier message est à 10).
        assertEquals(PhoneMessages.Room.YES, messages.room(SIM, number(99), Direction.IN));
        assertTrue(messages.add(SIM, number(99), in("accueilli", 3_000), true));
        assertEquals(50, messages.conversations(SIM).size());
        assertEquals(List.of(), messages.thread(SIM, number(1)));
        assertEquals(1, messages.thread(SIM, number(99)).size());
        assertEquals(1, messages.unread(SIM));
    }

    @Test
    void auPlafondUneConversationNonLueEstGardeeTantQuUneLueExiste() {
        PhoneMessages messages = new PhoneMessages();
        for (int i = 1; i <= MessageRules.MAX_CONVERSATIONS; i++) {
            messages.add(SIM, number(i), in("m" + i, i * 10L), true);
        }
        // Toutes non lues : la plus ancienne tombe quand même ; on en lit une plus récente, c'est elle qui part ensuite.
        messages.markRead(SIM, number(20));
        assertTrue(messages.add(SIM, number(99), in("neuf", 9_000), true));
        assertEquals(List.of(), messages.thread(SIM, number(20)));
        assertEquals(1, messages.thread(SIM, number(2)).size());
    }

    @Test
    void auPlafondDeCartesLesCartesMortesSontOublieesJamaisLesVivantes() {
        Set<UUID> vivantes = new HashSet<>();
        PhoneMessages messages = new PhoneMessages(vivantes::contains);
        // Une carte inconnue du registre ne reçoit pas de conversation neuve.
        assertEquals(PhoneMessages.Room.DEAD_CARD, messages.room(uuid(100), ALICE, Direction.IN));
        assertFalse(messages.add(uuid(100), ALICE, in("non", 1), true));
        for (int i = 0; i < MessageRules.MAX_BOOKS; i++) {
            vivantes.add(uuid(1_000 + i));
            assertTrue(messages.add(uuid(1_000 + i), ALICE, in("m", i), true), "carte " + i);
        }
        vivantes.add(uuid(9_999));
        // Toutes vivantes, le serveur est plein.
        assertEquals(PhoneMessages.Room.SERVER_FULL, messages.room(uuid(9_999), ALICE, Direction.IN));
        assertFalse(messages.add(uuid(9_999), ALICE, in("non", 1), true));
        // Une carte morte libère sa place ; les vivantes gardent la leur.
        vivantes.remove(uuid(1_000));
        assertTrue(messages.add(uuid(9_999), ALICE, in("oui", 2), true));
        assertEquals(List.of(), messages.conversations(uuid(1_000)));
        assertEquals(1, messages.conversations(uuid(1_001)).size());
        // Sous le plafond, une carte morte garde ses conversations.
        PhoneMessages sous = new PhoneMessages(vivantes::contains);
        vivantes.add(uuid(5));
        sous.add(uuid(5), ALICE, in("garde", 1), true);
        vivantes.remove(uuid(5));
        assertEquals(1, sous.conversations(uuid(5)).size());
        // Comme un carnet existant, elle s'écrit encore ; ce sont ses cartes sœurs neuves, sans rien, qui sont refusées.
        assertTrue(sous.add(uuid(5), ALICE, in("suite", 2), true));
        assertEquals(PhoneMessages.Room.DEAD_CARD, sous.room(uuid(6), ALICE, Direction.IN));
    }

    @Test
    void unNumeroQuiNEstPasUnNumeroDeCarteNEstPasAccepte() {
        PhoneMessages messages = new PhoneMessages();
        assertFalse(messages.add(SIM, "abc", in("x", 1), true));
        assertFalse(messages.add(SIM, "0711111111", in("x", 1), true));
        assertFalse(messages.add(SIM, null, in("x", 1), true));
        assertEquals(List.of(), messages.conversations(SIM));
        assertFalse(messages.isDirty());
    }

    // ---------------------------------------------------------------------------------------------
    // Renvoi
    // ---------------------------------------------------------------------------------------------

    @Test
    void seuleUnMessageEnvoyeNonDistribueSeRenvoie() {
        PhoneMessages messages = new PhoneMessages();
        Message perdu = new Message(UUID.randomUUID(), Direction.OUT, "perdu", 1, Status.UNDELIVERED);
        Message parti = out("parti", 2);
        Message recu = in("recu", 3);
        messages.add(SIM, ALICE, perdu, false);
        messages.add(SIM, ALICE, parti, false);
        messages.add(SIM, ALICE, recu, true);
        assertTrue(messages.resendable(SIM, ALICE, perdu.id()));
        assertTrue(messages.resendable(SIM, "06 11 11 11 11", perdu.id()));
        assertFalse(messages.resendable(SIM, ALICE, parti.id()));
        assertFalse(messages.resendable(SIM, ALICE, recu.id()));
        assertFalse(messages.resendable(SIM, BOB, perdu.id()));
        assertFalse(messages.resendable(OTHER, ALICE, perdu.id()));
        assertFalse(messages.resendable(SIM, ALICE, UUID.randomUUID()));
    }

    @Test
    void retirerUnMessageGardeLesNonLusJustes() {
        PhoneMessages messages = new PhoneMessages();
        Message ancien = new Message(UUID.randomUUID(), Direction.OUT, "perdu", 1, Status.UNDELIVERED);
        Message lu = in("lu", 2);
        Message neuf = in("neuf", 3);
        messages.add(SIM, ALICE, ancien, false);
        messages.add(SIM, ALICE, lu, true);
        messages.add(SIM, ALICE, neuf, true);
        assertEquals(2, messages.unread(SIM, ALICE));
        // Retirer un message ancien non lu... ici le premier est envoyé : les deux non lus restent.
        assertTrue(messages.remove(SIM, ALICE, ancien.id()));
        assertEquals(2, messages.unread(SIM, ALICE));
        // Retirer un non lu en retire un du compte.
        assertTrue(messages.remove(SIM, ALICE, lu.id()));
        assertEquals(1, messages.unread(SIM, ALICE));
        assertFalse(messages.remove(SIM, ALICE, lu.id()));
        // Le dernier message emporte la conversation.
        assertTrue(messages.remove(SIM, ALICE, neuf.id()));
        assertEquals(List.of(), messages.conversations(SIM));
    }

    /**
     * Trouvé par l'essai de bout en bout sur serveur dédié (lot T3, tâche 11) : un message reçu non lu, puis une réponse non
     * distribuée ; la renvoyer la retire puis la range de nouveau, et le message reçu ne doit pas devenir « lu » pour autant
     * (les non lus sont les derniers messages reçus, pas les derniers messages du fil).
     */
    @Test
    void retirerSonPropreMessageNeLitPasUnMessageRecu() {
        PhoneMessages messages = new PhoneMessages();
        Message premier = out("un", 1);
        Message recu = in("deux", 2);
        Message perdu = new Message(UUID.randomUUID(), Direction.OUT, "trois", 3, Status.UNDELIVERED);
        messages.add(SIM, ALICE, premier, false);
        messages.add(SIM, ALICE, recu, true);
        messages.add(SIM, ALICE, perdu, false);
        assertEquals(1, messages.unread(SIM, ALICE));
        assertTrue(messages.remove(SIM, ALICE, perdu.id()));
        assertEquals(1, messages.unread(SIM, ALICE), "le message reçu reste non lu");
        // Un message reçu retiré en laisse un de moins ; l'ancien, déjà lu, n'en retire aucun.
        Message ancienLu = in("ancien", 0);
        PhoneMessages autre = new PhoneMessages();
        autre.add(SIM, ALICE, ancienLu, false);
        autre.add(SIM, ALICE, in("neuf", 5), true);
        assertTrue(autre.remove(SIM, ALICE, ancienLu.id()));
        assertEquals(1, autre.unread(SIM, ALICE), "retirer un message déjà lu ne change pas les non lus");
    }

    // ---------------------------------------------------------------------------------------------
    // Sauvegarde
    // ---------------------------------------------------------------------------------------------

    @Test
    void ceQuOnEcritSeRelitTelQuel() {
        PhoneMessages messages = new PhoneMessages();
        Message m1 = new Message(UUID.randomUUID(), Direction.OUT, "perdu\nsur deux lignes", 1_000, Status.UNDELIVERED);
        Message m2 = in("reçu, à l'été", 2_000);
        messages.add(SIM, ALICE, m1, false);
        messages.add(SIM, ALICE, m2, true);
        messages.add(SIM, BOB, in("autre", 3_000), true);
        messages.add(OTHER, ALICE, out("ailleurs", 4_000), false);

        PhoneMessages back = reload(messages);
        assertEquals(messages.thread(SIM, ALICE), back.thread(SIM, ALICE));
        assertEquals(List.of(m1, m2), back.thread(SIM, ALICE));
        assertEquals(numbers(messages, SIM), numbers(back, SIM));
        assertEquals(1, back.unread(SIM, ALICE));
        assertEquals(2, back.unread(SIM));
        assertEquals(1, back.conversations(OTHER).size());
        assertTrue(back.resendable(SIM, ALICE, m1.id()));
        assertEquals(Status.UNDELIVERED, back.thread(SIM, ALICE).get(0).status());
        // L'ordre de départage survit à la relecture.
        assertEquals(numbers(messages, SIM), List.of(BOB, ALICE));
    }

    @Test
    void lAjoutApresRelectureContinueLeFil() {
        PhoneMessages messages = new PhoneMessages();
        messages.add(SIM, ALICE, in("a", 5_000), true);
        messages.add(SIM, BOB, in("b", 5_000), true);
        PhoneMessages back = reload(messages);
        back.add(SIM, ALICE, in("c", 5_000), true);
        assertEquals(List.of(ALICE, BOB), numbers(back, SIM));
    }

    @Test
    void unNbtVideOuHorsFormeDonneUneMessagerieVide() {
        assertEquals(List.of(), PhoneMessages.load(new CompoundTag()).conversations(SIM));
        CompoundTag tag = new CompoundTag();
        tag.put("books", StringTag.valueOf("pas une liste"));
        assertEquals(List.of(), PhoneMessages.load(tag).conversations(SIM));
        tag = new CompoundTag();
        ListTag books = new ListTag();
        books.add(new CompoundTag());
        tag.put("books", books);
        assertEquals(List.of(), PhoneMessages.load(tag).conversations(SIM));
    }

    @Test
    void lesEntreesIllisiblesSontIgnoreesLesBonnesGardees() {
        PhoneMessages messages = new PhoneMessages();
        Message bon = in("bon", 1);
        messages.add(SIM, ALICE, bon, true);
        CompoundTag tag = messages.save(new CompoundTag());
        CompoundTag book = tag.getList("books", Tag.TAG_COMPOUND).getCompound(0);
        CompoundTag thread = book.getList("threads", Tag.TAG_COMPOUND).getCompound(0);
        ListTag lines = thread.getList("messages", Tag.TAG_COMPOUND);
        // Chaque ligne cassée d'une autre façon.
        CompoundTag sansId = bon.save();
        sansId.remove("idMost");
        sansId.remove("idLeast");
        sansId.remove("id");
        lines.add(sansId);
        CompoundTag mauvaisSens = bon.save();
        mauvaisSens.putString("dir", "SIDEWAYS");
        lines.add(mauvaisSens);
        CompoundTag mauvaisEtat = bon.save();
        mauvaisEtat.putString("status", "LOST");
        lines.add(mauvaisEtat);
        CompoundTag sansDate = bon.save();
        sansDate.remove("at");
        lines.add(sansDate);
        CompoundTag dateTexte = bon.save();
        dateTexte.put("at", StringTag.valueOf("hier"));
        lines.add(dateTexte);
        CompoundTag vide = bon.save();
        vide.putString("text", "   ");
        lines.add(vide);
        CompoundTag trop = bon.save();
        trop.putString("text", "a".repeat(MessageRules.MAX_TEXT + 1));
        lines.add(trop);
        CompoundTag couleur = bon.save();
        couleur.putString("text", "§cbonjour");
        lines.add(couleur);
        CompoundTag texteNumerique = bon.save();
        texteNumerique.put("text", IntTag.valueOf(5));
        lines.add(texteNumerique);
        lines.add(new CompoundTag());
        // Une conversation au numéro faux, une carte sans identifiant.
        ListTag threads = book.getList("threads", Tag.TAG_COMPOUND);
        CompoundTag mauvaisNumero = thread.copy();
        mauvaisNumero.putString("number", "06 11 11 11 11");
        threads.add(mauvaisNumero);
        CompoundTag autreNumero = thread.copy();
        autreNumero.putString("number", "0511111111");
        threads.add(autreNumero);
        tag.getList("books", Tag.TAG_COMPOUND).add(new CompoundTag());

        PhoneMessages back = PhoneMessages.load(tag);
        assertEquals(List.of(bon), back.thread(SIM, ALICE));
        assertEquals(1, back.conversations(SIM).size());
        assertEquals(1, back.unread(SIM));
    }

    @Test
    void unNombreDeNonLusAbsurdeEstRamene() {
        PhoneMessages messages = new PhoneMessages();
        messages.add(SIM, ALICE, in("a", 1), true);
        CompoundTag tag = messages.save(new CompoundTag());
        CompoundTag thread = tag.getList("books", Tag.TAG_COMPOUND).getCompound(0)
                .getList("threads", Tag.TAG_COMPOUND).getCompound(0);
        thread.putInt("unread", 1_000_000);
        assertEquals(1, PhoneMessages.load(tag).unread(SIM));
        thread.putInt("unread", -5);
        assertEquals(0, PhoneMessages.load(tag).unread(SIM));
    }

    @Test
    void uneRelectureBorneLesFilsLesConversationsEtLesCartes() {
        // Un fichier qui dépasse les plafonds (écrit à la main) : lu borné, le plus récent gardé.
        PhoneMessages grand = new PhoneMessages();
        for (int i = 1; i <= MessageRules.MAX_MESSAGES; i++) {
            grand.add(SIM, ALICE, in("m" + i, i), false);
        }
        CompoundTag tag = grand.save(new CompoundTag());
        CompoundTag thread = tag.getList("books", Tag.TAG_COMPOUND).getCompound(0)
                .getList("threads", Tag.TAG_COMPOUND).getCompound(0);
        ListTag lines = thread.getList("messages", Tag.TAG_COMPOUND);
        for (int i = 201; i <= 260; i++) {
            lines.add(in("m" + i, i).save());
        }
        PhoneMessages back = PhoneMessages.load(tag);
        assertEquals(200, back.thread(SIM, ALICE).size());
        assertEquals("m61", back.thread(SIM, ALICE).get(0).text());
        assertEquals("m260", back.thread(SIM, ALICE).get(199).text());

        // 60 conversations : les 50 plus récentes restent.
        CompoundTag book = new CompoundTag();
        book.putUUID("sim", SIM);
        ListTag threads = new ListTag();
        for (int i = 1; i <= 60; i++) {
            CompoundTag t = new CompoundTag();
            t.putString("number", number(i));
            ListTag one = new ListTag();
            one.add(in("n" + i, i).save());
            t.put("messages", one);
            threads.add(t);
        }
        book.put("threads", threads);
        CompoundTag many = new CompoundTag();
        ListTag books = new ListTag();
        books.add(book);
        many.put("books", books);
        PhoneMessages fifty = PhoneMessages.load(many);
        assertEquals(50, fifty.conversations(SIM).size());
        assertEquals(List.of(), fifty.thread(SIM, number(10)));
        assertEquals(1, fifty.thread(SIM, number(11)).size());
        assertEquals(number(60), fifty.conversations(SIM).get(0).number());

        // 2 100 cartes : les 2 048 premières restent.
        CompoundTag huge = new CompoundTag();
        ListTag cards = new ListTag();
        for (int i = 0; i < 2_100; i++) {
            CompoundTag b = new CompoundTag();
            b.putUUID("sim", uuid(10_000 + i));
            ListTag ts = new ListTag();
            CompoundTag t = new CompoundTag();
            t.putString("number", ALICE);
            ListTag one = new ListTag();
            one.add(in("x", 1).save());
            t.put("messages", one);
            ts.add(t);
            b.put("threads", ts);
            cards.add(b);
        }
        huge.put("books", cards);
        PhoneMessages cap = PhoneMessages.load(huge);
        assertEquals(1, cap.conversations(uuid(10_000)).size());
        assertEquals(1, cap.conversations(uuid(10_000 + 2_047)).size());
        assertEquals(0, cap.conversations(uuid(10_000 + 2_048)).size());
    }

    @Test
    void unDoublonEstIgnoreLePremierGagne() {
        PhoneMessages messages = new PhoneMessages();
        messages.add(SIM, ALICE, in("premier", 1), true);
        CompoundTag tag = messages.save(new CompoundTag());
        ListTag books = tag.getList("books", Tag.TAG_COMPOUND);
        CompoundTag copie = books.getCompound(0).copy();
        copie.getList("threads", Tag.TAG_COMPOUND).getCompound(0).getList("messages", Tag.TAG_COMPOUND)
                .getCompound(0).putString("text", "second");
        books.add(copie);
        PhoneMessages back = PhoneMessages.load(tag);
        assertEquals("premier", back.thread(SIM, ALICE).get(0).text());
        assertEquals(Optional.of("premier"), back.conversations(SIM).stream().findFirst().map(c -> c.last().text()));
    }


    // ---------------------------------------------------------------------------------------------
    // Photos (lot T4, tâche 7)
    // ---------------------------------------------------------------------------------------------

    private static Message photo(Direction dir, String legende, long at, UUID photo) {
        return new Message(UUID.randomUUID(), dir, legende, at, Status.SENT, photo);
    }

    @Test
    void unMessageAvecPhotoSeRelitMemeSansTexte() {
        UUID p1 = uuid(900);
        UUID p2 = uuid(901);
        PhoneMessages messages = new PhoneMessages();
        Message seule = photo(Direction.OUT, "", 1_000, p1);
        Message legendee = photo(Direction.IN, "regarde ça", 2_000, p2);
        messages.add(SIM, ALICE, seule, false);
        messages.add(SIM, ALICE, legendee, true);
        PhoneMessages back = reload(messages);
        assertEquals(List.of(seule, legendee), back.thread(SIM, ALICE));
        assertEquals(p1, back.thread(SIM, ALICE).get(0).photo());
        assertEquals("", back.thread(SIM, ALICE).get(0).text());
        assertEquals(1, back.unread(SIM, ALICE));
    }

    @Test
    void unAncienNbtSansPhotoSeRelitSansPhoto() {
        PhoneMessages messages = new PhoneMessages();
        messages.add(SIM, ALICE, in("vieux message", 1), true);
        CompoundTag tag = messages.save(new CompoundTag());
        CompoundTag ligne = tag.getList("books", Tag.TAG_COMPOUND).getCompound(0).getList("threads", Tag.TAG_COMPOUND)
                .getCompound(0).getList("messages", Tag.TAG_COMPOUND).getCompound(0);
        assertFalse(ligne.contains("photo"), "un message sans photo n'écrit pas de champ photo");
        Message relu = PhoneMessages.load(tag).thread(SIM, ALICE).get(0);
        assertEquals(null, relu.photo());
        assertEquals("vieux message", relu.text());
    }

    @Test
    void unTexteVideSansPhotoOuUnePhotoIllisibleFontIgnorerLaLigne() {
        PhoneMessages messages = new PhoneMessages();
        messages.add(SIM, ALICE, photo(Direction.IN, "", 1, uuid(900)), true);
        messages.add(SIM, ALICE, in("garde", 2), true);
        CompoundTag tag = messages.save(new CompoundTag());
        ListTag lignes = tag.getList("books", Tag.TAG_COMPOUND).getCompound(0).getList("threads", Tag.TAG_COMPOUND)
                .getCompound(0).getList("messages", Tag.TAG_COMPOUND);
        // Le champ photo disparaît : un texte vide n'est plus un message.
        lignes.getCompound(0).remove("photo");
        assertEquals(List.of("garde"), PhoneMessages.load(tag).thread(SIM, ALICE).stream().map(Message::text).toList());
        // Le champ photo existe mais n'est pas un UUID : ligne ignorée.
        lignes.getCompound(0).putString("photo", "pas un uuid");
        assertEquals(List.of("garde"), PhoneMessages.load(tag).thread(SIM, ALICE).stream().map(Message::text).toList());
    }

    @Test
    void lesPhotosCiteesParLesFilsSontLaSourceDeReferencesDuBalayage() {
        UUID p1 = uuid(900);
        UUID p2 = uuid(901);
        PhoneMessages messages = new PhoneMessages();
        messages.add(SIM, ALICE, photo(Direction.OUT, "", 1, p1), false);
        messages.add(OTHER, BOB, photo(Direction.IN, "ok", 2, p2), true);
        messages.add(SIM, BOB, in("sans photo", 3), true);
        assertEquals(Set.of(p1, p2), messages.referencedPhotos());
        assertTrue(messages.cites(SIM, p1));
        assertFalse(messages.cites(SIM, p2), "la photo d'une autre carte ne se cite pas ici");
        assertTrue(messages.cites(OTHER, p2));
        // Effacer la conversation retire la citation.
        messages.delete(SIM, ALICE);
        assertEquals(Set.of(p2), messages.referencedPhotos());
        assertFalse(messages.cites(SIM, p1));
    }

    @Test
    void auPlafondDeMessagesLaPhotoDuPlusAncienCesseDEtreCitee() {
        UUID p = uuid(900);
        PhoneMessages messages = new PhoneMessages();
        messages.add(SIM, ALICE, photo(Direction.IN, "", 1, p), true);
        for (int i = 0; i < MessageRules.MAX_MESSAGES; i++) {
            messages.add(SIM, ALICE, in("m" + i, 10 + i), true);
        }
        assertFalse(messages.cites(SIM, p));
        assertEquals(Set.of(), messages.referencedPhotos());
    }

    @Test
    void leToStringDUnMessageAvecPhotoNeDitNiTexteNiIdentifiant() {
        UUID p = uuid(900);
        Message m = photo(Direction.OUT, "mon secret", 5L, p);
        assertFalse(m.toString().contains("secret"));
        assertFalse(m.toString().contains(p.toString()));
        assertFalse(m.toString().contains(m.id().toString()));
        assertTrue(m.toString().contains("photo"));
    }
}
