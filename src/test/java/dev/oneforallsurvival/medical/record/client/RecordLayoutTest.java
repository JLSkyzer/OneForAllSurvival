package dev.oneforallsurvival.medical.record.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.oneforallsurvival.medical.record.client.RecordLayout.Box;
import dev.oneforallsurvival.medical.record.client.RecordLayout.Entry;
import dev.oneforallsurvival.medical.record.client.RecordLayout.Layout;
import dev.oneforallsurvival.medical.record.client.RecordLayout.Row;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.function.ToIntFunction;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** Lot M3, tâche 7 : l'écran du dossier tient à 320 x 240, en français, sans rien abréger. */
class RecordLayoutTest {

    /** Les chasses de la police du jeu (même table que {@code CareScreenLayoutTest}), « m » et « W » au plus large. */
    private static final ToIntFunction<String> FONT = s -> s.chars().map(c -> switch (c) {
        case 'i', '.', ',', ':', ';', '!', '|', '’', '\'', '·' -> 2;
        case 'l' -> 3;
        case 't', ' ', 'I', '(', ')' -> 4;
        case 'f', 'k', '<', '>' -> 5;
        default -> 6;
    }).sum();

    private static JsonObject fr() throws IOException {
        String racine = System.getProperty("oneforallsurvival.mainResources");
        assertNotNull(racine, "propriété oneforallsurvival.mainResources absente");
        return JsonParser.parseString(Files.readString(Paths.get(racine).resolve(
                "assets/oneforallsurvival/lang/fr_fr.json"), StandardCharsets.UTF_8)).getAsJsonObject();
    }

    private static String t(JsonObject fr, String cle, Object... args) {
        assertTrue(fr.has(cle), "clé absente : " + cle);
        return String.format(fr.get(cle).getAsString(), args);
    }

    private static String s(String nom) {
        return "screen.oneforallsurvival.record." + nom;
    }

    private static void dedans(Box b, Box panel, String nom) {
        assertTrue(b.w() > 0 && b.h() > 0 && b.x() >= panel.x() && b.y() >= panel.y()
                && b.x() + b.w() <= panel.x() + panel.w() && b.y() + b.h() <= panel.y() + panel.h(), nom + " : " + b);
    }

    private static boolean croisent(Box a, Box b) {
        return a.x() < b.x() + b.w() && b.x() < a.x() + a.w() && a.y() < b.y() + b.h() && b.y() < a.y() + a.h();
    }

    @ParameterizedTest(name = "interface {0} x {1}")
    @CsvSource({"320, 240", "427, 240", "640, 360", "960, 540"})
    void lesBoitesTiennentSansSeCroiser(int w, int h) {
        for (boolean copie : new boolean[] {false, true}) {
            Layout l = RecordLayout.compute(w, h, copie);
            assertTrue(l.panel().x() >= 0 && l.panel().y() >= 0 && l.panel().x() + l.panel().w() <= w
                    && l.panel().y() + l.panel().h() <= h, "panneau : " + l.panel());
            List<Box> boites = new ArrayList<>(List.of(l.title(), l.subtitle(), l.list(), l.bar(), l.notice()));
            if (!copie) {
                boites.addAll(List.of(l.field(), l.report(), l.add(), l.copy(), l.newer(), l.older()));
            }
            for (int i = 0; i < boites.size(); i++) {
                dedans(boites.get(i), l.panel(), "boîte " + i);
                for (int j = i + 1; j < boites.size(); j++) {
                    assertFalse(croisent(boites.get(i), boites.get(j)), boites.get(i) + " et " + boites.get(j));
                }
            }
            assertTrue(l.visibleRows() >= 10, "dix rangées au moins : " + l.visibleRows());
        }
    }

    @Test
    void lesBoutonsEtLesTitresNeSontPasCoupes() throws IOException {
        JsonObject fr = fr();
        Layout l = RecordLayout.compute(320, 240, false);
        // BenchStyle.button abrège au-delà de la largeur moins 4 pixels.
        for (var b : List.of(List.of("add", l.add()), List.of("give", l.copy()), List.of("report", l.report()), List.of("newer", l.newer()),
                List.of("older", l.older()))) {
            String libelle = t(fr, s((String) b.get(0)));
            assertTrue(FONT.applyAsInt(libelle) <= ((Box) b.get(1)).w() - 4, "bouton coupé : " + libelle);
        }
        // Le pire nom courant : le préfixe d'un métier et un pseudo de seize « W ».
        String long40 = "[Ingénieur] " + "W".repeat(16);
        for (String titre : List.of(t(fr, s("of"), long40), t(fr, s("copy_of"), long40),
                t(fr, s("copy_by"), long40, 9999),
                t(fr, s("paged"), t(fr, s("lines"), 2000), 40, 40), t(fr, s("note")))) {
            assertTrue(FONT.applyAsInt(titre) <= l.title().w(), "titre trop large : " + titre);
        }
        for (var e : fr.entrySet()) {
            if (e.getKey().startsWith("message.oneforallsurvival.record.") && !e.getKey().endsWith(".doctor_only")
                    && !e.getKey().endsWith(".copy_received")) {
                assertTrue(FONT.applyAsInt(e.getValue().getAsString()) <= l.notice().w(),
                        "avis trop large : " + e.getValue().getAsString());
            }
        }
    }

    @Test
    void lesLignesDuDossierSeCoupentSansRienPerdreNiAbreger() throws IOException {
        JsonObject fr = fr();
        List<Entry> lignes = new ArrayList<>();
        String entete = t(fr, s("line_head"), 12345, "10/12/2026 14:22") + " · [Citoyen] Un_Pseudo_Tres_Lon";
        lignes.add(new Entry(entete, t(fr, "record.oneforallsurvival.first_aid", "Bandage de fortune", "bras gauche")));
        lignes.add(new Entry(entete, t(fr, "record.oneforallsurvival.revived.guard")));
        String note = ("Allergie à la morphine, à ne pas lui donner. " + "m".repeat(80) + " ").repeat(2).substring(0, 200);
        lignes.add(new Entry(entete, t(fr, "record.oneforallsurvival.note", note)));
        Layout l = RecordLayout.compute(320, 240, false);
        List<Row> rangees = RecordLayout.rows(lignes, l.textWidth(), FONT);
        StringBuilder lu = new StringBuilder();
        for (Row r : rangees) {
            int large = FONT.applyAsInt(r.text()) + (r.header() ? 0 : RecordLayout.INDENT);
            assertTrue(large <= l.textWidth(), "trop large (" + large + ") : " + r.text());
            assertFalse(r.text().endsWith("…"), "abrégé : " + r.text());
            lu.append(r.text());
        }
        StringBuilder attendu = new StringBuilder();
        lignes.forEach(e -> attendu.append(e.header()).append(e.text()));
        assertEquals(attendu.toString().replace(" ", ""), lu.toString().replace(" ", ""), "rien ne se perd");
    }

    @Test
    void unMotPlusLargeQueLaLigneSeCoupe() {
        List<String> out = RecordLayout.wrap("ab " + "x".repeat(50) + " cd", 60, FONT);
        assertEquals("ab", out.get(0));
        assertEquals("x".repeat(10), out.get(1));
        assertEquals("ab" + "x".repeat(50) + "cd", String.join("", out).replace(" ", ""));
    }
}
