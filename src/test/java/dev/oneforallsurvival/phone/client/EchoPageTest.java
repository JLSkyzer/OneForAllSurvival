package dev.oneforallsurvival.phone.client;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonParser;
import dev.oneforallsurvival.phone.echo.EchoService;
import dev.oneforallsurvival.phone.echo.PhoneEchoActionPacket.Action;
import dev.oneforallsurvival.phone.echo.PhoneEchoStatePacket;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/**
 * L'application Écho de la page (lot T5, tâche 10) : ce que la page borne est d'accord avec le jeu et le serveur, chaque
 * élément qu'elle cherche existe, chaque issue du serveur a une phrase, chaque état reçu est traité, ses messages sont
 * ceux que {@link EchoBridgeMessages} relit. Les états eux-mêmes se regardent en images (Edge sans fenêtre, banc).
 */
class EchoPageTest {

    private static Path ressources() {
        String racine = System.getProperty("oneforallsurvival.mainResources");
        assertNotNull(racine, "propriété oneforallsurvival.mainResources absente");
        return Paths.get(racine).resolve("assets/oneforallsurvival");
    }

    private static String lire(String chemin) throws IOException {
        return Files.readString(ressources().resolve(chemin), StandardCharsets.UTF_8).replace("\r\n", "\n");
    }

    private static String section() throws IOException {
        String js = lire("html/phone/phone.js");
        int debut = js.indexOf("Application Écho (T5, tâche 10)");
        int fin = js.indexOf("Application Photos (T4, tâche 6)", debut);
        assertTrue(debut > 0 && fin > debut, "section Écho absente");
        return js.substring(debut, fin);
    }

    private static int constante(String js, String nom) {
        Matcher m = Pattern.compile("var " + nom + " = (\\d+);").matcher(js);
        assertTrue(m.find(), nom + " absente de phone.js");
        return Integer.parseInt(m.group(1));
    }

    @Test
    void lesLimitesDeLaPageSontCellesDuJeuEtDuServeur() throws IOException {
        String js = section();
        assertEquals(EchoService.PAGE_MAX, constante(js, "EC_PAGE"), "une page pleine : « Publications précédentes »");
        assertEquals(EchoBridgeMessages.MAX_THUMBS, constante(js, "EC_THUMBS"));
        assertEquals(PhoneEchoStatePacket.MAX_TEXT, constante(js, "EC_TEXT_MAX"));
        assertTrue(lire("html/phone/index.html").contains("maxlength=\"" + PhoneEchoStatePacket.MAX_TEXT + "\""));
    }

    /** Le comportement se joue au banc (Edge) et en vrai client ; ici, qu'il reste branché et borné comme au repli. */
    @Test
    void apresUnePublicationAvecPhotoLaPageRedemandeLeFilUnNombreBorneDeFois() throws IOException {
        String js = section();
        assertEquals(PhoneFallbackEcho.THUMB_TRIES, constante(js, "EC_THUMB_TRIES"));
        assertTrue(js.contains("ecs.thumbTries = ecs.open && ecs.photo ? EC_THUMB_TRIES : 0;"), "rien ne l'arme");
        assertTrue(Pattern.compile("ecs\\.thumbTries--;\\s+askEcho\\(0\\);").matcher(js).find(), "pas décomptée");
        assertTrue(Pattern.compile("closeEchoViewer\\(\\);\\s+}\\s+awaitThumb\\(\\);").matcher(js).find(),
                "aucune page reçue ne la relance");
    }

    @Test
    void lesFilsDeLaPageSontCeuxDuServeur() throws IOException {
        Matcher m = Pattern.compile("var EC_FEEDS = \\[([^\\]]*)\\];").matcher(section());
        assertTrue(m.find());
        List<String> feeds = new ArrayList<>();
        for (String f : m.group(1).split(",")) {
            feeds.add(f.trim().replace("'", ""));
        }
        assertEquals(Arrays.stream(EchoService.Feed.values()).map(Enum::name).toList(), feeds);
        String html = lire("html/phone/index.html");
        for (String f : feeds) {
            assertTrue(html.contains("id=\"ec-tab-" + f.toLowerCase(java.util.Locale.ROOT) + "\""), f);
        }
        assertTrue(html.contains(">Pour toi<") && html.contains(">Mentions<") && html.contains(">Moi<"));
    }

    @Test
    void chaqueRefusDuServeurAUnePhraseEnFrancais() throws IOException {
        String js = section();
        int debut = js.indexOf("var EC_ISSUES = {");
        String table = js.substring(debut, js.indexOf("};", debut));
        for (PhoneEchoStatePacket.Issue issue : PhoneEchoStatePacket.Issue.values()) {
            if (issue != PhoneEchoStatePacket.Issue.OK && issue != PhoneEchoStatePacket.Issue.UNCHANGED) {
                assertTrue(table.contains("\n    " + issue.name() + ": '"), "pas de phrase pour " + issue);
            }
        }
    }

