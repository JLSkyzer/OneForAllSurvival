package dev.oneforallsurvival.hospital.surgery;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.oneforallsurvival.hospital.client.OperationLayout;
import dev.oneforallsurvival.hospital.client.OperationLayout.Line;
import dev.oneforallsurvival.hospital.client.OperationLayout.Row;
import dev.oneforallsurvival.medical.client.CareScreenLayout.Box;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.function.ToIntFunction;
import org.junit.jupiter.api.Test;

/**
 * Lot M5, tâche 10 : les trois écrans de l'opération avec les textes français, à l'interface 320 x 240 (et 640 x 360) :
 * rien n'est coupé, rien ne se chevauche, rien ne sort de son cadre.
 */
class OperationLayoutTest {

    /** Les chasses de la police du jeu, à peu près (même table que {@code CareScreenLayoutTest}). */
    private static final ToIntFunction<String> FONT = s -> s.chars().map(c -> switch (c) {
        case 'i', '.', ',', ':', ';', '!', '|', '’', '\'' -> 2;
        case 'l' -> 3;
        case 't', ' ', 'I', '(', ')' -> 4;
        case 'f', 'k', '<', '>' -> 5;
        default -> 6;
    }).sum();

    private static final int[][] TAILLES = {{320, 240}, {640, 360}};
    private static final String LONG_NOM = "WWWWWWWWWWWWWWWW";
    private static final String[] OPERATIONS = {"internal_bleeding", "open_fracture", "severe_infection"};

