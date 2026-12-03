package dev.oneforallsurvival.phone.shadow;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Optional;
import org.junit.jupiter.api.Test;

/** Les règles pures d'Ombre : pseudo, canal, clés de comparaison, âge d'un message. */
class ShadowRulesTest {

    private static final long H = ShadowRules.HOUR;

    @Test
    void unPseudoFaitTroisASeizeCaracteresDeLaListe() {
        assertEquals(Optional.of("Ana"), ShadowRules.pseudo("Ana"));
        assertEquals(Optional.of("a.b_c-9"), ShadowRules.pseudo("a.b_c-9"));
        assertEquals(Optional.of("abcdefghijklmnop"), ShadowRules.pseudo("abcdefghijklmnop"), "16 : permis");
        assertTrue(ShadowRules.pseudo("ab").isEmpty(), "2 : trop court");
        assertTrue(ShadowRules.pseudo("abcdefghijklmnopq").isEmpty(), "17 : trop long");
        assertTrue(ShadowRules.pseudo("a b c").isEmpty(), "un espace au milieu");
        assertTrue(ShadowRules.pseudo("Inès").isEmpty(), "un accent");
        assertTrue(ShadowRules.pseudo("ab\u200Bcd").isEmpty(), "un caractère invisible");
        assertTrue(ShadowRules.pseudo("a@b").isEmpty());
        assertTrue(ShadowRules.pseudo("").isEmpty());
        assertTrue(ShadowRules.pseudo(null).isEmpty());
        assertTrue(ShadowRules.pseudo("x".repeat(100_000)).isEmpty(), "énorme : refusé sans être parcouru");
    }

    @Test
    void lesEspacesDeBordDuPseudoSontRetires() {
        assertEquals(Optional.of("Ana"), ShadowRules.pseudo("  Ana \n"));
    }

    @Test
    void laCleDUnPseudoIgnoreLaCasse() {
        assertEquals(ShadowRules.pseudoKey("AnA_X"), ShadowRules.pseudoKey("ana_x"));
        // Le I majuscule turc ne change pas la clé selon la langue du poste.
        assertEquals("i", ShadowRules.pseudoKey("I"));
    }

    @Test
    void unCanalFaitQuatreATrenteDeuxCaracteresSurUneLigne() {
        assertEquals(Optional.of("Quai-Nord"), ShadowRules.channel("  Quai-Nord  "));
        assertEquals(Optional.of("abcd"), ShadowRules.channel("abcd"), "4 : permis");
        assertTrue(ShadowRules.channel("abc").isEmpty(), "3 : trop court");
        assertTrue(ShadowRules.channel("  abc  ").isEmpty(), "3 après retrait des espaces de bord");
        assertEquals(32, ShadowRules.channel("x".repeat(32)).orElseThrow().length());
        assertTrue(ShadowRules.channel("x".repeat(33)).isEmpty(), "33 : trop long");
        assertTrue(ShadowRules.channel("deux\nlignes").isEmpty(), "une seule ligne");
        assertTrue(ShadowRules.channel("").isEmpty());
        assertTrue(ShadowRules.channel(null).isEmpty());
        assertTrue(ShadowRules.channel("x".repeat(100_000)).isEmpty());
        assertEquals(Optional.of("Bonjourtoi"), ShadowRules.channel("Bonjour\u200Btoi"), "l'invisible est retiré");
    }

    @Test
    void lesAccentsComptentDansLaCleEtLaCasseNon() {
        assertEquals(ShadowRules.channelKey("Quai-Nord"), ShadowRules.channelKey("quai-NORD"));
        assertEquals(ShadowRules.channelKey("Café noir"), ShadowRules.channelKey("CAFÉ NOIR"));
        assertFalse(ShadowRules.channelKey("Cafe noir").equals(ShadowRules.channelKey("Café noir")), "e et é diffèrent");
        // « é » en une touche ou en deux (e + accent combinant) : le même caractère.
        assertEquals(ShadowRules.channelKey("Caf\u00E9 noir"), ShadowRules.channelKey("Cafe\u0301 noir"));
        // Une lettre de moins : un autre canal.
        assertFalse(ShadowRules.channelKey("Quai-Nord").equals(ShadowRules.channelKey("Quai-Nor")));
    }

    @Test
    void lHeureSeLitALaMinute() {
        assertEquals(120_000L, ShadowRules.minute(179_999L));
        assertEquals(0L, ShadowRules.minute(-5L));
    }

    @Test
    void unMessageSEffaceA24HeuresPileEtPasUneMillisecondeAvant() {
        long at = 5_000_000L;
        assertFalse(ShadowRules.expired(at, at + 24 * H - 1, 24), "24 h moins une milliseconde : gardé");
        assertTrue(ShadowRules.expired(at, at + 24 * H, 24), "24 h pile : effacé");
        assertTrue(ShadowRules.expired(at, at + 25 * H, 24), "25 h : effacé");
        assertFalse(ShadowRules.expired(at, at, 24));
    }

    @Test
    void uneHorlogeQuiReculeNePerimeRienEtLaDureeSeRegle() {
        assertFalse(ShadowRules.expired(9_000_000L, 1_000L, 24), "né dans le futur : ramené à maintenant");
        assertFalse(ShadowRules.expired(-5L, 10L, 24), "date négative : ramenée à zéro");
        assertTrue(ShadowRules.expired(0L, 2 * H, 2));
        assertFalse(ShadowRules.expired(0L, 2 * H - 1, 2));
        assertTrue(ShadowRules.expired(0L, H, 0), "une durée nulle compte pour une heure, jamais pour « toujours »");
        assertEquals(0L, ShadowRules.clampAt(-4L, 1_000L));
        assertEquals(1_000L, ShadowRules.clampAt(9_999L, 1_000L));
    }
}
