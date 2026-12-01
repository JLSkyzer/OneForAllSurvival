package dev.oneforallsurvival.phone.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.oneforallsurvival.phone.client.PhoneKeys.Field;
import dev.oneforallsurvival.phone.client.PhoneKeys.Route;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.lwjgl.glfw.GLFW;

/**
 * Retours d'essai du 27/11, sections 1 et 2 : le jeu traduit lui-même les touches du téléphone (rangée du haut sans Maj,
 * clavier AZERTY compris, et pavé numérique ; Retour arrière ; Entrée des deux blocs), laisse un champ de texte faire
 * sa saisie, et ne s'attribue jamais les touches « parler » et « chuchoter » du voice chat.
 */
class PhoneKeysTest {

    @Test
    void laRangeeDuHautDonneLeChiffreAvecOuSansMaj() {
        for (int d = 0; d <= 9; d++) {
            assertEquals(String.valueOf(d), PhoneKeys.key(GLFW.GLFW_KEY_0 + d, 0), "rangée du haut " + d);
            // Sur un clavier AZERTY, la touche « 1 » sans Maj tape « & » : GLFW la nomme pourtant GLFW_KEY_1.
            assertEquals(String.valueOf(d), PhoneKeys.key(GLFW.GLFW_KEY_0 + d, GLFW.GLFW_MOD_SHIFT), "avec Maj " + d);
        }
    }

    @Test
    void lePaveNumeriqueDonneLeChiffre() {
        for (int d = 0; d <= 9; d++) {
            assertEquals(String.valueOf(d), PhoneKeys.key(GLFW.GLFW_KEY_KP_0 + d, 0), "pavé " + d);
            assertEquals(String.valueOf(d), PhoneKeys.key(GLFW.GLFW_KEY_KP_0 + d, GLFW.GLFW_MOD_NUM_LOCK),
                    "pavé verrouillé " + d);
        }
    }

    @Test
    void retourArriereEtLesDeuxEntrees() {
        assertEquals(PhoneKeys.BACK, PhoneKeys.key(GLFW.GLFW_KEY_BACKSPACE, 0));
        assertEquals(PhoneKeys.ENTER, PhoneKeys.key(GLFW.GLFW_KEY_ENTER, 0));
        assertEquals(PhoneKeys.ENTER, PhoneKeys.key(GLFW.GLFW_KEY_KP_ENTER, 0));
    }

    @Test
    void unAccordOuAltGrNeDonneRien() {
        // AltGr arrive comme Ctrl + Alt sous Windows : AltGr + 0 tape « @ » sur un clavier AZERTY.
        assertNull(PhoneKeys.key(GLFW.GLFW_KEY_0, GLFW.GLFW_MOD_CONTROL | GLFW.GLFW_MOD_ALT));
        assertNull(PhoneKeys.key(GLFW.GLFW_KEY_5, GLFW.GLFW_MOD_CONTROL));
        assertNull(PhoneKeys.key(GLFW.GLFW_KEY_KP_5, GLFW.GLFW_MOD_ALT));
        assertNull(PhoneKeys.key(GLFW.GLFW_KEY_ENTER, GLFW.GLFW_MOD_SUPER));
    }

    @Test
    void lesAutresTouchesNeDonnentRien() {
        for (int key : new int[] {GLFW.GLFW_KEY_A, GLFW.GLFW_KEY_SPACE, GLFW.GLFW_KEY_TAB, GLFW.GLFW_KEY_DELETE,
                GLFW.GLFW_KEY_KP_DECIMAL, GLFW.GLFW_KEY_KP_ADD, GLFW.GLFW_KEY_CAPS_LOCK, GLFW.GLFW_KEY_ESCAPE,
                GLFW.GLFW_KEY_UNKNOWN, GLFW.GLFW_KEY_0 - 1, GLFW.GLFW_KEY_9 + 1, GLFW.GLFW_KEY_KP_0 - 1,
                GLFW.GLFW_KEY_KP_9 + 1}) {
            assertNull(PhoneKeys.key(key, 0), "touche " + key);
        }
    }

