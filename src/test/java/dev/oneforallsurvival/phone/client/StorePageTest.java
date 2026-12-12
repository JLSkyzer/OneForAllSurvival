package dev.oneforallsurvival.phone.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonParser;
import dev.oneforallsurvival.phone.apps.AdsBook;
import dev.oneforallsurvival.phone.apps.AdsService;
import dev.oneforallsurvival.phone.apps.MapService;
import dev.oneforallsurvival.phone.store.PhoneStoreStatePacket;
import dev.oneforallsurvival.phone.store.StoreApp;
import dev.oneforallsurvival.client.web.WebMessage;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/**
 * L'App Store et ses applis dans la page (lot T5, tâche 12) : les applis de la page sont celles du serveur, chaque
 * élément cherché existe, chaque issue a une phrase, chaque état reçu est traité, les gestes sont ceux que
 * {@link StoreBridgeMessages} relit, et rien de ce qu'écrit un joueur n'est posé autrement que comme du texte. Les états
 * eux-mêmes se regardent en images (Edge sans fenêtre, banc).
 */
class StorePageTest {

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
        int debut = js.indexOf("Applications de l’App Store (T5, tâche 12)");
        int fin = js.indexOf("Application Ombre (T5, tâche 11)", debut);
        assertTrue(debut > 0 && fin > debut, "section de l'App Store absente");
        return js.substring(debut, fin);
    }

    /** {@code var NOM = { clé: 'valeur', … };} */
    private static Map<String, String> table(String js, String nom) {
        int debut = js.indexOf("var " + nom + " = {");
        assertTrue(debut >= 0, nom + " absente");
        Matcher m = Pattern.compile("([A-Za-z_]+): '([^']*)'").matcher(js.substring(debut, js.indexOf("};", debut)));
        Map<String, String> table = new LinkedHashMap<>();
        while (m.find()) {
            table.put(m.group(1), m.group(2));
        }
        return table;
    }

    @Test
    void lesApplisDeLaPageSontCellesDuServeur() throws IOException {
        String js = section();
        String html = lire("html/phone/index.html");
        Map<String, String> pages = table(js, "MI_APPS");
        assertEquals(StoreApp.values().length, pages.size(), pages.toString());
        for (StoreApp app : StoreApp.values()) {
            String page = pages.get(app.id());
            assertNotNull(page, "appli sans page : " + app.id());
            assertNotNull(table(js, "STORE_NAMES").get(app.id()), "appli sans nom : " + app.id());
            assertNotNull(table(js, "STORE_DESCS").get(app.id()), "appli sans description : " + app.id());
            assertTrue(html.contains("class=\"app gone\" id=\"app-" + page + "\""), "icône cachée au départ : " + page);
        }
        assertTrue(html.contains("class=\"app\" id=\"app-store\""), "le magasin est sur chaque téléphone");
    }

    @Test
    void lesIconesSontDesBoitesDeLaPageEtOuvrentLesPages() throws IOException {
        String js = lire("html/phone/phone.js");
        int debut = js.indexOf("      add('app-phone');");
        assertTrue(debut > 0, "boîtes de l'accueil absentes");
        String accueil = js.substring(debut, js.indexOf("} else if (state.screen === 'settings')", debut));
        for (String id : new String[] {"app-store", "app-ads", "app-map", "app-notes", "app-town"}) {
            assertTrue(accueil.contains("add('" + id + "');"), "sans sa boîte, le jeu ne trouve pas " + id);
        }
        assertTrue(js.contains("t.closest('#app-store, #app-ads, #app-map, #app-notes, #app-town')"), "les icônes n'ouvrent rien");
        assertTrue(js.contains("miRects(add);") && js.contains("miTap(t);") && js.contains("|| miKey(e)")
                && js.contains("miView(v);") && js.contains("store: onStore"), "section non branchée");
        int chrome = js.indexOf("function paintChrome()");
        assertTrue(js.substring(chrome, js.indexOf("function setScreen", chrome))
                .contains("|| phoneEl.classList.contains('mi-open'))"), "pages claires : barre d'état sombre");
    }

    @Test
    void chaqueIssueDuServeurAUnePhrase() throws IOException {
        Map<String, String> phrases = table(section(), "MI_ISSUES");
        for (PhoneStoreStatePacket.Issue issue : PhoneStoreStatePacket.Issue.values()) {
            if (issue != PhoneStoreStatePacket.Issue.OK && issue != PhoneStoreStatePacket.Issue.ALREADY) {
                assertNotNull(phrases.get(issue.name()), "issue sans phrase : " + issue);
            }
        }
    }

    @Test
    void chaqueEtatDuServeurTrouveSaPage() throws IOException {
        String js = section();
        int debut = js.indexOf("function miPageOf(raw)");
        String corps = js.substring(debut, js.indexOf("function onStore", debut));
        for (PhoneStoreStatePacket.Kind kind : PhoneStoreStatePacket.Kind.values()) {
            assertTrue(corps.contains("'" + kind.name() + "'"), "état sans page : " + kind);
        }
    }

    @Test
    void toutCeQueLaSectionCherchePeutEtreTrouve() throws IOException {
        String html = lire("html/phone/index.html");
        Matcher m = Pattern.compile("\\$\\('([a-z0-9-]+)'\\)").matcher(section());
        while (m.find()) {
            if (!m.group(1).endsWith("-")) { // un préfixe complété à l'exécution
                assertTrue(html.contains("id=\"" + m.group(1) + "\""), "id absent de index.html : " + m.group(1));
            }
        }
        for (String id : new String[] {"mi-store", "store-close", "store-list", "store-error", "mi-notes", "nt-close",
                "nt-add", "nt-back", "nt-save", "nt-input", "nt-delete", "mi-ads", "ad-close", "ad-add", "ad-cancel", "ad-post",
                "ad-tab-all", "ad-tab-mine", "ad-more", "ad-title", "ad-price", "ad-text", "ad-number", "ad-list", "mi-map", "mp-close", "mp-refresh", "mp-plot", "mp-marks", "mp-legend",
                "mp-span", "mp-others", "mp-error"}) {
            assertTrue(html.contains("id=\"" + id + "\""), id);
        }
        for (StoreApp app : StoreApp.values()) {
            assertTrue(("store-open-" + app.id()).matches("[a-z0-9-]{1,48}"), "boîte illisible par le jeu : " + app);
        }
    }

    @Test
    void lesGestesDeLaPageSontConnusDuJeu() throws IOException {
        Matcher m = Pattern.compile("\\{ a: '([A-Za-z]+)'").matcher(section());
        int vus = 0;
        while (m.find()) {
            vus++;
            assertTrue(StoreBridgeMessages.isStore(m.group(1)), "geste inconnu du jeu : " + m.group(1));
        }
        assertTrue(vus >= 3, "la section n'envoie presque rien : " + vus);
        assertTrue(section().contains("{ a: 'storeBuy', app: app, price: item.price }"), "le prix montré part avec l'achat");
    }

    @Test
    void leSecondToucherDObtenirNeRepartPas() throws IOException {
        String js = section();
        int debut = js.indexOf("function storeBuy(app)");
        assertTrue(js.substring(debut, js.indexOf("function storeRemove", debut)).contains("if (sts.busy ||"), "double achat");
    }

    @Test
    void uneNoteLonguePartEnMorceauxQueLeJeuPorte() throws IOException {
        Matcher m = Pattern.compile("var NT_PART = ([0-9]+);").matcher(section());
        assertTrue(m.find(), "NT_PART absente");
        int morceau = Integer.parseInt(m.group(1));
        assertTrue((long) morceau * StoreRefs.NOTE_PARTS >= 20_000, "le plus haut réglage de noteMaxText tient");
        assertTrue(morceau * 2 + 200 <= WebMessage.MAX_LENGTH, "un morceau de guillemets tient dans un message");
        assertTrue(section().contains("{ a: 'noteSave', note: nts.k, part: i, parts: parts.length, text: parts[i] }"));
        StoreRefs refs = new StoreRefs();
        assertEquals(1, StoreBridgeMessages.toActions(JsonParser.parseString(
                "{\"a\":\"noteSave\",\"note\":0,\"part\":0,\"parts\":1,\"text\":\"x\"}").getAsJsonObject(), 1, refs).size());
    }

    @Test
    void lesLimitesDesAnnoncesSontCellesDuServeur() throws IOException {
        String js = section();
        assertEquals(AdsService.PAGE_MAX, constante(js, "AD_PAGE"), "une page pleine : « Annonces plus anciennes »");
        assertEquals(AdsBook.MAX_TITLE, constante(js, "AD_TITLE_MAX"));
        assertEquals(AdsBook.MAX_TEXT, constante(js, "AD_TEXT_MAX"));
        assertEquals(AdsBook.MAX_PRICE, constante(js, "AD_PRICE_MAX"));
        String html = lire("html/phone/index.html");
        assertTrue(html.contains("id=\"ad-title\" type=\"text\" maxlength=\"" + AdsBook.MAX_TITLE + "\""));
        assertTrue(html.contains("id=\"ad-price\" type=\"text\" maxlength=\"" + AdsBook.MAX_PRICE + "\""));
        assertTrue(html.contains("id=\"ad-text\" maxlength=\"" + AdsBook.MAX_TEXT + "\""));
        assertTrue(js.contains("{ a: 'adsPost', title: f.title, text: f.text, price: f.price, number: ads.withNumber }"));
        assertTrue(js.contains("el('div', 'ad-body', a.text)") && js.contains("el('div', 'ad-name', a.title)")
                && js.contains("el('div', 'ad-cost', a.price)"), "le texte d'un joueur passe par textContent (el)");
    }

    private static int constante(String js, String nom) {
        Matcher m = Pattern.compile("var " + nom + " = ([0-9]+);").matcher(js);
        assertTrue(m.find(), nom + " absente de phone.js");
        return Integer.parseInt(m.group(1));
    }

    @Test
    void laCarteDitLesEtatsDuServeurLeNordEnHaut() throws IOException {
        String js = section();
        Map<String, String> etats = table(js, "MP_STATES");
        for (MapService.State state : MapService.State.values()) {
            assertNotNull(etats.get(state.name()), "état d'antenne sans phrase : " + state);
        }
        assertEquals(StoreRefs.MAP_SHOWN, constante(js, "MP_SHOWN"));
        // Le nord est vers les Z décroissants : plus petit z, plus haut dans le carré ; le gisement le suit.
        assertTrue(js.contains("mark.style.top = (100 * (z - square.z) / square.side) + '%';"), "nord en haut");
        assertTrue(js.contains("Math.atan2(dx, -dz)"), "gisement : zéro vers le nord");
        assertTrue(js.contains("el('div', 'mp-operator', a.operator || 'Antenne')"), "le nom d'un opérateur est du texte");
    }

    @Test
    void rienNEstPoseAutrementQueCommeDuTexteNiJournalise() throws IOException {
        String js = section();
        assertFalse(js.contains("innerHTML") || js.contains("insertAdjacentHTML"));
        assertFalse(js.contains("console."), "aucun texte, nom ni numéro dans un journal");
    }

    @Test
    void lesClassesDesPagesNeReprennentAucuneClasseDeLaPage() throws IOException {
        // « .mini » désignait déjà les vignettes des fonds d'écran : repris pour les pages, il les déformait.
        String css = lire("html/phone/phone.css");
        int debut = css.indexOf("Applications de l’App Store (T5, tâche 12)");
        assertTrue(debut > 0, "styles de l'App Store absents");
        Matcher m = Pattern.compile("(?m)^\\.([a-z][a-z0-9-]*)").matcher(css.substring(debut));
        while (m.find()) {
            String classe = m.group(1);
            assertFalse(Pattern.compile("\\." + classe + "(?![a-z0-9-])").matcher(css.substring(0, debut)).find(),
                    "classe déjà prise plus haut : " + classe);
        }
    }
}
