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

    /** Lot T5, tâche 1 : le même nettoyage à une autre longueur (Écho, Ombre, notes). */
    @Test
    void lePlafondSeChoisitParAppel() {
        assertEquals(Optional.of("x".repeat(2000)), MessageRules.clean("x".repeat(2000), 2000));
        assertEquals(Optional.empty(), MessageRules.clean("x".repeat(2001), 2000));
        assertEquals(Optional.of("x".repeat(10)), MessageRules.clean("  " + "x".repeat(10) + " \n", 10));
        assertEquals(Optional.empty(), MessageRules.clean("x".repeat(11), 10));
        // Un plafond nul ou négatif ne laisse rien passer, sauf un texte qui devient vide.
        assertEquals(Optional.empty(), MessageRules.clean("x", 0));
        assertEquals(Optional.of(""), MessageRules.clean("   ", 0));
        // Comme pour un message : couleurs et contrôles partent avant la mesure, rien n'est coupé.
        assertEquals(Optional.of("ab"), MessageRules.clean("a" + (char) 0xA7 + "b", 2));
        assertEquals(Optional.empty(), MessageRules.clean(null, 10));
        // Un texte qui se réduit à rien est rendu vide (l'appelant décide si c'est permis).
        assertEquals(Optional.of(""), MessageRules.clean("   ", 10));
    }

    @Test
    void lesAppelsHistoriquesGardentLeurPlafond() {
        assertEquals(Optional.of("x".repeat(280)), MessageRules.cleanText("x".repeat(280)));
        assertEquals(Optional.empty(), MessageRules.cleanText("x".repeat(281)));
        assertEquals(Optional.empty(), MessageRules.cleanText("   "));
    }

    /**
     * Lot T5, tâche 0 (F8) : le repli de Minecraft dessine un carré pour ces caractères, et le renversement de sens
     * (U+202E) peut faire lire un texte à l'envers. Ils sont retirés, jamais remplacés.
     */
    @Test
    void lesCaracteresInvisiblesEtLesInversionsDeSensSontRetires() {
        int[] retires = {
            0x200B, 0x200C, 0x200D, 0x200E, 0x200F, // largeur nulle, liaison, marques de sens
            0x202A, 0x202B, 0x202C, 0x202D, 0x202E, // LRE, RLE, PDF, LRO, RLO
            0x2060, 0x2061, 0x2062, 0x2063, 0x2064, // joint de mots et opérateurs invisibles
            0x2066, 0x2067, 0x2068, 0x2069, // isolats
            0x2028, 0x2029, // séparateurs de ligne et de paragraphe
            0xFE00, 0xFE0F, // sélecteurs de variante
            0xFEFF // marque d'ordre des octets
        };
        for (int c : retires) {
            String raw = "a" + new String(Character.toChars(c)) + "b";
            assertEquals(Optional.of("ab"), MessageRules.clean(raw, 10), "U+" + Integer.toHexString(c));
            assertEquals(Optional.of("ab"), MessageRules.cleanText(raw), "U+" + Integer.toHexString(c));
            assertEquals(Optional.of("ab"), MessageRules.cleanCaption(raw), "U+" + Integer.toHexString(c));
        }
        // Un texte fait seulement de ces caractères devient vide.
        assertEquals(Optional.of(""), MessageRules.clean(new String(Character.toChars(0x202E)) + (char) 0x200B, 10));
        assertEquals(Optional.empty(), MessageRules.cleanText(new String(Character.toChars(0x202E))));
    }

    @Test
    void laLongueurNeCompteQueCeQuiResteApresLesInvisibles() {
        String zero = new String(Character.toChars(0x200B));
        // 11 caractères dont 5 invisibles : 6 restent, le texte passe à un plafond de 6.
        assertEquals(Optional.of("abcdef"), MessageRules.clean("abc" + zero.repeat(5) + "def", 6));
        assertEquals(Optional.empty(), MessageRules.clean("abcdefg" + zero, 6));
    }

    @Test
    void lesAccentsLesGuillemetsFrancaisEtLesEmojisSansLiaisonRestent() {
        String emoji = new String(Character.toChars(0x1F600));
        String texte = "\u00ab Tr\u00e8s \u00e9t\u00e9 \u00bb " + emoji;
        assertEquals(Optional.of(texte), MessageRules.clean(texte, 50));
        // Un coeur suivi de son sélecteur de variante garde le coeur seul (le repli ne sait pas dessiner le sélecteur).
        assertEquals(Optional.of("\u2764"), MessageRules.clean("\u2764" + (char) 0xFE0F, 5));
    }
}