    @Test
    void horsDUnChampLaToucheVaALaPageTraduite() {
        PhoneKeys.Decision d = PhoneKeys.press(GLFW.GLFW_KEY_KP_7, 0, false, Field.NONE);
        assertEquals(Route.PAGE, d.route());
        assertEquals("7", d.key());
        assertEquals(Route.PAGE, PhoneKeys.press(GLFW.GLFW_KEY_BACKSPACE, 0, false, Field.NONE).route());
        assertEquals(Route.PAGE, PhoneKeys.press(GLFW.GLFW_KEY_KP_ENTER, 0, false, Field.NONE).route());
    }

    /**
     * Essai du 30/11 (vrai client MCEF) : dans un champ, la touche du pavé arrivait à Chromium comme Fin, Origine ou une
     * flèche (code de balayage sans l'état du verrouillage numérique), qui déplaçait le curseur et avalait le chiffre. Le
     * jeu tape donc lui-même le chiffre du pavé, dans tout champ, sans donner la touche au navigateur.
     */
    @Test
    void dansToutChampLePaveTapeSonChiffre() {
        for (Field f : new Field[] {Field.TEXT, Field.DIGITS}) {
            for (int d = 0; d <= 9; d++) {
                PhoneKeys.Decision x = PhoneKeys.press(GLFW.GLFW_KEY_KP_0 + d, 0, false, f);
                assertEquals(Route.TYPE, x.route(), f + " pavé " + d);
                assertEquals(String.valueOf(d), x.key());
            }
            // Le séparateur du pavé tape son caractère (« . » ou « , » selon la disposition), jamais Suppr.
            assertEquals(Route.CHAR_ONLY, PhoneKeys.press(GLFW.GLFW_KEY_KP_DECIMAL, 0, false, f).route());
        }
    }

    @Test
    void dansUnChampDeChiffresLaRangeeDuHautTapeLeChiffre() {
        for (int d = 0; d <= 9; d++) {
            for (int mods : new int[] {0, GLFW.GLFW_MOD_SHIFT}) {
                PhoneKeys.Decision x = PhoneKeys.press(GLFW.GLFW_KEY_0 + d, mods, false, Field.DIGITS);
                assertEquals(Route.TYPE, x.route(), "rangée " + d + " mods " + mods);
                assertEquals(String.valueOf(d), x.key());
            }
        }
        // AltGr reste au navigateur.
        assertEquals(Route.BROWSER,
                PhoneKeys.press(GLFW.GLFW_KEY_0, GLFW.GLFW_MOD_CONTROL | GLFW.GLFW_MOD_ALT, false, Field.DIGITS).route());
    }

    @Test
    void dansUnChampDeTexteLaRangeeDuHautResteLaSaisieNormale() {
        // « é », « & », « ' »… : le caractère tapé par le système va au champ.
        for (int d = 0; d <= 9; d++) {
            assertEquals(Route.BROWSER, PhoneKeys.press(GLFW.GLFW_KEY_0 + d, 0, false, Field.TEXT).route());
        }
    }

    @Test
    void dansUnChampEffacerFlechesTabGardentLeurComportement() {
        for (Field f : new Field[] {Field.TEXT, Field.DIGITS}) {
            for (int key : new int[] {GLFW.GLFW_KEY_BACKSPACE, GLFW.GLFW_KEY_DELETE, GLFW.GLFW_KEY_LEFT,
                    GLFW.GLFW_KEY_RIGHT, GLFW.GLFW_KEY_HOME, GLFW.GLFW_KEY_END, GLFW.GLFW_KEY_TAB, GLFW.GLFW_KEY_A,
                    GLFW.GLFW_KEY_SPACE}) {
                assertEquals(Route.BROWSER, PhoneKeys.press(key, 0, false, f).route(), f + " touche " + key);
            }
            // Entrée valide la feuille du contact, depuis un champ aussi (comme aujourd'hui).
            PhoneKeys.Decision entree = PhoneKeys.press(GLFW.GLFW_KEY_KP_ENTER, 0, false, f);
            assertEquals(Route.PAGE, entree.route());
            assertEquals(PhoneKeys.ENTER, entree.key());
        }
    }

