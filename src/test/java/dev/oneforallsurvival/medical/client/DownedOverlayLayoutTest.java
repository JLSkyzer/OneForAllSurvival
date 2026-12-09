package dev.oneforallsurvival.medical.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.oneforallsurvival.medical.client.DownedOverlayLayout.Layout;
import dev.oneforallsurvival.medical.client.DownedOverlayLayout.Line;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.function.ToIntFunction;
import org.junit.jupiter.api.Test;

/**
 * Lot M2, tâche 3 : la mise en page de l'écran « à terre ». Le temps va de 5:00 à 0:00 ; à 320 x 240 en français et en
 * anglais, chaque ligne tient entière (rétrécie au plus à 0,75, jamais coupée par « … ») et le bandeau reste dans
 * l'écran, au-dessus des barres de vie et de faim.
 */
class DownedOverlayLayoutTest {

    /** Les chasses de la police du jeu, à peu près (même table que {@code CareScreenLayoutTest}). */
    private static final ToIntFunction<String> FONT = s -> s.chars().map(c -> switch (c) {
        case 'i', '.', ',', ':', ';', '!', '|', '’', '\'' -> 2;
        case 'l' -> 3;
        case 't', ' ', 'I', '(', ')' -> 4;
        case 'f', 'k', '<', '>' -> 5;
        default -> 6;
    }).sum();

    private static final int[][] SIZES = {{320, 240}, {426, 240}, {480, 270}, {640, 360}, {960, 540}};

    private static JsonObject lang(String name) throws IOException {
        try (Reader r = new InputStreamReader(
                DownedOverlayLayoutTest.class.getResourceAsStream("/assets/oneforallsurvival/lang/" + name + ".json"),
                StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(r).getAsJsonObject();
        }
    }

    private static String text(JsonObject lang, String key, Object... args) {
        assertTrue(lang.has(key), "clé absente : " + key);
        return String.format(lang.get(key).getAsString(), args);
    }

    @Test
    void leTempsVaDeCinqMinutesAZero() {
        assertEquals("5:00", DownedOverlayLayout.formatTime(6000));
        assertEquals("4:59", DownedOverlayLayout.formatTime(5980));
        assertEquals("4:59", DownedOverlayLayout.formatTime(5961));
        assertEquals("4:58", DownedOverlayLayout.formatTime(5960));
        assertEquals("1:00", DownedOverlayLayout.formatTime(1200));
        assertEquals("0:59", DownedOverlayLayout.formatTime(1180));
        assertEquals("0:09", DownedOverlayLayout.formatTime(180));
        assertEquals("0:01", DownedOverlayLayout.formatTime(1));
        assertEquals("0:00", DownedOverlayLayout.formatTime(0));
        assertEquals("0:00", DownedOverlayLayout.formatTime(-5));
    }

    @Test
    void chaqueLigneTientEnEntierAToutesLesTailles() throws IOException {
        for (String name : List.of("fr_fr", "en_us")) {
            JsonObject lang = lang(name);
            for (String time : List.of("5:00", "4:59", "0:00", "12:34")) {
                String title = text(lang, DownedOverlayLayout.KEY_TITLE);
                String line = text(lang, DownedOverlayLayout.KEY_TIME, time);
                String hint = text(lang, DownedOverlayLayout.KEY_HINT);
                for (int[] s : SIZES) {
                    Layout l = DownedOverlayLayout.compute(s[0], s[1], title, line, hint, FONT);
                    String where = name + " " + s[0] + "x" + s[1] + " " + time;
                    for (Line x : List.of(l.title(), l.time(), l.hint())) {
                        assertFalse(x.text().endsWith("…"), where + " : « " + x.text() + " » coupé");
                        assertTrue(x.scale() >= DownedOverlayLayout.MIN_SCALE, where + " : échelle " + x.scale());
                        assertTrue(x.x() >= l.bandX() && x.x() + x.w() <= l.bandX() + l.bandW(),
                                where + " : « " + x.text() + " » déborde du bandeau");
                    }
                    assertEquals(title, l.title().text());
                    assertEquals(line, l.time().text());
                    assertEquals(hint, l.hint().text());
                }
            }
        }
    }

    @Test
    void leBandeauResteDansLEcranAuDessusDesBarres() throws IOException {
        JsonObject lang = lang("fr_fr");
        for (int[] s : SIZES) {
            Layout l = DownedOverlayLayout.compute(s[0], s[1], text(lang, DownedOverlayLayout.KEY_TITLE),
                    text(lang, DownedOverlayLayout.KEY_TIME, "5:00"), text(lang, DownedOverlayLayout.KEY_HINT), FONT);
            assertTrue(l.bandX() >= 0 && l.bandX() + l.bandW() <= s[0], "largeur " + s[0]);
            assertTrue(l.bandY() >= 0, "haut à " + s[1]);
            assertTrue(l.bandY() + l.bandH() <= s[1] - 59, "le bandeau couvre les barres à " + s[1]);
            // Les trois lignes se suivent sans se chevaucher, dans le bandeau.
            assertTrue(l.title().y() >= l.bandY());
            assertTrue(l.time().y() >= l.title().y() + Math.round(9 * l.title().scale()));
            assertTrue(l.hint().y() >= l.time().y() + 9);
            assertTrue(l.hint().y() + 9 <= l.bandY() + l.bandH());
            // La croix tient dans le bandeau et ne touche pas le titre.
            assertTrue(l.iconX() >= l.bandX() && l.iconX() + DownedOverlayLayout.ICON <= l.title().x());
            assertTrue(l.iconY() >= l.bandY() && l.iconY() + DownedOverlayLayout.ICON <= l.bandY() + l.bandH());
        }
    }

    /**
     * Le bandeau est dessiné par-dessus le chat : sur toute interface assez haute, un chat plein (dix lignes, à 40 px du
     * bas) passe sous lui ; sur les plus basses il reste sous la silhouette de First Aid (revue du 2026-12-09).
     */
    @Test
    void leBandeauLaisseLeChatLibreQuandOnADeLaPlace() throws IOException {
        JsonObject lang = lang("fr_fr");
        for (int[] s : SIZES) {
            Layout l = DownedOverlayLayout.compute(s[0], s[1], text(lang, DownedOverlayLayout.KEY_TITLE),
                    text(lang, DownedOverlayLayout.KEY_TIME, "5:00"), text(lang, DownedOverlayLayout.KEY_HINT), FONT);
            int chatTop = s[1] - 40 - 10 * 9;
            if (s[1] >= 300) {
                assertTrue(l.bandY() + l.bandH() <= chatTop, "le chat plein est couvert à " + s[0] + "x" + s[1]);
            }
            assertTrue(l.bandY() >= DownedOverlayLayout.TOP_CLEAR || s[1] < 140, "la silhouette est couverte à " + s[1]);
        }
    }

    @Test
    void unTexteTropLargeRetreciPuisSeCoupe() {
        Line shrunk = DownedOverlayLayout.fit("0123456789012345678901234567890123456789", 1f, 200, FONT);
        assertTrue(shrunk.scale() < 1f && shrunk.scale() >= DownedOverlayLayout.MIN_SCALE);
        assertTrue(shrunk.w() <= 200);
        Line cut = DownedOverlayLayout.fit("0".repeat(100), 1f, 200, FONT);
        assertEquals(DownedOverlayLayout.MIN_SCALE, cut.scale());
        assertTrue(cut.text().endsWith("…"));
        assertTrue(cut.w() <= 200);
    }
}
