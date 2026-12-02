package dev.oneforallsurvival.phone.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.oneforallsurvival.client.web.WebScreen.Rect;
import dev.oneforallsurvival.phone.call.PhoneCallActionPacket;
import dev.oneforallsurvival.phone.call.PhoneCallActionPacket.Action;
import dev.oneforallsurvival.phone.call.PhoneCallStatePacket;
import dev.oneforallsurvival.phone.call.PhoneCallStatePacket.Phase;
import dev.oneforallsurvival.phone.client.facetime.FaceTimeLayout;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Lot T4, tâche 9 : FaceTime dans la page (cadre réservé, bouton Caméra, FaceTime d'un contact), dans le pont et dans les
 * langues : ce que la page écrit est d'accord avec le jeu, aucun bouton n'est dans le cadre que le jeu dessine, et les
 * textes ne sont pas écrits en dur dans la page.
 */
class FaceTimePageTest {

    private static final int SESSION = 17;

    private static Path ressources() {
        String racine = System.getProperty("oneforallsurvival.mainResources");
        assertNotNull(racine, "propriété oneforallsurvival.mainResources absente");
        return Paths.get(racine).resolve("assets/oneforallsurvival");
    }

    private static String lire(String chemin) throws IOException {
        return Files.readString(ressources().resolve(chemin), StandardCharsets.UTF_8);
    }

    private static PhoneCallStatePacket etat(Phase phase, boolean here, boolean mine, boolean theirs) {
        return new PhoneCallStatePacket(phase, 44, "0612345678", "Maman", 1000L, false, false, here, null, null, "",
                mine, theirs);
    }

    private static Optional<PhoneCallActionPacket> action(String json, PhoneCallStatePacket last) {
        JsonObject message = JsonParser.parseString(json).getAsJsonObject();
        return CallBridgeMessages.toAction(message, SESSION, last);
    }

    // --- pont ----------------------------------------------------------------------------------------------------------

    @Test
    void laCameraSAllumeEtSeCoupePendantUnAppelDecroche() {
        PhoneCallActionPacket on = action("{\"a\":\"callCamera\",\"on\":true}", etat(Phase.ACTIVE, true, false, false))
                .orElseThrow();
        assertEquals(Action.CAMERA_ON, on.action());
        assertEquals("44", on.first());
        assertEquals(SESSION, on.session());
        assertEquals(Action.CAMERA_OFF, action("{\"a\":\"callCamera\",\"on\":false}",
                etat(Phase.ACTIVE, true, true, false)).orElseThrow().action());
    }

    @Test
    void laCameraNePartPasHorsAppelDecrocheOuPorteAilleurs() {
        String on = "{\"a\":\"callCamera\",\"on\":true}";
        assertTrue(action(on, null).isEmpty());
        assertTrue(action(on, etat(Phase.NONE, true, false, false)).isEmpty());
        assertTrue(action(on, etat(Phase.OUTGOING, true, false, false)).isEmpty());
        assertTrue(action(on, etat(Phase.INCOMING, true, false, false)).isEmpty());
        assertTrue(action(on, etat(Phase.ACTIVE, false, false, false)).isEmpty());
    }

    @ParameterizedTest
    @ValueSource(strings = {"{\"a\":\"callCamera\"}", "{\"a\":\"callCamera\",\"on\":\"true\"}",
            "{\"a\":\"callCamera\",\"on\":1}", "{\"a\":\"callCamera\",\"on\":true,\"id\":9}",
            "{\"a\":\"callCamera\",\"on\":null}"})
    void laCameraRefuseUnGesteQuiNEstPasExactementLeContrat(String json) {
        assertTrue(action(json, etat(Phase.ACTIVE, true, false, false)).isEmpty(), json);
    }

    @Test
    void faceTimeDUnContactCompose() {
        PhoneCallActionPacket p = action("{\"a\":\"callFaceTime\",\"number\":\"0612345678\"}", null).orElseThrow();
        assertEquals(Action.DIAL_FACETIME, p.action());
        assertEquals("0612345678", p.first());
        assertTrue(action("{\"a\":\"callFaceTime\",\"number\":\"06 12\"}", null).isEmpty());
        assertTrue(action("{\"a\":\"callFaceTime\"}", null).isEmpty());
        assertTrue(action("{\"a\":\"callFaceTime\",\"number\":\"0612\",\"x\":1}", null).isEmpty());
        assertTrue(CallBridgeMessages.isCall("callCamera"));
        assertTrue(CallBridgeMessages.isCall("callFaceTime"));
    }

    // --- état d'appel vers la page -------------------------------------------------------------------------------------

    @Test
    void lesCamerasPartentALaPageSeulementPourUnAppelDecroche() {
        JsonObject v = PhoneCallJson.call(etat(Phase.ACTIVE, true, true, false), 5000L, "");
        assertTrue(v.get("cameraMine").getAsBoolean());
        assertFalse(v.get("cameraTheirs").getAsBoolean());
        JsonObject w = PhoneCallJson.call(etat(Phase.ACTIVE, true, false, true), 5000L, "");
        assertTrue(w.get("cameraTheirs").getAsBoolean());
        // Sonnerie : jamais de caméra montrée.
        JsonObject s = PhoneCallJson.call(etat(Phase.OUTGOING, true, true, true), 5000L, "");
        assertFalse(s.get("cameraMine").getAsBoolean());
        assertFalse(s.get("cameraTheirs").getAsBoolean());
        // Appel porté par un autre téléphone : vide.
        JsonObject ailleurs = PhoneCallJson.call(etat(Phase.ACTIVE, false, true, true), 5000L, "");
        assertFalse(ailleurs.get("cameraMine").getAsBoolean());
        assertFalse(ailleurs.get("cameraTheirs").getAsBoolean());
    }

    // --- page ------------------------------------------------------------------------------------------------------------

    @Test
    void leCadreDeFaceTimeEstReserveSansAucunBoutonDedans() throws IOException {
        String html = lire("html/phone/index.html");
        int debut = html.indexOf("id=\"facetime-view\"");
        assertTrue(debut > 0, "cadre facetime-view absent");
        int ouvre = html.lastIndexOf('<', debut);
        int fin = html.indexOf("</div>", debut);
        String cadre = html.substring(ouvre, fin + 6);
        assertFalse(cadre.contains("id=\"call-"), "aucun bouton d'appel dans le cadre : " + cadre);
        assertFalse(cadre.contains("data-"), "aucun geste dans le cadre : " + cadre);
        assertFalse(cadre.contains("<button"), "aucun bouton dans le cadre : " + cadre);
        // Le cadre ne prend aucun toucher : le jeu y dessine, rien dessous ne doit s'en trouver masqué.
        String css = lire("html/phone/phone.css");
        int regle = css.indexOf(".call-face {");
        assertTrue(regle > 0);
        String corps = css.substring(regle, css.indexOf('}', regle));
        assertTrue(corps.replace(" ", "").contains("pointer-events:none"), corps);
    }

    @Test
    void laPageEnvoieLesBoitesQueLeJeuEtLesEssaisLisent() throws IOException {
        String js = lire("html/phone/phone.js");
        assertTrue(js.contains("add('facetime-view')"), "boîte facetime-view absente de la mise en page");
        assertTrue(js.contains("add('call-camera')"), "boîte call-camera absente de la mise en page");
        assertTrue(js.contains("'contact-facetime-' + i"), "bouton FaceTime d'un contact absent");
        assertTrue(js.contains("a: 'callCamera'") && js.contains("a: 'callFaceTime'"));
        // Les mots viennent du jeu (textes traduits), pas de la page.
        assertTrue(js.contains("v.texts.camera") && js.contains("v.texts.cameraOff"));
        String html = lire("html/phone/index.html");
        assertTrue(html.contains("id=\"call-camera-label\"></b>"), "le libellé de Caméra doit être vide dans la page");
        assertFalse(html.contains(">Caméra<"), "« Caméra » écrit en dur dans la page");
        assertFalse(html.contains("est coupée"), "texte de caméra coupée écrit en dur dans la page");
    }

    // --- langues ---------------------------------------------------------------------------------------------------------

    @Test
    void lesTextesDeFaceTimeExistentEnFrancaisEtEnAnglais() throws IOException {
        for (String langue : new String[] {"fr_fr", "en_us"}) {
            JsonObject json = JsonParser.parseString(lire("lang/" + langue + ".json")).getAsJsonObject();
            for (String cle : new String[] {"camera", "facetime", "camera_off"}) {
                String k = PhoneFallbackCall.KEY + cle;
                assertTrue(json.has(k) && !json.get(k).getAsString().isBlank(), langue + " : " + k);
            }
            assertTrue(json.get(PhoneFallbackCall.KEY + "camera_off").getAsString().contains("%s"), langue);
        }
        JsonObject fr = JsonParser.parseString(lire("lang/fr_fr.json")).getAsJsonObject();
        assertEquals("Caméra", fr.get(PhoneFallbackCall.KEY + "camera").getAsString());
    }

    // --- repli -----------------------------------------------------------------------------------------------------------

    @Test
    void lesBoutonsDuRepliCommencentParLaCameraEtSeGrisentVerrouille() {
        assertEquals("call-camera", PhoneFallbackCall.buttons(PhoneFallbackCall.Mode.LIVE).get(0));
        assertFalse(PhoneFallbackCall.active("call-camera", false));
        assertTrue(PhoneFallbackCall.active("call-camera", true));
        assertTrue(PhoneFallbackCall.active("call-hangup", false));
    }

    @Test
    void laVignetteDeSoiTientDansLeCadre() {
        for (Rect view : new Rect[] {new Rect(10, 20, 300, 200), new Rect(0, 0, 40, 30), new Rect(5, 5, 9, 9)}) {
            Rect s = FaceTimeLayout.selfRect(view);
            assertTrue(s.x() >= view.x() && s.y() >= view.y() && s.x() + s.width() <= view.x() + view.width()
                    && s.y() + s.height() <= view.y() + view.height(), view + " -> " + s);
            assertTrue(s.width() < view.width() && s.height() < view.height());
        }
    }
}