    @Test
    void chaqueEtatQueLeJeuEnvoieEstTraite() throws IOException {
        String js = section();
        List<String> kinds = new ArrayList<>(Arrays.stream(PhoneEchoStatePacket.Kind.values()).map(Enum::name).toList());
        kinds.addAll(List.of("THUMB", "THUMB_MISSING", "IMAGE", "IMAGE_MISSING"));
        for (String kind : kinds) {
            assertTrue(js.contains("raw.kind === '" + kind + "'"), "état non traité : " + kind);
        }
        for (Action action : Action.values()) {
            if (action != Action.PAGE) {
                assertTrue(js.contains("raw.action === '" + action + "'"), "issue non traitée : " + action);
            }
        }
        assertTrue(lire("html/phone/phone.js").contains("echo: onEcho"), "window.phone.echo absent");
    }

    @Test
    void toutCeQueLaSectionCherchePeutEtreTrouve() throws IOException {
        String html = lire("html/phone/index.html");
        Matcher m = Pattern.compile("\\$\\('([a-z0-9-]+)'\\)").matcher(section());
        int vus = 0;
        while (m.find()) {
            // Les identifiants complets seulement : « ec-photo- » + numéro se construit à la volée.
            if (!m.group(1).endsWith("-")) {
                assertTrue(html.contains("id=\"" + m.group(1) + "\""), "élément absent de la page : " + m.group(1));
                vus++;
            }
        }
        assertTrue(vus > 20, "la section ne cherche presque rien : " + vus);
    }

    @Test
    void lesZonesFixesSontLisiblesParLeJeu() throws IOException {
        String js = section();
        for (String id : new String[] {"ec-close", "ec-refresh", "ec-new", "ec-tab-all", "ec-tab-mentions",
                "ec-tab-mine", "ec-more", "ec-cancel", "ec-send", "ec-input", "ec-pick", "ec-unpick", "ec-official",
                "ec-pick-cancel", "ec-vback"}) {
            assertTrue(js.contains("'" + id + "'"), "zone jamais déclarée : " + id);
            assertTrue(id.matches("[a-z0-9-]{1,48}"), id);
        }
        String tout = lire("html/phone/phone.js");
        assertTrue(tout.contains("add('app-echo');"), "l'icône de l'accueil n'est pas une zone");
        assertTrue(tout.contains("add('pv-echo');"), "« Publier sur Écho » n'est pas une zone");
        assertTrue(lire("html/phone/index.html").contains(">Publier sur Écho<"));
    }

    @Test
    void lesMessagesDeLaPageSontCeuxQueLeJeuRelit() throws IOException {
        EchoRefs refs = new EchoRefs();
        refs.post(UUID.randomUUID(), UUID.randomUUID());
        String js = section();
        // Chaque geste écrit par la section, avec les clés exactes du contrat : le pont le relit.
        String[][] gestes = {
                {"send({ a: 'echoPage', feed: ecs.feed, before: before });",
                        "{\"a\":\"echoPage\",\"feed\":\"ALL\",\"before\":0}"},
                {"send({ a: 'echoPost', text: $('ec-input').value, photo: ecs.photo, official: ecs.mayOfficial && ecs.official });",
                        "{\"a\":\"echoPost\",\"text\":\"x\",\"photo\":\"\",\"official\":false}"},
                {"send({ a: 'echoLike', post: k, on: !ecs.posts[i].liked });",
                        "{\"a\":\"echoLike\",\"post\":1,\"on\":true}"},
                {"send({ a: 'echoDelete', post: k });", "{\"a\":\"echoDelete\",\"post\":1}"},
                {"send({ a: 'echoThumbs', posts: ids });", "{\"a\":\"echoThumbs\",\"posts\":[1]}"},
                {"send({ a: 'echoFull', post: k });", "{\"a\":\"echoFull\",\"post\":1}"}};
        for (String[] geste : gestes) {
            assertTrue(js.contains(geste[0]), "la page n'écrit plus : " + geste[0]);
            assertTrue(EchoBridgeMessages.toGesture(JsonParser.parseString(geste[1]).getAsJsonObject(), 1, refs)
                    .isPresent(), geste[1]);
        }
    }

    @Test
    void leTexteDUnJoueurNEstPoseQueCommeDuTexte() throws IOException {
        String js = section();
        assertTrue(js.contains("el('span', 'ec-name', p.name)"), "le nom passe par textContent (el)");
        assertTrue(js.contains("el('div', 'ec-text', p.text)"), "le texte passe par textContent (el)");
        assertFalse(js.contains("innerHTML") || js.contains("insertAdjacentHTML"));
    }

    @Test
    void laBarreDEtatPasseEnEncreSombreSurEchoPasSurSaPhoto() throws IOException {
        String js = lire("html/phone/phone.js");
        int debut = js.indexOf("function paintChrome()");
        String corps = js.substring(debut, js.indexOf("function setScreen", debut));
        assertTrue(corps.contains("contains('ec-open') && !phoneEl.classList.contains('ecv-open')"), corps);
        // Une classe d'état posée sur #phone ne sert jamais de classe à un élément (leçon du 27/11).
        String html = lire("html/phone/index.html");
        for (String etat : new String[] {"ec-open", "ecc-open", "ecp-open", "ecv-open", "ec-off", "ec-waiting",
                "ec-none", "ec-has-more", "ec-attached", "ec-may-official", "ec-as-official", "ec-pick-none"}) {
            assertFalse(Pattern.compile("class=\"[^\"]*(?<![a-z0-9-])" + etat + "(?![a-z0-9-])").matcher(html).find(),
                    "classe d'état posée sur un élément : " + etat);
        }
    }
}