    private static JsonObject json(String path) {
        try (Reader r = new InputStreamReader(OperationLayoutTest.class.getResourceAsStream(path),
                StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(r).getAsJsonObject();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private static final JsonObject FR = json("/assets/oneforallsurvival/lang/fr_fr.json");

    private static String tr(String key, Object... args) {
        assertTrue(FR.has(key), "clé française manquante : " + key);
        return String.format(FR.get(key).getAsString(), args);
    }

    private static List<String> instruments(String operation) {
        List<String> noms = new ArrayList<>();
        for (JsonElement step : json("/data/oneforallsurvival/hospital/operations/" + operation + ".json")
                .getAsJsonArray("steps")) {
            noms.add(tr("item." + step.getAsString().replace(':', '.')));
        }
        return noms;
    }

    /** La fiche la plus chargée : suspendue, mauvais geste, erreurs, instrument attendu. */
    private static OperationLayout.Texts chargee(String operation, List<String> noms, int done, String dernier) {
        return OperationLayout.texts(OperationLayoutTest::tr, "operation.oneforallsurvival." + operation, LONG_NOM, noms,
                done, true, 12, OperationRules.StepResult.WRONG, dernier);
    }

    private static Box of(Line l) {
        return new Box(l.x(), l.y(), l.w(), Math.round(OperationLayout.FONT_H * l.scale()));
    }

    /** Ni coupé, ni plus large que sa boîte, dans le cadre, sans chevauchement. */
    private static void propre(List<Line> lines, Box cadre, String ou) {
        List<Box> prises = new ArrayList<>();
        for (Line l : lines) {
            assertFalse(l.text().contains("…"), ou + " : ligne coupée « " + l.text() + " »");
            assertTrue(Math.round(FONT.applyAsInt(l.text()) * l.scale()) <= l.w(), ou + " : trop large : " + l.text());
            Box b = of(l);
            assertTrue(b.inside(cadre), ou + " : hors cadre : " + l.text() + " " + b + " dans " + cadre);
            for (Box autre : prises) {
                assertFalse(b.intersects(autre), ou + " : chevauchement : " + l.text() + " " + b + " / " + autre);
            }
            prises.add(b);
        }
    }

    private static List<Line> toutes(OperationLayout.Sheet s) {
        List<Line> out = new ArrayList<>(s.header());
        for (Row r : s.rows()) {
            out.addAll(r.name());
            out.add(r.status());
        }
        out.addAll(s.notes());
        out.addAll(s.footer());
        return out;
    }

    @Test
    void laFicheDitToutSansRienCouper() {
        for (String operation : OPERATIONS) {
            List<String> noms = instruments(operation);
            for (String dernier : noms) {
                for (int[] t : TAILLES) {
                    String ou = operation + " " + t[0] + "x" + t[1];
                    OperationLayout.Sheet s = OperationLayout.sheet(t[0], t[1], chargee(operation, noms, 2, dernier),
                            OperationLayoutTest::tr, FONT);
                    assertTrue(s.panel().inside(new Box(0, 0, t[0], t[1])), ou + " : panneau " + s.panel());
                    assertEquals(noms.size(), s.rows().size(), ou + " : toutes les étapes sont là");
                    propre(toutes(s), s.panel(), ou);
                    for (Row r : s.rows()) {
                        assertTrue(r.zone().inside(s.panel()), ou + " : ligne d'étape hors cadre");
                        assertTrue(r.icon().inside(r.zone()) && r.check().inside(r.zone()), ou + " : icône hors ligne");
                        for (Line l : r.name()) {
                            assertFalse(of(l).intersects(r.icon()), ou + " : nom sur l'icône");
                        }
                    }
                    assertEquals(OperationLayout.Mark.DONE, s.rows().get(1).mark());
                    assertEquals(OperationLayout.Mark.CURRENT, s.rows().get(2).mark());
                    assertEquals(OperationLayout.Mark.TODO, s.rows().get(3).mark());
                    String texte = String.join(" ", toutes(s).stream().map(Line::text).toList());
                    assertTrue(texte.contains(noms.get(2)), ou + " : instrument attendu : " + texte);
                    assertTrue(texte.contains(tr("operation.oneforallsurvival." + operation).split(" ")[0]), texte);
                }
            }
        }
    }

    @Test
    void uneLongueSuiteMontreLEtapeAttendueEtCompteLeReste() {
        List<String> noms = new ArrayList<>();
        for (int i = 0; i < 32; i++) {
            noms.add(tr("item.hospitals.surgicalscissors"));
        }
        for (int done : new int[] {0, 15, 31}) {
            OperationLayout.Sheet s = OperationLayout.sheet(320, 240, chargee("open_fracture", noms, done, noms.get(0)),
                    OperationLayoutTest::tr, FONT);
            assertTrue(s.panel().inside(new Box(0, 0, 320, 240)), "panneau " + s.panel());
            assertTrue(s.rows().stream().anyMatch(r -> r.index() == done), "étape attendue absente : " + done);
            assertTrue(s.rows().size() < 32 && !s.notes().isEmpty(), "le reste est annoncé");
            propre(toutes(s), s.panel(), "32 étapes, " + done);
        }
    }

    @Test
    void leConsentementTientAvecSesDeuxBoutons() {
        for (String operation : OPERATIONS) {
            for (int[] t : TAILLES) {
                String ou = operation + " " + t[0] + "x" + t[1];
                OperationLayout.Consent c = OperationLayout.consent(t[0], t[1], OperationLayoutTest::tr, LONG_NOM,
                        "operation.oneforallsurvival." + operation, 30, FONT);
                assertTrue(c.panel().inside(new Box(0, 0, t[0], t[1])), ou + " : panneau " + c.panel());
                propre(c.lines(), c.panel(), ou);
                assertTrue(c.accept().inside(c.panel()) && c.refuse().inside(c.panel()), ou + " : boutons");
                assertFalse(c.accept().intersects(c.refuse()), ou);
                for (Line l : c.lines()) {
                    assertFalse(of(l).intersects(c.accept()) || of(l).intersects(c.refuse()), ou + " : " + l.text());
                }
                assertTrue(FONT.applyAsInt(tr("screen.oneforallsurvival.operation.consent.accept")) <= c.accept().w() - 6);
                assertTrue(FONT.applyAsInt(tr("screen.oneforallsurvival.operation.consent.refuse")) <= c.refuse().w() - 6);
                String texte = String.join(" ", c.lines().stream().map(Line::text).toList());
                assertTrue(texte.contains(LONG_NOM) && texte.contains("30"), texte);
            }
        }
    }

    @Test
    void lEcranNoirLaisseLireLeChat() {
        for (int[] t : TAILLES) {
            List<Line> lines = OperationLayout.anesthesia(t[0], t[1], OperationLayoutTest::tr, FONT);
            propre(lines, new Box(0, 0, t[0], t[1]), "anesthésie " + t[0] + "x" + t[1]);
            for (Line l : lines) {
                assertTrue(of(l).y() + of(l).h() <= t[1] - OperationLayout.CHAT_CLEAR,
                        "le texte descend sur le chat plein : " + l.text() + " " + of(l));
            }
        }
    }
}
