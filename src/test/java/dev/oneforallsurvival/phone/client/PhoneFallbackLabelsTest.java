package dev.oneforallsurvival.phone.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.oneforallsurvival.client.web.WebScreen.Rect;
import dev.oneforallsurvival.phone.PhoneNetView;
import dev.oneforallsurvival.phone.echo.EchoService;
import dev.oneforallsurvival.phone.echo.PhoneEchoStatePacket;
import dev.oneforallsurvival.phone.net.PhoneBillingRules.Regime;
import dev.oneforallsurvival.phone.photo.PhotoRef;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.ToIntFunction;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import org.junit.jupiter.api.Test;

/**
 * Lot T5, tâche 13 : à 320 x 240, aucun libellé fixe d'un bouton d'Écho, d'Ombre ni des Annonces n'est coupé par « … »
 * en français (vu aux premières captures : « Pour… », « Menti… », « Accu… », « Les mien… »).
 */
class PhoneFallbackLabelsTest {

    /** Les chasses de la police du jeu, à peu près : 6 px, moins pour les lettres étroites. */
    private static final ToIntFunction<String> FONT = s -> s.chars().map(c -> switch (c) {
        case 'i', '.', ',', ':', ';', '!', '|', '’', '\'' -> 2;
        case 'l' -> 3;
        case 't', ' ', 'I', '(', ')' -> 4;
        case 'f', 'k', '<', '>' -> 5;
        default -> 6;
    }).sum();

