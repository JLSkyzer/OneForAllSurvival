package dev.oneforallsurvival.phone.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.oneforallsurvival.townhall.app.PhoneTownActionPacket;
import dev.oneforallsurvival.townhall.app.PhoneTownStatePacket;
import dev.oneforallsurvival.townhall.desk.DeskAction;
import dev.oneforallsurvival.townhall.desk.DeskTab;
import dev.oneforallsurvival.townhall.desk.TownDesk;
import dev.oneforallsurvival.townhall.desk.TownDeskStatePacket;
import dev.oneforallsurvival.townhall.desk.TownDeskView;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/** L'appli Mairie côté client (lot Maire M4) : ce qu'elle montre et ce qu'elle envoie, sans écran. */
class TownControllerTest {

    private final List<PhoneTownActionPacket> sent = new ArrayList<>();
    private final TownController town = new TownController(() -> 4, sent::add,
            (key, args) -> key + (args.length == 0 ? "" : Arrays.toString(args)), amount -> amount + "c",
            millis -> "quand", () -> 80);

    private static final String DESK = TownController.DESK;

    private PhoneTownActionPacket last() {
        return sent.get(sent.size() - 1);
    }

    private void answer(boolean write, TownDeskView view, TownDesk.Result result) {
        town.accept(new PhoneTownStatePacket(4, PhoneTownStatePacket.Issue.OK, write, 500L,
                new TownDeskStatePacket(view.tab(), 0, 1, result, view)));
    }

    private static TownDeskView.Taxes taxes(long now) {
        return new TownDeskView.Taxes(List.of(new TownDeskView.Setting(DeskAction.SALES_TAX, "", "", now, -1L, 20L)));
    }

    private static TownDeskView.Networks networks() {
        return new TownDeskView.Networks(1, 1000L, 50L, 60L, 70L, List.of(),
                List.of(new TownDeskView.Network(true, "Volta", "Ada", 2, 1, 0, 33L, 5L, -1L, 6L, -1L)));
    }

    private int act(TownScreen screen, String label) {
        for (TownScreen.Item item : screen.items()) {
            for (TownScreen.Act a : item.acts()) {
                if (a.label().equals(label)) {
                    return a.k();
                }
            }
        }
        for (TownScreen.Act a : screen.foot()) {
            if (a.label().equals(label)) {
                return a.k();
            }
        }
        throw new AssertionError("geste absent : " + label + " dans " + screen);
    }

    @Test
    void ouvrirDemandeLeTresor() {
        town.open();
        assertEquals(DeskTab.TREASURY.ordinal(), last().desk().tab());
        assertNull(last().desk().action());
        assertEquals(4, last().session());
        assertFalse(town.screen().message().isEmpty());
    }

    @Test
    void leLecteurNAQueQuatreOngletsEtAucunGeste() {
        town.open();
        town.tab("TAXES");
        answer(false, taxes(5), null);
        TownScreen screen = town.screen();
        assertEquals(4, screen.tabs().size(), screen.tabs().toString());
        assertTrue(screen.tabs().stream().noneMatch(t -> t.id().equals("NETWORKS")));
        assertTrue(screen.items().stream().allMatch(i -> i.acts().isEmpty()));
        assertTrue(screen.head().contains(TownController.APP + "read_only"));
    }

    @Test
    void monterUnTauxSeConfirmeEtLeBaisserPartSeul() {
        town.open();
        town.tab("TAXES");
        answer(true, taxes(5), null);
        assertEquals(5, town.screen().tabs().size());
        town.press(act(town.screen(), DESK + "change"));
        assertNotNull(town.screen().form());
        town.submit(Map.of("value", "8", "reason", ""));
        assertFalse(town.screen().form().error().isEmpty(), "le motif manque");
        town.submit(Map.of("value", "21", "reason", "routes"));
        assertTrue(town.screen().form().error().startsWith(DESK + "above_max"), town.screen().form().error());
        int before = sent.size();
        town.submit(Map.of("value", "8", "reason", "routes"));
        assertNotNull(town.screen().confirm(), "monter se confirme");
        assertEquals(before, sent.size(), "rien avant la confirmation");
        town.confirm();
        assertEquals(DeskAction.SALES_TAX, last().desk().action());
        assertEquals(8L, last().desk().value());
        assertEquals("routes", last().desk().reason());

        answer(true, taxes(5), TownDesk.Result.DONE);
        assertEquals(DESK + "result.done", town.screen().status());
        town.press(act(town.screen(), DESK + "change"));
        town.submit(Map.of("value", "2", "reason", "moins"));
        assertNull(town.screen().confirm());
        assertEquals(2L, last().desk().value());
    }

