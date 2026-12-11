package dev.oneforallsurvival.medical.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.oneforallsurvival.medical.BleedingRules;
import dev.oneforallsurvival.medical.Diagnosis.EffectLine;
import dev.oneforallsurvival.medical.Diagnosis.WoundLine;
import dev.oneforallsurvival.medical.FractureRules;
import dev.oneforallsurvival.medical.WoundKind;
import dev.oneforallsurvival.medical.client.CareScreenLayout.Box;
import dev.oneforallsurvival.medical.client.CareScreenLayout.Layout;
import dev.oneforallsurvival.medical.client.CareScreenLayout.Row;
import ichttt.mods.firstaid.api.enums.EnumPlayerPart;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.function.ToIntFunction;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import org.junit.jupiter.api.Test;

/** Lot M2, tâche 7 : le texte de la fiche du stéthoscope (temps, effets rangés en lignes) et ses clés de langue. */
class DiagnosisLayoutTest {

    /** Les chasses de la police du jeu, à peu près (même table que {@code CareScreenLayoutTest}). */
    private static final ToIntFunction<String> FONT = s -> s.chars().map(c -> switch (c) {
        case 'i', '.', ',', ':', ';', '!', '|', '’', '\'' -> 2;
        case 'l' -> 3;
        case 't', ' ', 'I', '(', ')' -> 4;
        case 'f', 'k', '<', '>' -> 5;
        default -> 6;
    }).sum();

    @Test
    void leTempsSeLitMinutesSecondes() {
        assertEquals("5:00", DiagnosisLayout.clock(300));
        assertEquals("0:05", DiagnosisLayout.clock(5));
        assertEquals("1:30", DiagnosisLayout.clock(90));
        assertEquals("0:00", DiagnosisLayout.clock(-3));
    }

    @Test
    void unEffetDitSonNiveauDesLeDeuxiemeEtSaDureeSiElleFinit() {
        assertEquals("Vitesse (1:30)", DiagnosisLayout.effect("Vitesse", new EffectLine("k", 0, 90)));
        assertEquals("Force 3 (0:10)", DiagnosisLayout.effect("Force", new EffectLine("k", 2, 10)));
        assertEquals("Lueur", DiagnosisLayout.effect("Lueur", new EffectLine("k", 0, -1)));
    }

    @Test
    void deuxEffetsTiennentSurUneLigne() {
        List<String> lines = DiagnosisLayout.effectLines("Effets : ", List.of("Vitesse (1:30)", "Force 2 (0:10)"), 300, 2,
                FONT);
        assertEquals(List.of("Effets : Vitesse (1:30), Force 2 (0:10)"), lines);
    }

    @Test
    void ceQuiDepasseVaALaLigneSuivanteEtLeReste() {
        List<String> effets = new ArrayList<>();
        for (int i = 0; i < 12; i++) {
            effets.add("Effet" + i + " (0:30)");
        }
        for (int width : new int[] {200, 300}) {
            List<String> lines = DiagnosisLayout.effectLines("Effets : ", effets, width, 2, FONT);
            assertEquals(2, lines.size(), "deux lignes au plus");
            for (String l : lines) {
                assertTrue(FONT.applyAsInt(l) <= width, "ligne trop large (" + width + ") : " + l);
            }
            assertTrue(lines.get(0).startsWith("Effets : "));
            assertTrue(lines.get(1).matches(".* \\+\\d+"), "le reste est compté : " + lines.get(1));
            // Tout effet nommé figure entier, ou compte dans « +N » : jamais coupé en deux.
            int montres = 0;
            for (String e : effets) {
                if (lines.stream().anyMatch(l -> l.contains(e))) {
                    montres++;
                }
            }
            int reste = Integer.parseInt(lines.get(1).substring(lines.get(1).lastIndexOf('+') + 1));
            assertEquals(effets.size(), montres + reste, "montrés + reste = tous");
        }
    }

    @Test
    void unSeulEffetTropLargeEstCoupe() {
        List<String> lines = DiagnosisLayout.effectLines("Effets : ", List.of("x".repeat(200)), 120, 2, FONT);
        assertEquals(1, lines.size());
        assertTrue(FONT.applyAsInt(lines.get(0)) <= 120, lines.get(0));
        assertTrue(lines.get(0).endsWith("…"));
    }

    /** Toutes les formes d'une blessure : chaque libellé court et long, dans les deux langues. */
    private static List<WoundLine> toutes() {
        List<WoundLine> out = new ArrayList<>();
        for (WoundKind k : new WoundKind[] {WoundKind.BLEED_LIGHT, WoundKind.BLEED_SEVERE, WoundKind.BLEED_INTERNAL}) {
            for (int e : new int[] {0, BleedingRules.TOURNIQUET, BleedingRules.SLOWED}) {
                out.add(new WoundLine(EnumPlayerPart.LEFT_LEG, k, e, 0, 0, 0));
            }
        }
        for (int e : new int[] {0, FractureRules.OPEN, FractureRules.HIDDEN, FractureRules.SPLINTED, FractureRules.CAST,
                FractureRules.HIDDEN | FractureRules.SPLINTED}) {
            out.add(new WoundLine(EnumPlayerPart.LEFT_LEG, WoundKind.FRACTURE, e, 1800, 2, 0));
        }
        for (int stade = 0; stade < 3; stade++) {
            out.add(new WoundLine(EnumPlayerPart.LEFT_LEG, WoundKind.INFECTION, stade, 0, 1, 3));
        }
        return out;
    }

    private static String texte(JsonObject langue, Component c) {
        TranslatableContents t = (TranslatableContents) c.getContents();
        assertTrue(langue.has(t.getKey()), "clé absente " + t.getKey());
        return String.format(langue.get(t.getKey()).getAsString(), t.getArgs());
    }

