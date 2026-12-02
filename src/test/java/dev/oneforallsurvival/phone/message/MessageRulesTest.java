package dev.oneforallsurvival.phone.message;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Le nettoyage d'un message et ses bornes. Règle pure. */
class MessageRulesTest {

    private static String of(int length) {
        return "a".repeat(length);
    }

    @Test
    void lesPlafondsSontCeuxDuCahier() {
        assertEquals(280, MessageRules.MAX_TEXT);
        assertEquals(50, MessageRules.MAX_CONVERSATIONS);
        assertEquals(200, MessageRules.MAX_MESSAGES);
        assertEquals(2048, MessageRules.MAX_BOOKS);
    }

    @Test
    void unTexteOrdinaireEstGardeTelQuel() {
        assertEquals(Optional.of("Salut, à ce soir ? Émile"), MessageRules.cleanText("Salut, à ce soir ? Émile"));
    }

    @Test
    void lesBornesDeLongueur() {
        assertEquals(Optional.of(of(279)), MessageRules.cleanText(of(279)));
        assertEquals(Optional.of(of(280)), MessageRules.cleanText(of(280)));
        assertEquals(Optional.empty(), MessageRules.cleanText(of(281)));
        assertEquals(Optional.of(of(1)), MessageRules.cleanText(of(1)));
    }

    @Test
    void laLongueurSeMesureApresNettoyage() {
        // 281 caractères dont un « § » : 280 restent, le texte passe ; avec les espaces des bouts aussi.
        assertEquals(Optional.of(of(280)), MessageRules.cleanText(of(140) + "§" + of(140) + "   "));
        assertEquals(Optional.empty(), MessageRules.cleanText(of(281) + "§"));
    }

    @Test
    void leSigneDesCouleursEstRetire() {
        assertEquals(Optional.of("ccacher"), MessageRules.cleanText("§ccac§her"));
        assertEquals(Optional.empty(), MessageRules.cleanText("§§"));
    }

    @Test
    void lesCaracteresDeControleSontRetires() {
        assertEquals(Optional.of("ab"), MessageRules.cleanText("a\u0000b"));
        assertEquals(Optional.of("ab"), MessageRules.cleanText("a\tb"));
        assertEquals(Optional.of("ab"), MessageRules.cleanText("a\u007Fb"));
        assertEquals(Optional.of("ab"), MessageRules.cleanText("a\u0085b"));
        // Le retour chariot part, le saut de ligne reste.
        assertEquals(Optional.of("a\nb"), MessageRules.cleanText("a\r\nb"));
    }

    @Test
    void leSautDeLigneInterieurEstGarde() {
        assertEquals(Optional.of("ligne 1\nligne 2"), MessageRules.cleanText("ligne 1\nligne 2"));
    }

    @Test
    void lesEspacesDesBoutsSontRognes() {
        assertEquals(Optional.of("salut"), MessageRules.cleanText("   salut \n "));
        assertEquals(Optional.of("salut"), MessageRules.cleanText("\n\nsalut"));
        assertEquals(Optional.of("salut"), MessageRules.cleanText(" salut "));
        assertEquals(Optional.of("a  b"), MessageRules.cleanText(" a  b "));
    }

    @Test
    void videOuNulDonneVide() {
        assertEquals(Optional.empty(), MessageRules.cleanText(null));
        assertEquals(Optional.empty(), MessageRules.cleanText(""));
        assertEquals(Optional.empty(), MessageRules.cleanText("   "));
        assertEquals(Optional.empty(), MessageRules.cleanText("\n\t \r"));
        assertEquals(Optional.empty(), MessageRules.cleanText("\u0000\u0001"));
    }

    @Test
    void uneDemiPaireIsoleeEstRetireeEtUnEmojiResteEntier() {
        assertEquals(Optional.of("ab"), MessageRules.cleanText("a\uD83Db"));
        String emoji = new String(Character.toChars(0x1F600));
        assertEquals(Optional.of("a" + emoji + "b"), MessageRules.cleanText("a" + emoji + "b"));
        // La longueur se compte en unités UTF-16 : un emoji en vaut deux.
        assertEquals(Optional.of(emoji.repeat(140)), MessageRules.cleanText(emoji.repeat(140)));
        assertEquals(Optional.empty(), MessageRules.cleanText(emoji.repeat(141)));
    }

    @Test
    void leTexteDUnMessageNeSortPasDansToString() {
        Message m = new Message(UUID.randomUUID(), Message.Direction.OUT, "mon secret", 5L, Message.Status.SENT);
        assertFalse(m.toString().contains("secret"));
        assertFalse(m.toString().contains(m.id().toString()));
    }


    /** Lot T4, tâche 7 : la légende d'une photo peut être vide ; le reste du nettoyage est celui d'un message. */
    @Test
    void uneLegendeDePhotoPeutEtreVide() {
        assertEquals(Optional.of(""), MessageRules.cleanCaption(null));
        assertEquals(Optional.of(""), MessageRules.cleanCaption(""));
        assertEquals(Optional.of(""), MessageRules.cleanCaption("  \n\t \u00a7"));
        assertEquals(Optional.of("salut"), MessageRules.cleanCaption(" salut "));
        assertEquals(Optional.of("x".repeat(MessageRules.MAX_TEXT)),
                MessageRules.cleanCaption("x".repeat(MessageRules.MAX_TEXT)));
        // Trop longue : refusée (jamais coupée), comme un message.
        assertEquals(Optional.empty(), MessageRules.cleanCaption("x".repeat(MessageRules.MAX_TEXT + 1)));
        // Un message sans photo, lui, ne devient pas vide permis.
        assertEquals(Optional.empty(), MessageRules.cleanText(""));
    }
}