    @Test
    void laSuppressionSeFaitEnDeuxTemps() {
        town.open();
        town.tab("NETWORKS");
        answer(true, networks(), null);
        town.press(act(town.screen(), DESK + "network.remove"));
        town.submit(Map.of("reason", "panne"));
        assertEquals(DeskAction.SUPPLIER_REMOVE_ASK, last().desk().action());
        assertNull(town.screen().confirm(), "pas avant l'accord du serveur");
        answer(true, networks(), TownDesk.Result.DONE);
        assertNotNull(town.screen().confirm());
        assertTrue(town.screen().confirm().danger());
        town.confirm();
        assertEquals(DeskAction.SUPPLIER_REMOVE_CONFIRM, last().desk().action());
        assertEquals("Volta", last().desk().target());
    }

    @Test
    void uneDemandeRefuseeNOuvrePasLaConfirmation() {
        town.open();
        town.tab("NETWORKS");
        answer(true, networks(), null);
        town.press(act(town.screen(), DESK + "network.remove"));
        town.submit(Map.of("reason", "panne"));
        answer(true, networks(), TownDesk.Result.NOT_FOUND);
        assertNull(town.screen().confirm());
    }

    @Test
    void uneAnnonceDemandeTitreEtTexte() {
        town.open();
        town.tab("ANNOUNCEMENTS");
        answer(true, new TownDeskView.Announcements(2, 3, 40, 200, List.of()), null);
        town.press(act(town.screen(), TownController.APP + "announce"));
        town.submit(Map.of("title", "Marché", "text", "  "));
        assertFalse(town.screen().form().error().isEmpty());
        town.submit(Map.of("title", "Marché", "text", "Samedi."));
        assertEquals(DeskAction.ANNOUNCE, last().desk().action());
        assertEquals("Marché", last().desk().target());
        assertEquals("Samedi.", last().desk().text());
        int envois = sent.size();
        town.submit(Map.of("title", "Marché", "text", "Samedi."));
        assertEquals(envois, sent.size(), "pas deux annonces pour deux touchers");
        answer(true, new TownDeskView.Announcements(0, 3, 40, 200, List.of()), TownDesk.Result.DAILY_LIMIT);
        assertNotNull(town.screen().form(), "refusée : la saisie reste");
        assertEquals(DESK + "result.daily_limit", town.screen().form().error());
        town.submit(Map.of("title", "Marché", "text", "Samedi."));
        town.accept(new PhoneTownStatePacket(4, PhoneTownStatePacket.Issue.NO_NETWORK, false, 0L, null));
        assertNotNull(town.screen().form(), "réseau perdu : la saisie reste");
        town.submit(Map.of("title", "Marché", "text", "Samedi."));
        answer(true, new TownDeskView.Announcements(1, 3, 40, 200, List.of()), TownDesk.Result.DONE);
        assertNull(town.screen().form());
    }

    @Test
    void uneSuppressionRefuseeAvantLeBureauNeRevientPas() {
        town.open();
        town.tab("NETWORKS");
        answer(true, networks(), null);
        town.press(act(town.screen(), DESK + "network.remove"));
        town.submit(Map.of("reason", "panne"));
        town.accept(new PhoneTownStatePacket(4, PhoneTownStatePacket.Issue.NO_NETWORK, false, 0L, null));
        answer(true, networks(), TownDesk.Result.DONE);
        assertNull(town.screen().confirm(), "un autre geste réussi ne ressort pas la suppression");
    }

    @Test
    void lOngletReseauxRefuseRevientAuTresor() {
        town.open();
        town.tab("NETWORKS");
        town.accept(new PhoneTownStatePacket(4, PhoneTownStatePacket.Issue.NOT_ALLOWED, false, 0L, null));
        assertEquals(DeskTab.TREASURY.ordinal(), last().desk().tab());
    }

