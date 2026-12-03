package dev.oneforallsurvival.phone.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonParser;
import dev.oneforallsurvival.phone.shadow.PhoneShadowActionPacket.Action;
import dev.oneforallsurvival.phone.shadow.PhoneShadowStatePacket;
import dev.oneforallsurvival.phone.shadow.ShadowRules;
import dev.oneforallsurvival.phone.shadow.ShadowService;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/**
 * L'application Ombre de la page (lot T5, tâche 11) : ce que la page borne est d'accord avec le serveur, chaque élément
 * qu'elle cherche existe, chaque issue a une phrase, chaque état reçu est traité, ses messages sont ceux que
 * {@link ShadowBridgeMessages} relit, et rien de ce qu'écrit un joueur n'est posé autrement que comme du texte. Les
 * états eux-mêmes se regardent en images (Edge sans fenêtre, banc).
 */
class OmbrePageTest {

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
        int debut = js.indexOf("Application Ombre (T5, tâche 11)");
        int fin = js.indexOf("Application Messages (T3, tâche 10)", debut);
        assertTrue(debut > 0 && fin > debut, "section Ombre absente");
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
        assertEquals(ShadowService.PAGE_MAX, constante(js, "OM_PAGE"), "une page pleine : « Messages précédents »");
        assertEquals(ShadowRules.PSEUDO_MAX, constante(js, "OM_PSEUDO_MAX"));
        assertEquals(ShadowRules.CHANNEL_MAX, constante(js, "OM_CHANNEL_MAX"));
        assertEquals(PhoneShadowStatePacket.MAX_TEXT, constante(js, "OM_TEXT_MAX"));
        assertEquals(PhoneShadowStatePacket.MAX_CHANNELS, constante(js, "OM_CHANNELS"));
        String html = lire("html/phone/index.html");
        assertTrue(html.contains("id=\"om-pseudo\" type=\"text\" maxlength=\"" + ShadowRules.PSEUDO_MAX + "\""));
        assertTrue(html.contains("id=\"om-channel\" type=\"text\" maxlength=\"" + ShadowRules.CHANNEL_MAX + "\""));
    }

    @Test
    void lIconeDeLAccueilEstUneBoiteDeLaPage() throws IOException {
        String js = lire("html/phone/phone.js");
        int debut = js.indexOf("      add('app-phone');");
        assertTrue(debut > 0, "boîtes de l'accueil absentes");
        String accueil = js.substring(debut, js.indexOf("} else if (state.screen === 'settings')", debut));
        assertTrue(accueil.contains("add('app-shadow');"), "sans sa boîte, le jeu ne sait pas où est l'icône d'Ombre");
    }

    @Test
    void chaqueIssueDuServeurAUnePhrase() throws IOException {
        String js = section();
        int debut = js.indexOf("var OM_ISSUES = {");
        String table = js.substring(debut, js.indexOf("};", debut));
        for (PhoneShadowStatePacket.Issue issue : PhoneShadowStatePacket.Issue.values()) {
            if (issue != PhoneShadowStatePacket.Issue.OK) {
                assertTrue(Pattern.compile("(?m)^\\s+" + issue.name() + ": '.+',?$").matcher(table).find(),
                        "issue sans phrase : " + issue);
            }
        }
        assertTrue(table.contains("UNAVAILABLE: 'Ce pseudo n’est pas disponible.'"),
                "la même phrase pour un pseudo pris et pour le nom d'un joueur");
    }

    @Test
    void chaqueEtatEtChaqueGesteRendusParLeServeurSontTraites() throws IOException {
        String js = section();
        for (PhoneShadowStatePacket.Kind kind : PhoneShadowStatePacket.Kind.values()) {
            assertTrue(js.contains("raw.kind === '" + kind.name() + "'"), "état jamais traité : " + kind);
        }
        for (Action a : Action.values()) {
            if (a != Action.OPEN) { // lire ne rend pas d'issue : un accueil ou un canal répond
                assertTrue(js.contains("action === '" + a.name() + "'"), "issue jamais traitée : " + a);
            }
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
        assertTrue(vus > 20, "la section ne cherche presque rien : " + vus);
    }

    @Test
    void lesZonesSontLisiblesParLeJeu() throws IOException {
        String js = section();
        for (String id : new String[] {"om-close", "om-back", "om-leave", "om-pseudo", "om-pseudo-ok", "om-channel",
                "om-join", "om-input", "om-send", "om-more"}) {
            assertTrue(js.contains("add('" + id + "'"), "zone jamais déclarée : " + id);
        }
        assertTrue(js.contains("row.id = 'om-row-' + i;"), "les canaux de l'accueil");
        assertTrue(("om-row-" + (PhoneShadowStatePacket.MAX_CHANNELS - 1)).matches("[a-z0-9-]{1,48}"));
        String tout = lire("html/phone/phone.js");
        assertTrue(tout.contains("shadowRects(add);"), "les zones d'Ombre ne sont jamais lues");
        assertTrue(tout.contains("if (t.closest('#app-shadow')) {"), "l'icône n'ouvre rien");
    }

    @Test
    void lesMessagesDeLaPageSontCeuxQueLeJeuRelit() throws IOException {
        ShadowRefs refs = new ShadowRefs();
        refs.message(UUID.randomUUID());
        String js = section();
        // Chaque geste écrit par la section, avec les clés exactes du contrat : le pont le relit.
        String[][] gestes = {
                {"send({ a: 'shadowHome' });", "{\"a\":\"shadowHome\"}"},
                {"send({ a: 'shadowPseudo', pseudo: pseudo });", "{\"a\":\"shadowPseudo\",\"pseudo\":\"Corbeau\"}"},
                {"send({ a: 'shadowJoin', channel: name });", "{\"a\":\"shadowJoin\",\"channel\":\"quai\"}"},
                {"send({ a: 'shadowLeave', channel: name });", "{\"a\":\"shadowLeave\",\"channel\":\"quai\"}"},
                {"send({ a: 'shadowOpen', channel: oms.channel.name, before: before });",
                        "{\"a\":\"shadowOpen\",\"channel\":\"quai\",\"before\":1}"},
                {"send({ a: 'shadowSend', channel: oms.channel.name, text: words });",
                        "{\"a\":\"shadowSend\",\"channel\":\"quai\",\"text\":\"x\"}"}};
        for (String[] geste : gestes) {
            assertTrue(js.contains(geste[0]), "la page n'écrit plus : " + geste[0]);
            assertTrue(ShadowBridgeMessages.toAction(JsonParser.parseString(geste[1]).getAsJsonObject(), 1, refs)
                    .isPresent(), geste[1]);
        }
        Matcher m = Pattern.compile("send\\(\\{ a: '([A-Za-z]+)'").matcher(js);
        int vus = 0;
        while (m.find()) {
            vus++;
            assertTrue(ShadowBridgeMessages.isShadow(m.group(1)), "geste inconnu du jeu : " + m.group(1));
        }
        assertEquals(gestes.length, vus, "un geste de la page n'est pas dans la liste de ce test");
    }

    @Test
    void leTexteDUnJoueurNEstPoseQueCommeDuTexte() throws IOException {
        String js = section();
        assertTrue(js.contains("el('span', 'om-who', l.pseudo)"), "le pseudo passe par textContent (el)");
        assertTrue(js.contains("el('div', 'om-text', l.text)"), "le texte passe par textContent (el)");
        assertTrue(js.contains("el('span', 'om-row-name', c.name)"), "le nom d'un canal aussi");
        assertFalse(js.contains("innerHTML") || js.contains("insertAdjacentHTML"));
        assertFalse(js.contains("console.log"), "aucun pseudo, canal ni texte dans un journal");
    }

    @Test
    void laPageNeSaitDUnAuteurQueSonPseudo() throws IOException {
        // La ligne gardée par la page : un numéro, un pseudo, un texte, une heure, « le mien ». Rien d'autre.
        String js = section();
        int debut = js.indexOf("function cleanShadowLines(list)");
        String corps = js.substring(debut, js.indexOf("function channelAt", debut));
        Matcher m = Pattern.compile("\\bl\\.([A-Za-z]+)").matcher(corps);
        while (m.find()) {
            assertTrue(java.util.Set.of("m", "pseudo", "text", "at", "mine").contains(m.group(1)), m.group(1));
        }
    }

    @Test
    void aucunNomDeLaSectionNEcraseCeluiDUneAutre() throws IOException {
        // Toute la page est une seule portée : une seconde « function cleanLines » remplace la première sans rien dire.
        String tout = lire("html/phone/phone.js");
        Matcher m = Pattern.compile("(?m)^  (function|var) ([A-Za-z0-9_]+)").matcher(section());
        int vus = 0;
        while (m.find()) {
            vus++;
            Matcher partout = Pattern.compile("(?m)^  (?:function|var) " + m.group(2) + "(?![A-Za-z0-9_])").matcher(tout);
            assertEquals(1, partout.results().count(), "nom déclaré deux fois : " + m.group(2));
        }
        assertTrue(vus > 30, "la section déclare presque rien : " + vus);
    }

    @Test
    void ombreEstSombreEtSaPastilleNaNiSonNiBandeau() throws IOException {
        String js = lire("html/phone/phone.js");
        int debut = js.indexOf("function paintChrome()");
        String corps = js.substring(debut, js.indexOf("function setScreen", debut));
        assertTrue(corps.contains("&& !phoneEl.classList.contains('om-open')"), corps);
        int news = js.indexOf("function shadowNews(key)");
        String arrivee = js.substring(news, js.indexOf("function shadowOutcome", news));
        assertFalse(arrivee.contains("toast(") || arrivee.contains("showAlert("), "ni bandeau ni alerte");
        // Une classe d'état posée sur #phone ne sert jamais de classe à un élément (leçon du 27/11).
        String html = lire("html/phone/index.html");
        for (String etat : new String[] {"om-open", "om-is-wait", "om-is-first", "om-is-home", "om-is-channel",
                "om-is-off", "om-is-none", "om-is-quiet", "om-is-loading", "om-is-more"}) {
            assertFalse(Pattern.compile("class=\"[^\"]*(?<![a-z0-9-])" + etat + "(?![a-z0-9-])").matcher(html).find(),
                    "classe d'état posée sur un élément : " + etat);
        }
    }
}
