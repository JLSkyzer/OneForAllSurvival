package dev.oneforallsurvival.police.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.oneforallsurvival.economy.client.PoliceVanilla;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import org.junit.jupiter.api.Test;

/** Les écrans du carnet et de la cellule à 320 x 240 : rien ne sort, rien ne se chevauche, aucun libellé coupé. */
class PoliceLayoutTest {

    private static final String NAME = "WWWWWWWWWWWWWWWW";
    /** Marge qu'un bouton vanilla garde de chaque côté de son texte. */
    private static final int BUTTON_PAD = 2;

    private static JsonObject lang(String code) throws IOException {
        try (Reader reader = new InputStreamReader(Objects.requireNonNull(PoliceLayoutTest.class
                .getResourceAsStream("/assets/oneforallsurvival/lang/" + code + ".json")), StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(reader).getAsJsonObject();
        }
    }

    private static int width(JsonObject lang, String key, Object... args) {
        return PoliceVanilla.width(String.format(lang.get(key).getAsString(), args));
    }

    private static void fits(JsonObject lang, int room, String key, Object... args) {
        int w = width(lang, key, args);
        assertTrue(w <= room, key + " : " + w + " px pour " + room);
    }

    private static void apart(PoliceLayout.Box panel, List<PoliceLayout.Box> boxes) {
        PoliceLayout.Box screen = new PoliceLayout.Box(0, 0, 320, 240);
        assertTrue(panel.inside(screen), "panneau : " + panel);
        for (int i = 0; i < boxes.size(); i++) {
            assertTrue(boxes.get(i).inside(panel), "hors du panneau : " + boxes.get(i) + " " + panel);
            for (int j = i + 1; j < boxes.size(); j++) {
                assertTrue(!boxes.get(i).intersects(boxes.get(j)), boxes.get(i) + " sur " + boxes.get(j));
            }
        }
    }

    @Test
    void leCarnetTientA320x240() throws IOException {
        PoliceLayout.Fine l = PoliceLayout.fine(320, 240);
        List<PoliceLayout.Box> all = new ArrayList<>(l.rows());
        all.addAll(List.of(l.title(), l.target(), l.previous(), l.next(), l.other(), l.close()));
        apart(l.panel(), all);
        assertTrue(l.rows().size() >= 5, "cinq motifs par page au moins : " + l.rows().size());
        PoliceLayout.Box label = l.rowLabel(l.rows().get(0));
        PoliceLayout.Box amount = l.rowAmount(l.rows().get(0));
        assertTrue(!label.intersects(amount) && 2 * label.w() >= 48 * 6, "48 caractères sur deux lignes : " + label.w());
        assertTrue(2 * amount.w() >= PoliceVanilla.width("1000 or 9 argent 9 cuivre"), "montant : " + amount.w());
        for (String code : new String[] {"fr_fr", "en_us"}) {
            JsonObject lang = lang(code);
            String f = PoliceLayout.FINE;
            fits(lang, l.title().w(), f + "title");
            fits(lang, l.target().w(), f + "target", NAME);
            fits(lang, l.other().w() - 2 * BUTTON_PAD, f + "other");
            fits(lang, l.other().w() - 2 * BUTTON_PAD, f + "continue");
            fits(lang, l.other().w() - 2 * BUTTON_PAD, f + "confirm");
            fits(lang, l.close().w() - 2 * BUTTON_PAD, f + "close");
            fits(lang, l.close().w() - 2 * BUTTON_PAD, f + "back");
            fits(lang, l.rows().get(0).w(), f + "label");
            fits(lang, l.rows().get(0).w(), f + "amount", 1_000_000_000L);
        }
    }

    @Test
    void laCelluleTientA320x240() throws IOException {
        for (int cuffed = 0; cuffed <= 3; cuffed++) {
            for (int held = 0; held <= 4; held++) {
                PoliceLayout.Cell l = PoliceLayout.cell(320, 240, cuffed, held, cuffed > 0 ? 5 : 0);
                List<PoliceLayout.Box> all = new ArrayList<>(l.cuffed());
                all.addAll(l.durations());
                all.addAll(l.held());
                all.addAll(l.release());
                all.addAll(List.of(l.title(), l.heldTitle(), l.open(), l.close()));
                if (l.cuffedTitle() != null) {
                    all.add(l.cuffedTitle());
                }
                if (held == 0) {
                    // La ligne « Aucun détenu » tient sous son titre, au-dessus des boutons.
                    all.add(new PoliceLayout.Box(l.heldTitle().x(), l.heldTitle().y() + 14, 100, 11));
                }
                apart(l.panel(), all);
            }
        }
        PoliceLayout.Cell l = PoliceLayout.cell(320, 240, 3, 4, 5);
        for (String code : new String[] {"fr_fr", "en_us"}) {
            JsonObject lang = lang(code);
            String c = PoliceLayout.CELL;
            fits(lang, l.title().w(), c + "title");
            fits(lang, l.cuffedTitle().w(), c + "cuffed");
            fits(lang, l.durations().get(0).w() - 2 * BUTTON_PAD, c + "minutes", 30);
            fits(lang, l.release().get(0).w() - 2 * BUTTON_PAD, c + "release");
            fits(lang, l.held().get(0).w() - 5, c + "held_row", NAME, 30);
            fits(lang, l.held().get(0).w() - 5, c + "none");
            fits(lang, l.open().w() - 2 * BUTTON_PAD, c + "open");
            fits(lang, l.close().w() - 2 * BUTTON_PAD, c + "close");
        }
    }

    @Test
    void lesDureesNeDepassentPasLeMaximum() {
        assertEquals(List.of(5, 10, 15, 20, 30),
                java.util.Arrays.stream(PoliceLayout.durations(30)).boxed().toList());
        assertEquals(List.of(5, 10), java.util.Arrays.stream(PoliceLayout.durations(12)).boxed().toList());
        assertEquals(List.of(3), java.util.Arrays.stream(PoliceLayout.durations(3)).boxed().toList());
    }
}