    private static JsonObject french() throws IOException {
        try (Reader r = new InputStreamReader(
                PhoneFallbackLabelsTest.class.getResourceAsStream("/assets/oneforallsurvival/lang/fr_fr.json"),
                StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(r).getAsJsonObject();
        }
    }

    private static String say(Component c, JsonObject lang) {
        if (c.getContents() instanceof TranslatableContents t) {
            Object[] args = java.util.Arrays.stream(t.getArgs())
                    .map(a -> a instanceof Component inner ? say(inner, lang) : a).toArray();
            return String.format(lang.get(t.getKey()).getAsString(), args);
        }
        return c.getString();
    }

    private static List<String> cut(PhoneFallbackApp app) throws IOException {
        JsonObject lang = french();
        Rect zone = PhoneFallbackLayout.inner(PhoneFrameLayout.fit(320, 240), 9);
        List<String> out = new ArrayList<>();
        for (int scroll = 0;; scroll += 8) {
            PhoneFallbackSheet.Layout layout = app.sheet().place(zone, 9, FONT, scroll);
            for (PhoneFallbackSheet.Placed p : layout.placed()) {
                if (p instanceof PhoneFallbackSheet.Press b && !b.button().data()) {
                    String text = say(b.button().label(), lang);
                    if (PhoneFallbackLayout.button(text, b.rect().width(), FONT).cut()) {
                        out.add(text);
                    }
                }
            }
            if (scroll >= layout.maxScroll()) {
                return out;
            }
        }
    }

    private static void whole(PhoneFallbackApp app) throws IOException {
        List<String> cut = cut(app);
        assertTrue(cut.isEmpty(), "libellés coupés : " + cut);
    }

    private static List<String> cutPair(PhoneFallbackLayout.Pair pair, String left, String right) throws IOException {
        JsonObject lang = french();
        String l = lang.get("screen.oneforallsurvival.phone." + left).getAsString();
        String r = lang.get("screen.oneforallsurvival.phone." + right).getAsString();
        List<String> out = new ArrayList<>();
        if (PhoneFallbackLayout.button(l, pair.left().width(), FONT).cut()) {
            out.add(l);
        }
        if (PhoneFallbackLayout.button(r, pair.right().width(), FONT).cut()) {
            out.add(r);
        }
        return out;
    }

    private static PhoneFallbackLayout.Pair fitted(Rect left, Rect right, String leftKey, String rightKey)
            throws IOException {
        JsonObject lang = french();
        return PhoneFallbackLayout.pair(left, right,
                FONT.applyAsInt(lang.get("screen.oneforallsurvival.phone." + leftKey).getAsString()),
                FONT.applyAsInt(lang.get("screen.oneforallsurvival.phone." + rightKey).getAsString()));
    }

    @Test
    void lAccueilEtPhotosDisentLeursBoutonsEnEntier() throws IOException {
        Rect zone = PhoneFallbackLayout.inner(PhoneFrameLayout.fit(320, 240), 9);
        PhoneFallbackLayout.Home home = PhoneFallbackLayout.home(zone, 9, true, true, List.of("a", "b", "c"));
        PhoneFallbackLayout.PhotosScreen photos = PhoneFallbackLayout.photos(zone, 9);
        String[][] pairs = {{"camera.app", "photos.app"}, {"photos.previous", "photos.more"},
                {"photos.delete", "back"}, {"photos.confirm", "back"}, {"photos.save", "back"},
                {"photos.saved", "back"}};
        Rect[][] rows = {{home.camera(), home.photos()}, {photos.previous(), photos.next()},
                {photos.delete(), photos.back()}, {photos.delete(), photos.back()}, {photos.delete(), photos.back()},
                {photos.delete(), photos.back()}};
        List<String> cut = new ArrayList<>();
        for (int i = 0; i < pairs.length; i++) {
            PhoneFallbackLayout.Pair p = fitted(rows[i][0], rows[i][1], pairs[i][0], pairs[i][1]);
            cut.addAll(cutPair(p, pairs[i][0], pairs[i][1]));
            assertTrue(p.left().x() == rows[i][0].x() && p.right().x() + p.right().width()
                    == rows[i][1].x() + rows[i][1].width(), "la rangée garde ses bords");
            assertTrue(p.left().x() + p.left().width() < p.right().x(), "les deux boutons restent séparés");
        }
        assertTrue(cut.isEmpty(), "libellés coupés : " + cut);
    }

    @Test
    void uneRangeeQuiTientNeBougePasEtUneRangeeImpossibleNonPlus() {
        Rect a = new Rect(10, 0, 44, 12);
        Rect b = new Rect(56, 0, 44, 12);
        assertTrue(PhoneFallbackLayout.pair(a, b, 20, 30).equals(new PhoneFallbackLayout.Pair(a, b)));
        assertTrue(PhoneFallbackLayout.pair(a, b, 90, 90).equals(new PhoneFallbackLayout.Pair(a, b)));
    }

    @Test
    void echoDitSesLibellesEnEntier() throws IOException {
        PhoneFallbackStoreTest.Ecran screen = new PhoneFallbackStoreTest.Ecran();
        PhoneFallbackEchoTest.Images images = new PhoneFallbackEchoTest.Images();
        images.loaded = true;
        images.gallery.add(new PhotoRef(UUID.randomUUID(), 1L, false));
        images.gallery.add(new PhotoRef(UUID.randomUUID(), 2L, false));
        PhoneFallbackEcho echo = new PhoneFallbackEcho(screen, p -> {}, images, () -> 280);
        echo.enter();
        echo.accept(PhoneEchoStatePacket.page(EchoService.Feed.ALL, null, PhoneEchoStatePacket.Issue.OK, true, 3,
                List.of(new PhoneEchoStatePacket.Post(UUID.randomUUID(), "A", false, "a", null, false, 0L, 12, false,
                        true))).body());
        whole(echo);
        PhoneFallbackStoreTest.press(echo, "ec-new");
        whole(echo);
        PhoneFallbackStoreTest.press(echo, "ec-pick");
        whole(echo);
        PhoneFallbackStoreTest.press(echo, "ec-pick-use");
        whole(echo);
    }

    @Test
    void lesAnnoncesDisentLeursOngletsEnEntier() throws IOException {
        PhoneFallbackAds ads = new PhoneFallbackAds(new PhoneFallbackStoreTest.Ecran(), p -> {}, () -> 3, () -> 7);
        ads.enter();
        whole(ads);
    }

    // Lot T6, tâche 6 : l'abonnement au repli, les mêmes lignes que la page.

    private static PhoneNetView.Plan plan(Regime regime, long tariff, Long next, long unpaid, boolean suspended) {
        return new PhoneNetView.Plan(regime, tariff, next, unpaid, suspended);
    }

    /** Les lignes en français ; un « ! » devant celles d'avertissement. */
    private static List<String> abonnement(PhoneNetView.Plan plan, java.util.function.LongFunction<String> coins)
            throws IOException {
        JsonObject lang = french();
        return PhonePlanText.lines(plan, n -> Component.literal(coins.apply(n))).stream()
                .map(l -> (l.warn() ? "!" : "") + say(l.text(), lang)).toList();
    }

    @Test
    void lAbonnementDitLesLignesDeLaPage() throws IOException {
        java.util.function.LongFunction<String> c = n -> n + " cuivres";
        assertEquals(List.of("Abonnement : —"), abonnement(null, c));
        assertEquals(List.of("Abonnement : 7 cuivres par jour"), abonnement(plan(Regime.BILLED, 7, null, 0, false), c));
        assertEquals(List.of("Abonnement : 7 cuivres par jour"), abonnement(plan(Regime.BILLED, 7, 7L, 0, false), c),
                "un tarif de demain égal à celui du jour ne s'écrit pas");
        assertEquals(List.of("Abonnement : 7 cuivres par jour", "Demain : 100 cuivres", "!Impayé : 14 cuivres",
                "!Carte suspendue : seules les urgences passent"),
                abonnement(plan(Regime.BILLED, 7, 100L, 14, true), c));
        assertEquals(List.of("Abonnement : Prépayée"), abonnement(plan(Regime.PREPAID, 7, 10L, 0, false), c));
        assertEquals(List.of("Abonnement : Gratuite (fondateur)", "!Impayé : 14 cuivres"),
                abonnement(plan(Regime.FOUNDER, 7, 10L, 14, false), c), "les dettes d'avant restent dues");
    }

    /**
     * À 320 x 240 en français, chaque ligne de l'abonnement s'écrit en entier (montants à cinq coupures compris), et la
     * feuille « Carte SIM » garde sous elles « Retirer », au moins une ligne de la liste et « Retour ».
     */
    @Test
    void lAbonnementTientEnEntierA320x240() throws IOException {
        Rect zone = PhoneFallbackLayout.inner(PhoneFrameLayout.fit(320, 240), 9);
        String cinq = "1 rubis 3 émeraudes 9 or 5 argent 7 cuivres";
        for (PhoneNetView.Plan p : java.util.Arrays.asList(null, plan(Regime.BILLED, 7, null, 0, false),
                plan(Regime.BILLED, 5_000_000, 4_999_999L, 5_000_000, true), plan(Regime.PREPAID, 0, null, 0, true),
                plan(Regime.FOUNDER, 7, null, 5_000_000, true))) {
            List<String> lines = abonnement(p, n -> cinq).stream().map(s -> s.startsWith("!") ? s.substring(1) : s)
                    .toList();
            assertFalse(lines.isEmpty(), "aucune ligne d'abonnement pour " + p);
            List<PhoneFallbackLayout.Wrapped> wrapped = lines.stream()
                    .map(s -> PhoneFallbackLayout.whole(s, zone.width(), FONT)).toList();
            for (int i = 0; i < wrapped.size(); i++) {
                PhoneFallbackLayout.Wrapped w = wrapped.get(i);
                assertFalse(w.cut(), "« " + lines.get(i) + " » coupé : " + w);
                assertEquals(lines.get(i), String.join(" ", w.lines()));
                assertTrue(w.scale() >= PhoneFallbackLayout.MIN_TEXT_SCALE, lines.get(i));
                for (String l : w.lines()) {
                    assertTrue(FONT.applyAsInt(l) * w.scale() <= zone.width() + 0.01, "« " + l + " » dépasse");
                }
            }
            int block = PhoneFallbackLayout.height(wrapped, 9);
            PhoneFallbackLayout.SimSheet s = PhoneFallbackLayout.simSheet(zone, 9, List.of("a", "b", "c"), 0, block);
            assertTrue(s.remove().y() >= s.textTop() + 2 * 10 + block, "« Retirer » sur l'abonnement : " + s.remove());
            assertTrue(s.remove().y() >= s.textTop() + PhoneFallbackLayout.SIM_TEXT_LINES * 10, "jamais plus haut");
            assertFalse(s.rows().isEmpty(), "la liste n'a plus de place : " + s.list());
            assertTrue(s.back().y() + s.back().height() <= zone.y() + zone.height(), "« Retour » hors du cadre");
        }
    }

    /** Le premier passage à la ligne qui ne coupe rien : deux lignes si elles suffisent, davantage sinon. */
    @Test
    void unTexteEntierPrendLesLignesQuIlFaut() {
        assertEquals(new PhoneFallbackLayout.Wrapped(List.of("aaaa"), 1f, false),
                PhoneFallbackLayout.whole("aaaa", 90, FONT));
        PhoneFallbackLayout.Wrapped long_ = PhoneFallbackLayout.whole(
                "aaaaaaaaaa bbbbbbbbbb cccccccccc dddddddddd eeeeeeeeee", 90, FONT);
        assertEquals(5, long_.lines().size(), long_.toString());
        assertFalse(long_.cut(), long_.toString());
        assertEquals(0, PhoneFallbackLayout.height(List.of(), 9));
        assertEquals(20 + 8, PhoneFallbackLayout.height(List.of(
                new PhoneFallbackLayout.Wrapped(List.of("a", "b"), 1f, false),
                new PhoneFallbackLayout.Wrapped(List.of("c"), 0.75f, false)), 9));
    }

    @Test
    void ombreDitSesLibellesEnEntier() throws IOException {
        PhoneFallbackShadow shadow = new PhoneFallbackShadow(new PhoneFallbackStoreTest.Ecran(), p -> {}, () -> 280,
                () -> 24);
        shadow.enter();
        shadow.accept(dev.oneforallsurvival.phone.shadow.PhoneShadowStatePacket
                .home(dev.oneforallsurvival.phone.shadow.PhoneShadowStatePacket.Issue.OK, "", List.of()).body());
        whole(shadow);
    }
}
