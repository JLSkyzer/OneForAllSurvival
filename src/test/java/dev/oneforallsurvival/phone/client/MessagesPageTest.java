package dev.oneforallsurvival.phone.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.oneforallsurvival.phone.message.MessageRules;
import dev.oneforallsurvival.phone.message.MessageService;
import dev.oneforallsurvival.phone.net.SimNumbers;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/**
 * L'application Messages dans la page (lot T3, tâche 10) : ce que la page écrit elle-même est d'accord avec le serveur
 * (limites, issues, forme d'un numéro), chaque élément qu'elle cherche existe, ses zones de toucher ont un identifiant
 * lisible par le jeu, et les langues du repli et du serveur sont complètes en français et en anglais.
 */
class MessagesPageTest {

    private static Path ressources() {
        String racine = System.getProperty("oneforallsurvival.mainResources");
        assertNotNull(racine, "propriété oneforallsurvival.mainResources absente");
        return Paths.get(racine).resolve("assets/oneforallsurvival");
    }

    private static String lire(String chemin) throws IOException {
        return Files.readString(ressources().resolve(chemin), StandardCharsets.UTF_8);
    }

    /** La section Messages de phone.js, du titre de la section au suivant. */
    private static String section() throws IOException {
        String js = lire("html/phone/phone.js");
        int debut = js.indexOf("Application Messages (T3, tâche 10)");
        int fin = js.indexOf("Mise en page envoyée", debut);
        assertTrue(debut > 0 && fin > debut, "section Messages absente");
        return js.substring(debut, fin);
    }

    private static int constante(String js, String nom) {
        Matcher m = Pattern.compile("var " + nom + " = (\\d+);").matcher(js);
        assertTrue(m.find(), nom + " absente de phone.js");
        return Integer.parseInt(m.group(1));
    }

    @Test
    void lesLimitesDeLaPageSontCellesDuServeur() throws IOException {
        String js = section();
        assertEquals(MessageRules.MAX_TEXT, constante(js, "MSG_MAX"));
        assertEquals(MessageRules.MAX_CONVERSATIONS, constante(js, "MSG_CHATS"));
        assertEquals(MessageRules.MAX_MESSAGES, constante(js, "MSG_LINES"));
        String html = lire("html/phone/index.html");
        assertTrue(html.contains("id=\"mt-input\" type=\"text\" maxlength=\"" + MessageRules.MAX_TEXT + "\""),
                "le champ du fil borne sa saisie comme le serveur");
    }

    @Test
    void lesIssuesDeLaPageSontCellesDuServeurDansLOrdre() throws IOException {
        Matcher m = Pattern.compile("var MSG_OUTCOMES = \\[([^\\]]*)\\];").matcher(section());
        assertTrue(m.find());
        List<String> page = new ArrayList<>();
        for (String s : m.group(1).split(",")) {
            page.add(s.trim().replace("'", ""));
        }
        List<String> serveur = new ArrayList<>();
        for (MessageService.Outcome o : MessageService.Outcome.values()) {
            serveur.add(o.name());
        }
        assertEquals(serveur, page);
    }

    @Test
    void laFormeDUnNumeroEstCelleDuServeur() throws IOException {
        Matcher m = Pattern.compile("var NUMBER_RE = /([^/]*)/;").matcher(section());
        assertTrue(m.find());
        Pattern re = Pattern.compile(m.group(1));
        for (String n : new String[] {"0612345678", "0600000000", "0712345678", "612345678", "06123456789", "06 12 34 56 78",
                "06123456a8", "", "٠٦١٢٣٤٥٦٧٨", "０６１２３４５６７８"}) {
            assertEquals(SimNumbers.parse(n).filter(n::equals).isPresent(), re.matcher(n).matches(),
                    "« " + n + " » : la page et SimNumbers doivent être d'accord");
        }
    }

