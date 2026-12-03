package dev.oneforallsurvival.nickname;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.oneforallsurvival.nickname.NicknameRules.Refusal;
import dev.oneforallsurvival.nickname.NicknameRules.Verdict;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class NicknameRulesTest {

    private static Verdict shape(String raw) {
        return NicknameRules.checkShape(raw, 3, 20);
    }

    private static void assertRefused(Refusal expected, String raw) {
        Verdict verdict = shape(raw);
        assertEquals(expected, verdict.refusal(), "pour \"" + raw.replace("\u200B", "<ZWSP>") + "\"");
    }

    @ParameterizedTest
    @ValueSource(strings = {"Robin", "Ma\u00EBlle", "\u00C9lodie", "Jean Pierre", "Jean-Pierre", "Jean_Pierre", "Agent 47",
            "abc", "12345678901234567890", "\u00C7a va", "Ni\u00F1o", "\u0141ukasz"})
    void accepts(String raw) {
        Verdict verdict = shape(raw);
        assertTrue(verdict.ok(), raw + " refuse : " + verdict.refusal());
    }

    @Test
    void lengthBoundsAreInclusiveAndCountCharactersNotBytes() {
        assertRefused(Refusal.TOO_SHORT, "ab");
        assertTrue(shape("abc").ok());
        assertTrue(shape("a".repeat(20)).ok());
        assertRefused(Refusal.TOO_LONG, "a".repeat(21));
        // Les accents ne comptent qu'une fois, qu'ils soient composés ou non.
        assertTrue(shape("\u00E9".repeat(20)).ok());
        assertEquals("Ma\u00EBlle", shape("Mae\u0308lle").nickname(), "la forme composée (NFC) est gardée");
    }

    @Test
    void theBoundsComeFromTheSettings() {
        assertTrue(NicknameRules.checkShape("ab", 2, 4).ok());
        assertEquals(Refusal.TOO_LONG, NicknameRules.checkShape("abcde", 2, 4).refusal());
        assertEquals("4", NicknameRules.checkShape("abcde", 2, 4).argument());
    }

    @Test
    void refusesInvisibleAndControlCharacters() {
        assertRefused(Refusal.INVISIBLE, "Ro\u200Bbin");   // largeur nulle
        assertRefused(Refusal.INVISIBLE, "Ro\u200Dbin");   // jointure de largeur nulle
        assertRefused(Refusal.INVISIBLE, "Robin\uFE0F");   // sélecteur de variante emoji
        assertRefused(Refusal.INVISIBLE, "\u202Ebob");     // inversion du sens d'écriture
        assertRefused(Refusal.INVISIBLE, "ab\u202Acd");
        assertRefused(Refusal.INVISIBLE, "ab\u202Ccd");
        assertRefused(Refusal.INVISIBLE, "Jean\u00A0Pierre"); // espace insécable
        assertRefused(Refusal.INVISIBLE, "Jean\u2003Pierre"); // espace cadratin
        assertRefused(Refusal.INVISIBLE, "Jean\tPierre");
        assertRefused(Refusal.INVISIBLE, "Rob\u0007in");
        assertRefused(Refusal.INVISIBLE, "Robin\uFEFF");
        assertRefused(Refusal.INVISIBLE, "Rob\u00ADin");   // trait d'union conditionnel
        assertRefused(Refusal.INVISIBLE, "Rob\u3164in");   // remplissage hangul
        assertRefused(Refusal.INVISIBLE, "Rob\u2060in");
        assertRefused(Refusal.INVISIBLE, "Rob\n in");
        assertRefused(Refusal.INVISIBLE, "\u2800\u2800\u2800");
    }

    @Test
    void anInvisibleCharacterIsRefusedNotStripped() {
        // Même pour un surnom qui serait bon une fois nettoyé : on refuse, on ne répare pas en silence.
        assertRefused(Refusal.INVISIBLE, "Robin\u200B");
    }

    @Test
    void refusesVisibleCharactersOutsideTheAlphabet() {
        Verdict bang = shape("Rob!n");
        assertEquals(Refusal.BAD_CHAR, bang.refusal());
        assertEquals("!", bang.argument());
        assertRefused(Refusal.BAD_CHAR, "R\u043Ebin");        // « о » cyrillique : sosie d'une lettre latine
        assertRefused(Refusal.BAD_CHAR, "\u0420\u043E\u0431\u0438\u043D"); // « Робин »
        assertRefused(Refusal.BAD_CHAR, "\u0635\u0645\u0627");  // arabe
        assertRefused(Refusal.BAD_CHAR, "Robin\uD83D\uDE00");     // émoji
        assertRefused(Refusal.BAD_CHAR, "Rob.in");
        assertRefused(Refusal.BAD_CHAR, "<b>gras</b>");
        assertRefused(Refusal.BAD_CHAR, "\u00A7cRouge");          // « § » : code de couleur du jeu
        assertRefused(Refusal.BAD_CHAR, "Rob\u0661\u0662\u0663"); // chiffres arabes-indiens
        assertRefused(Refusal.BAD_CHAR, "Rob\u0301in".replace("\u0301", "\u0300\u0301")); // marques combinantes empilées
    }

    @Test
    void spaces() {
        assertRefused(Refusal.EDGE_SPACE, " Robin");
        assertRefused(Refusal.EDGE_SPACE, "Robin ");
        assertRefused(Refusal.DOUBLE_SPACE, "Jean  Pierre");
        assertTrue(shape("Jean Pierre Paul").ok());
    }

    @Test
    void refusesTheWordsOfTheCommandAsFirstWord() {
        Verdict reset = shape("reset");
        assertEquals(Refusal.RESERVED, reset.refusal());
        assertEquals("reset", reset.argument());
        assertRefused(Refusal.RESERVED, "Set Moore");
        assertRefused(Refusal.RESERVED, "WHOIS");
        assertTrue(shape("Resetter").ok());
        assertTrue(shape("Le set").ok(), "ailleurs qu'en premier mot, c'est permis");
    }

    @Test
    void theKeyIgnoresCaseAccentsAndSpaces() {
        String key = NicknameRules.key("Ma\u00EBlle");
        assertEquals("maelle", key);
        assertEquals(key, NicknameRules.key("MAELLE"));
        assertEquals(key, NicknameRules.key("Mae lle"));
        assertEquals(key, NicknameRules.key("Mae_lle"));
        assertEquals(key, NicknameRules.key("mae-LLE"));
        assertEquals(key, NicknameRules.key("Mae\u0308lle"));          // e + tréma combinant
        assertEquals("robin", NicknameRules.key("\uFF32\uFF4F\uFF42\uFF49\uFF4E")); // « Ｒｏｂｉｎ » pleine chasse
        assertNotEquals(key, NicknameRules.key("Maelle2"));
    }
}