    @Test
    void chaqueBlessureSeDitDansLesDeuxLangues() throws IOException {
        for (String nom : new String[] {"fr_fr", "en_us"}) {
            JsonObject langue = lang(nom);
            for (WoundLine w : toutes()) {
                texte(langue, DiagnosisLayout.shortLabel(w));
                for (Component c : DiagnosisLayout.longLabels(w)) {
                    texte(langue, c);
                }
            }
        }
    }

    @Test
    void laFractureCacheeEstDiteAConfirmerAuMedecinPuisAttelle() throws IOException {
        JsonObject fr = lang("fr_fr");
        assertEquals("à confirmer", texte(fr, DiagnosisLayout.shortLabel(
                new WoundLine(EnumPlayerPart.LEFT_LEG, WoundKind.FRACTURE, FractureRules.HIDDEN, 0, 0, 0))));
        assertEquals("attelle", texte(fr, DiagnosisLayout.shortLabel(new WoundLine(EnumPlayerPart.LEFT_LEG,
                WoundKind.FRACTURE, FractureRules.HIDDEN | FractureRules.SPLINTED, 0, 0, 0))));
        assertEquals("plâtre 12:30", texte(fr, DiagnosisLayout.shortLabel(
                new WoundLine(EnumPlayerPart.LEFT_LEG, WoundKind.FRACTURE, FractureRules.CAST, 750, 0, 0))));
    }

    /** À 320 x 240 : la vie en cœurs et une blessure avec son mot tiennent dans la ligne ; sinon les icônes seules. */
    @Test
    void uneBlessureTientAvecSonMotDansLaPlusPetiteInterface() throws IOException {
        JsonObject fr = lang("fr_fr");
        Layout l = CareScreenLayout.compute(320, 240);
        Row row = l.rows().get(EnumPlayerPart.LEFT_LEG);
        Box blessures = DiagnosisLayout.wounds(row);
        Box coeurs = DiagnosisLayout.hearts(row);
        assertTrue(coeurs.inside(row.zone()) && blessures.inside(row.zone()), "dans la ligne");
        assertTrue(!coeurs.intersects(blessures) && !coeurs.intersects(row.name()), "sans chevauchement");
        assertTrue(FONT.applyAsInt("10/10") <= coeurs.w(), "les cœurs");
        for (WoundLine w : toutes()) {
            int largeur = FONT.applyAsInt(texte(fr, DiagnosisLayout.shortLabel(w)));
            assertTrue(DiagnosisLayout.fits(List.of(largeur), 8, blessures.w()), "trop large : " + w);
        }
        // Trois blessures sur une même partie : les icônes seules tiennent toujours.
        assertTrue(DiagnosisLayout.fits(List.of(0, 0, 0), 8, blessures.w()));
        assertTrue(!DiagnosisLayout.fits(List.of(60, 60), 8, blessures.w()));
    }

    private static JsonObject lang(String name) throws IOException {
        try (Reader r = new InputStreamReader(
                DiagnosisLayoutTest.class.getResourceAsStream("/assets/oneforallsurvival/lang/" + name + ".json"),
                StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(r).getAsJsonObject();
        }
    }

    @Test
    void toutesLesClesExistentEnFrancaisEtEnAnglais() throws IOException {
        String[] cles = {DiagnosisLayout.KEY_TITLE, DiagnosisLayout.KEY_PATIENT, DiagnosisLayout.KEY_SELF,
                DiagnosisLayout.KEY_DOWNED, DiagnosisLayout.KEY_WOUNDED, DiagnosisLayout.KEY_FINE,
                DiagnosisLayout.KEY_CONVALESCENCE, DiagnosisLayout.KEY_NO_CONVALESCENCE, DiagnosisLayout.KEY_EFFECTS,
                DiagnosisLayout.KEY_NO_EFFECTS, DiagnosisLayout.KEY_CLOSE,
                "message.oneforallsurvival.stethoscope.breathes", "message.oneforallsurvival.stethoscope.breathes_faintly",
                "message.oneforallsurvival.stethoscope.citizen", "message.oneforallsurvival.stethoscope.you",
                "message.oneforallsurvival.stethoscope.too_far",
                "message.oneforallsurvival.stethoscope.bleeds", "message.oneforallsurvival.stethoscope.limps",
                "message.oneforallsurvival.stethoscope.bleeds_and_limps", DiagnosisLayout.KEY_HOVER, "message.oneforallsurvival.stethoscope.not_visible"};
        for (String langue : new String[] {"fr_fr", "en_us"}) {
            JsonObject l = lang(langue);
            for (String k : cles) {
                assertTrue(l.has(k), langue + " : clé absente " + k);
            }
        }
        // Q6 : jamais « ne respire pas » ; à terre, « respire faiblement ».
        String fr = lang("fr_fr").get("message.oneforallsurvival.stethoscope.breathes_faintly").getAsString();
        assertTrue(fr.contains("respire faiblement") && fr.contains("à terre") && fr.contains("médecin"), fr);
        assertTrue(!lang("fr_fr").get("message.oneforallsurvival.stethoscope.breathes").getAsString().contains("ne respire"));
    }

    @Test
    void unPatientQuiADesBlessuresNeSeLitPasPasBlesse() {
        assertEquals(DiagnosisLayout.KEY_WOUNDED, DiagnosisLayout.stateKey(true, true));
        assertEquals(DiagnosisLayout.KEY_INJURED, DiagnosisLayout.stateKey(false, true));
        assertEquals(DiagnosisLayout.KEY_FINE, DiagnosisLayout.stateKey(false, false));
    }
}