    @Test
    void uneToucheSansSensVaAuNavigateurTelleQuelle() {
        PhoneKeys.Decision d = PhoneKeys.press(GLFW.GLFW_KEY_A, 0, false, Field.NONE);
        assertEquals(Route.BROWSER, d.route());
        assertNull(d.key());
    }

    @Test
    void laToucheDuVoiceChatResteAuJeuQuelleQuElleSoit() {
        for (int key : new int[] {GLFW.GLFW_KEY_CAPS_LOCK, GLFW.GLFW_KEY_V, GLFW.GLFW_KEY_KP_5, GLFW.GLFW_KEY_ENTER}) {
            for (Field f : Field.values()) {
                assertEquals(Route.VOICE, PhoneKeys.press(key, 0, true, f).route(), "touche " + key + " " + f);
            }
        }
    }

    /**
     * Le chiffre tapé par le jeu remplace le caractère que le système envoie juste après pour la même touche (« & »
     * pour la touche 1 d'un clavier AZERTY, « 1 » au pavé) : ce caractère-là est avalé, une seule fois, et l'attente
     * tombe à la touche suivante (une touche sans caractère ne fait pas avaler celui d'une autre).
     */
    @Test
    void leCaractereDeLaToucheTapeeEstAvaleUneSeuleFois() {
        PhoneKeys.Typed typed = new PhoneKeys.Typed();
        typed.keyPressed(GLFW.GLFW_KEY_1, true);
        assertTrue(typed.swallowChar(), "« & » qui suit la touche 1");
        assertFalse(typed.swallowChar(), "un second caractère passe");
        typed.keyPressed(GLFW.GLFW_KEY_KP_1, true);
        typed.keyPressed(GLFW.GLFW_KEY_A, false); // le pavé sans caractère (verrouillage numérique coupé), puis « a »
        assertFalse(typed.swallowChar(), "« a » passe");
        // Les relâchements des touches retenues ne partent pas au navigateur, les autres si.
        assertTrue(typed.keyReleased(GLFW.GLFW_KEY_1));
        assertFalse(typed.keyReleased(GLFW.GLFW_KEY_1), "une seule fois");
        assertFalse(typed.keyReleased(GLFW.GLFW_KEY_A));
        typed.clear();
        assertFalse(typed.keyReleased(GLFW.GLFW_KEY_KP_1), "oubliées à la page rechargée");
    }

    @Test
    void lePaveSansCaractereRetientSeulementLaTouche() {
        PhoneKeys.Typed typed = new PhoneKeys.Typed();
        typed.withhold(GLFW.GLFW_KEY_KP_DECIMAL);
        assertFalse(typed.swallowChar(), "le caractère du séparateur va au champ");
        assertTrue(typed.keyReleased(GLFW.GLFW_KEY_KP_DECIMAL));
    }

    @Test
    void lesDeuxTouchesDuVoiceChatSontParlerEtChuchoter() {
        assertEquals(Set.of("key.push_to_talk", "key.whisper"), PhoneKeys.VOICE_MAPPINGS);
        assertTrue(PhoneKeys.isVoiceMapping("key.push_to_talk"));
        assertTrue(PhoneKeys.isVoiceMapping("key.whisper"));
        // Muet et menus du voice chat : un menu remplacerait le téléphone.
        assertFalse(PhoneKeys.isVoiceMapping("key.mute_microphone"));
        assertFalse(PhoneKeys.isVoiceMapping("key.voice_chat"));
        assertFalse(PhoneKeys.isVoiceMapping(null));
    }

    @Test
    void uneToucheMaintenueSeDitRepetee() {
        PhoneKeys.Held held = new PhoneKeys.Held();
        assertFalse(held.press(GLFW.GLFW_KEY_ENTER), "premier appui");
        assertTrue(held.press(GLFW.GLFW_KEY_ENTER), "répétition");
        assertFalse(held.press(GLFW.GLFW_KEY_KP_ENTER), "l'autre Entrée");
        held.release(GLFW.GLFW_KEY_ENTER);
        assertFalse(held.press(GLFW.GLFW_KEY_ENTER), "après relâchement");
        held.clear();
        assertFalse(held.press(GLFW.GLFW_KEY_KP_ENTER), "après oubli");
    }
}