    @Test
    void toutCeQueLaSectionCherchePeutEtreTrouve() throws IOException {
        String html = lire("html/phone/index.html");
        Matcher m = Pattern.compile("\\$\\('([a-z0-9-]+)'\\)").matcher(section());
        int vus = 0;
        while (m.find()) {
            vus++;
            assertTrue(html.contains("id=\"" + m.group(1) + "\""), "id absent de index.html : " + m.group(1));
        }
        assertTrue(vus > 20, "la section lit bien ses éléments (" + vus + ")");
        for (String id : new String[] {"app-messages", "msg-badge", "msg", "nform", "msg-thread"}) {
            assertTrue(html.contains("id=\"" + id + "\""), id);
        }
    }

    @Test
    void lesZonesDeToucherSontDesIdentifiantsDuJeu() throws IOException {
        String js = section();
        Pattern lisible = Pattern.compile("[a-z0-9-]{1,48}");
        Matcher m = Pattern.compile("add\\('([^']+)'").matcher(js.substring(js.indexOf("function msgRects")));
        int vus = 0;
        while (m.find()) {
            vus++;
            assertTrue(lisible.matcher(m.group(1)).matches(), "identifiant de zone illisible : " + m.group(1));
        }
        assertTrue(vus >= 10, "zones déclarées : " + vus);
        Matcher dyn = Pattern.compile("'((?:msg-chat|mt-resend|nform-contact)-)' \\+").matcher(js);
        assertTrue(dyn.find(), "identifiants de rangée");
        // Le plus long : « nform-contact- » + un indice de trois chiffres tient dans 48.
        assertTrue("nform-contact-".length() + 3 <= 48);
    }

    @Test
    void unBandeauOuUneBullePassagereNePrendPasLesTouchers() throws IOException {
        String css = lire("html/phone/phone.css");
        Matcher m = Pattern.compile("\\.app-badge \\{([^}]*)\\}").matcher(css);
        assertTrue(m.find(), ".app-badge");
        assertTrue(m.group(1).contains("pointer-events: none"), "la pastille de l'icône avale les touchers");
    }

    @Test
    void laPageEcritLeTexteDesAutresSansLeMettreEnBalises() throws IOException {
        String js = section();
        assertFalse(js.contains("innerHTML"), "aucune balise fabriquée depuis une chaîne");
        assertFalse(js.contains("insertAdjacentHTML"));
        assertFalse(js.contains("console.log"), "aucun message ni numéro dans un journal");
    }

    @Test
    void messagesNEstPlusAnnoncePrevuDansLaPage() throws IOException {
        String html = lire("html/phone/index.html");
        assertTrue(html.contains("id=\"app-messages\""));
        assertFalse(html.toLowerCase(java.util.Locale.ROOT).contains("prévu"), "mention « Prévu » dans la page");
    }

    @Test
    void lesLanguesDuRepliEtDuServeurSontCompletes() throws IOException {
        JsonObject fr = JsonParser.parseString(lire("lang/fr_fr.json")).getAsJsonObject();
        JsonObject en = JsonParser.parseString(lire("lang/en_us.json")).getAsJsonObject();
        List<String> cles = new ArrayList<>();
        for (String k : fr.keySet()) {
            if (k.startsWith("screen.oneforallsurvival.phone.messages.") || k.equals("message.oneforallsurvival.message.incoming")) {
                cles.add(k);
            }
        }
        assertEquals(22, cles.size(), "clés de la messagerie : " + cles);
        for (String k : cles) {
            assertTrue(en.has(k), "en_us sans " + k);
            assertFalse(fr.get(k).getAsString().isBlank() || en.get(k).getAsString().isBlank(), k);
        }
        // Les mêmes marques de format dans les deux langues, et le français garde ses accents.
        for (String k : cles) {
            assertEquals(fr.get(k).getAsString().contains("%s"), en.get(k).getAsString().contains("%s"), k);
        }
        assertEquals("Non distribué", fr.get("screen.oneforallsurvival.phone.messages.undelivered").getAsString());
        assertEquals("%s écrit…", fr.get("screen.oneforallsurvival.phone.messages.typing").getAsString());
        assertEquals("Message de %s", fr.get("message.oneforallsurvival.message.incoming").getAsString());
        // Toute clé du serveur ou de l'écran de repli lue par le code existe.
        for (String k : new String[] {"app", "app_unread", "new", "title_new", "none", "placeholder", "number", "write", "send",
                "resend", "delete", "confirm", "undelivered", "typing"}) {
            assertTrue(fr.has("screen.oneforallsurvival.phone.messages." + k), k);
        }
    }