    @Test
    void uneReponseDUneAutreSessionOuDUnOngletQuitteEstIgnoree() {
        town.open();
        town.tab("RECORD");
        town.accept(new PhoneTownStatePacket(9, PhoneTownStatePacket.Issue.OK, true, 1L,
                new TownDeskStatePacket(DeskTab.RECORD, 0, 1, null, new TownDeskView.Record(List.of("x")))));
        answer(true, taxes(5), null);
        assertTrue(town.screen().items().isEmpty());
        answer(true, new TownDeskView.Record(List.of("ligne")), null);
        assertEquals("ligne", town.screen().items().get(0).detail());
    }

    @Test
    void unRefusDitPourquoi() {
        town.open();
        town.accept(new PhoneTownStatePacket(4, PhoneTownStatePacket.Issue.NO_NETWORK, false, 0L, null));
        assertEquals(TownController.APP + "issue.no_network", town.screen().message());
    }

    // --- Le pont de la page -----------------------------------------------------------------------------------

    private static JsonObject message(String json) {
        return JsonParser.parseString(json).getAsJsonObject();
    }

    @Test
    void lePontNAcceptePlusOuMoinsQueSesChamps() {
        assertTrue(TownBridgeMessages.handle(message("{\"a\":\"townOpen\"}"), town));
        int before = sent.size();
        for (String bad : new String[] {"{\"a\":\"townTab\"}", "{\"a\":\"townTab\",\"tab\":3}",
                "{\"a\":\"townTurn\",\"delta\":7}", "{\"a\":\"townAct\",\"k\":1.5}",
                "{\"a\":\"townOpen\",\"x\":1}", "{\"a\":\"townSubmit\",\"uuid\":\"z\"}",
                "{\"a\":\"townSubmit\",\"value\":4}", "{\"a\":\"townPay\"}"}) {
            assertFalse(TownBridgeMessages.handle(message(bad), town), bad);
        }
        assertEquals(before, sent.size(), "aucun envoi pour un message refusé");
    }

    @Test
    void lEcranSEcritPourLaPage() {
        town.open();
        town.tab("TAXES");
        answer(true, taxes(5), null);
        JsonObject o = TownBridgeMessages.screen(town.screen());
        assertEquals(5, o.getAsJsonArray("tabs").size());
        assertEquals(1, o.getAsJsonArray("items").size());
        assertFalse(o.has("form"));
        town.press(act(town.screen(), DESK + "change"));
        assertEquals(2, TownBridgeMessages.screen(town.screen()).getAsJsonObject("form").getAsJsonArray("fields")
                .size());
    }

    /** Tout geste que la section de la page envoie est connu du jeu, et chaque identifiant cherché existe. */
    @Test
    void laPageEtLeJeuParlentLeMemeContrat() throws IOException {
        String root = System.getProperty("oneforallsurvival.mainResources");
        assertNotNull(root);
        String js = Files.readString(Paths.get(root).resolve("assets/oneforallsurvival/html/phone/phone.js"),
                StandardCharsets.UTF_8);
        String html = Files.readString(Paths.get(root).resolve("assets/oneforallsurvival/html/phone/index.html"),
                StandardCharsets.UTF_8);
        int from = js.indexOf("Application Mairie (lot Maire M4)");
        int to = js.indexOf("Faux serveur (#mock)", from);
        assertTrue(from > 0 && to > from, "section absente");
        String section = js.substring(from, to);
        // La page de l’appli s’inscrit dans miPages : avant sa déclaration, tout phone.js s’arrête au chargement.
        assertTrue(from > js.indexOf("var miPages = {}"), "la section doit suivre la déclaration de miPages");
        Matcher gestures = Pattern.compile("a: '([A-Za-z]+)'").matcher(section);
        int seen = 0;
        while (gestures.find()) {
            seen++;
            assertTrue(TownBridgeMessages.isTown(gestures.group(1)), gestures.group(1));
        }
        assertTrue(seen >= 7, "la section n'envoie presque rien : " + seen);
        Matcher ids = Pattern.compile("\\$\\('([a-z0-9-]+)'\\)").matcher(section);
        while (ids.find()) {
            assertTrue(html.contains("id=\"" + ids.group(1) + "\""), "id absent : " + ids.group(1));
        }
    }
}
