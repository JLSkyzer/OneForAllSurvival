package dev.oneforallsurvival.phone.client;

import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.oneforallsurvival.client.web.WebScreen.Rect;
import dev.oneforallsurvival.phone.echo.EchoService;
import dev.oneforallsurvival.phone.echo.PhoneEchoStatePacket;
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
            Object[] args = t.getArgs();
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