    /**
     * Lot T4, tâche 7 : chaque geste que la page envoie (messages et photos, toutes sections) est un geste que le jeu
     * relit ; les gestes du partage y sont, avec leurs champs du contrat.
     */
    @Test
    void toutGesteDeLaPageEstUnGesteQueLeJeuRelit() throws IOException {
        String js = lire("html/phone/phone.js");
        Matcher m = Pattern.compile("send\\(\\{ a: '((?:msg|photo)[A-Za-z]*)'").matcher(js);
        int vus = 0;
        boolean envoiPhoto = false;
        boolean enregistrer = false;
        while (m.find()) {
            vus++;
            String a = m.group(1);
            assertTrue(MessageBridgeMessages.isMessage(a) || MediaBridgeMessages.isMedia(a) || VoiceBridgeMessages.isVoice(a),
                    "geste inconnu du jeu : " + a);
            envoiPhoto |= a.equals("msgSendPhoto");
            enregistrer |= a.equals("photoSave");
        }
        assertTrue(vus >= 12 && envoiPhoto && enregistrer, "gestes vus : " + vus);
        assertTrue(js.contains("send({ a: 'msgSendPhoto', number: number, id: shared })"));
        assertTrue(js.contains("send({ a: 'photoSave', id: id })"));
    }

    /** Bouton « + » : chaque geste de vocal ou d'import que la page envoie est relu par le jeu. */
    @Test
    void toutGesteDuBoutonPlusEstUnGesteQueLeJeuRelit() throws IOException {
        String js = lire("html/phone/phone.js");
        Matcher m = Pattern.compile("send\\(\\{ a: '((?:voice|photoImport)[A-Za-z]*)'").matcher(js);
        java.util.Set<String> vus = new java.util.TreeSet<>();
        while (m.find()) {
            assertTrue(VoiceBridgeMessages.isVoice(m.group(1)), "geste inconnu du jeu : " + m.group(1));
            vus.add(m.group(1));
        }
        assertEquals(java.util.Set.of("voiceRec", "voiceSend", "voiceCancel", "voicePlay", "voiceStopPlay", "photoImport"), vus);
        String html = lire("html/phone/index.html");
        for (String id : new String[] {"mt-plus", "mt-menu", "mt-m-photo", "mt-m-import", "mt-m-loc", "mt-m-voice", "mt-m-contact",
                "mt-rec-send", "mt-viewer", "mt-vclose"}) {
            assertTrue(html.contains("id=\"" + id + "\""), id);
        }
        // Échap : la page sait fermer sa couche du dessus, et dit au jeu quand il y en a une.
        assertTrue(js.contains("escape: mxEscape") && js.contains("a: 'msgOverlay'"));
    }

    @Test
    void laPageMontrePartagerEtEnregistrerEtLeursBoutonsSontLisiblesParLeJeu() throws IOException {
        String html = lire("html/phone/index.html");
        assertTrue(html.contains("id=\"pv-share\">Partager<"), "bouton « Partager » de la visionneuse");
        String js = lire("html/phone/phone.js");
        assertTrue(js.contains("add('pv-share')"), "zone de toucher de « Partager »");
        assertTrue(js.contains("add(saves[sv].id, tclip)"), "zones de toucher des « Enregistrer » du fil");
        for (String texte : new String[] {"Enregistrer", "Enregistrée", "Photo retirée", "Envoyer la photo à…",
                "Photo enregistrée", "Galerie pleine"}) {
            assertTrue(js.contains(texte), "texte absent de la page : " + texte);
        }
        String css = lire("html/phone/phone.css");
        assertTrue(css.contains(".mt-save") && css.contains(".pv-share"));
    }

    @Test
    void laPageRendLesBoutonsInutilesInvisiblesAuxTouchers() throws IOException {
        String css = lire("html/phone/phone.css");
        // « Partager » disparaît avec une photo retirée : display none, pas seulement transparent (leçon du 2026-11-27).
        assertTrue(css.contains(".pv-share.gone { display: none; }"));
    }
}
