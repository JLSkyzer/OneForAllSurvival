package dev.oneforallsurvival.medical.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.oneforallsurvival.medical.CarePackets;
import dev.oneforallsurvival.medical.WoundSigns;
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
import org.junit.jupiter.api.Test;

/**
 * Lot M1, tâche 4 : la mise en page de l'écran de soin ({@link CareScreenLayout}) et son état ({@link CareScreenState}).
 * Les zones cliquables des huit parties (silhouette et liste) sont disjointes et dans le panneau, à toutes les tailles
 * d'interface ; à 320 x 240 en français, chaque libellé fixe tient en entier (leçon du 2026-12-04), et seul le nom du
 * patient finit par « … ».
 */
class CareScreenLayoutTest {

    /** Les chasses de la police du jeu, à peu près (même table que {@code PhoneFallbackLabelsTest}). */
    private static final ToIntFunction<String> FONT = s -> s.chars().map(c -> switch (c) {
        case 'i', '.', ',', ':', ';', '!', '|', '’', '\'' -> 2;
        case 'l' -> 3;
        case 't', ' ', 'I', '(', ')' -> 4;
        case 'f', 'k', '<', '>' -> 5;
        default -> 6;
    }).sum();

    /** Tailles d'interface (pixels à l'échelle) : la plus petite de Minecraft, puis les courantes. */
    private static final int[][] SIZES = {{320, 240}, {426, 240}, {480, 270}, {640, 360}, {683, 384}, {960, 540}};

    private static JsonObject french() throws IOException {
        try (Reader r = new InputStreamReader(
                CareScreenLayoutTest.class.getResourceAsStream("/assets/oneforallsurvival/lang/fr_fr.json"),
                StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(r).getAsJsonObject();
        }
    }

    private static String fr(JsonObject lang, String key, Object... args) {
        assertTrue(lang.has(key), "clé absente du français : " + key);
        return String.format(lang.get(key).getAsString(), args);
    }

    private static List<Box> figure(Layout l) {
        return CareScreenLayout.ORDER.stream().map(p -> l.figure().get(p)).toList();
    }

    private static List<Box> rows(Layout l) {
        return CareScreenLayout.ORDER.stream().map(p -> l.rows().get(p).zone()).toList();
    }

    private static void disjoint(List<Box> boxes, String what) {
        for (int i = 0; i < boxes.size(); i++) {
            for (int j = i + 1; j < boxes.size(); j++) {
                assertFalse(boxes.get(i).intersects(boxes.get(j)), what + " : " + boxes.get(i) + " et " + boxes.get(j));
            }
        }
    }

    @Test
    void lesZonesDesHuitPartiesSontDisjointesEtDansLePanneau() {
        for (int[] s : SIZES) {
            Layout l = CareScreenLayout.compute(s[0], s[1]);
            String at = s[0] + "x" + s[1];
            assertTrue(l.panel().inside(new Box(0, 0, s[0], s[1])), at + " : panneau dans l'écran " + l.panel());
            assertEquals(8, l.figure().size(), at + " : huit parties sur la silhouette");
            assertEquals(8, l.rows().size(), at + " : huit lignes");
            List<Box> all = new ArrayList<>(figure(l));
            all.addAll(rows(l));
            disjoint(all, at + " : zones cliquables qui se touchent");
            for (Box b : all) {
                assertTrue(b.w() > 0 && b.h() > 0 && b.inside(l.panel()), at + " : zone hors du panneau " + b);
            }
            for (Box b : List.of(l.title(), l.patient(), l.itemIcon(), l.itemName(), l.duration(), l.hint(), l.bar())) {
                assertTrue(b.inside(l.panel()), at + " : hors du panneau " + b);
                for (Box z : all) {
                    assertFalse(b.intersects(z), at + " : " + b + " couvre une zone cliquable " + z);
                }
            }
            for (EnumPlayerPart p : CareScreenLayout.ORDER) {
                Row r = l.rows().get(p);
                for (Box c : List.of(r.name(), r.bar(), r.status())) {
                    assertTrue(c.inside(r.zone()), at + " : colonne hors de sa ligne " + c);
                }
                disjoint(List.of(r.name(), r.bar(), r.status()), at + " : colonnes de " + p);
                Box f = l.figure().get(p);
                assertEquals(p, l.partAt(f.x() + f.w() / 2.0, f.y() + f.h() / 2.0), at + " : centre de la silhouette");
                assertEquals(p, l.partAt(r.zone().x() + 1, r.zone().y() + 1), at + " : coin de la ligne");
            }
            assertNull(l.partAt(l.panel().x() + 1, l.panel().y() + 1), at + " : coin du panneau : aucune partie");
            assertNull(l.partAt(l.hint().x() + 1, l.hint().y() + 1), at + " : consigne : aucune partie");
        }
    }

    @Test
    void laSilhouetteGardeLaFormeDUnCorps() {
        Layout l = CareScreenLayout.compute(320, 240);
        Box head = l.figure().get(EnumPlayerPart.HEAD);
        Box body = l.figure().get(EnumPlayerPart.BODY);
        Box leftArm = l.figure().get(EnumPlayerPart.LEFT_ARM);
        Box rightArm = l.figure().get(EnumPlayerPart.RIGHT_ARM);
        Box leftFoot = l.figure().get(EnumPlayerPart.LEFT_FOOT);
        Box leftLeg = l.figure().get(EnumPlayerPart.LEFT_LEG);
        assertTrue(head.y() + head.h() <= body.y(), "la tête au-dessus du torse");
        assertTrue(leftArm.x() + leftArm.w() <= body.x() && body.x() + body.w() <= rightArm.x(),
                "bras gauche à gauche, bras droit à droite (vu de dos, comme soi-même)");
        assertTrue(leftLeg.y() + leftLeg.h() <= leftFoot.y(), "le pied sous la jambe");
        assertTrue(body.h() > head.h() && leftLeg.h() > leftFoot.h(), "proportions");
    }

    /** À 320 x 240, en français, chaque libellé fixe tient en entier dans sa case. */
    @Test
    void lesLibellesFixesTiennentA320x240EnFrancais() throws IOException {
        JsonObject lang = french();
        Layout l = CareScreenLayout.compute(320, 240);
        List<String> cut = new ArrayList<>();
        for (EnumPlayerPart p : CareScreenLayout.ORDER) {
            String name = fr(lang, CareScreenLayout.partKey(p));
            if (FONT.applyAsInt(name) > l.rows().get(p).name().w()) {
                cut.add(name);
            }
        }
        for (String key : List.of(CareScreenLayout.KEY_STABILIZED, CareScreenLayout.KEY_INTACT)) {
            String status = fr(lang, key);
            if (FONT.applyAsInt(status) > l.rows().get(EnumPlayerPart.LEFT_FOOT).status().w()) {
                cut.add(status);
            }
        }
        if (FONT.applyAsInt(fr(lang, CareScreenLayout.KEY_TITLE)) > l.title().w()) {
            cut.add(fr(lang, CareScreenLayout.KEY_TITLE));
        }
        String self = fr(lang, CareScreenLayout.KEY_PATIENT, fr(lang, CareScreenLayout.KEY_SELF));
        if (FONT.applyAsInt(self) > l.patient().w()) {
            cut.add(self);
        }
        String duration = fr(lang, CareScreenLayout.KEY_DURATION, CareScreenLayout.seconds(CarePacketsMax.TICKS, ','));
        if (FONT.applyAsInt(duration) > l.duration().w()) {
            cut.add(duration);
        }
        int cancel = FONT.applyAsInt(fr(lang, CareScreenLayout.KEY_HINT_CANCEL));
        for (String key : List.of(CareScreenLayout.KEY_HINT_CHOOSE, CareScreenLayout.KEY_HINT_RUNNING,
                CareScreenLayout.KEY_HINT_WHOLE, CareScreenLayout.KEY_HINT_WAIT)) {
            String hint = fr(lang, key);
            if (FONT.applyAsInt(hint) + CareScreenLayout.HINT_GAP + cancel > l.hint().w()) {
                cut.add(hint);
            }
        }
        assertTrue(cut.isEmpty(), "libellés coupés à 320 x 240 : " + cut);
    }

    /** Le nom du patient seul se coupe, par « … », et ce qui reste tient dans la ligne. */
    @Test
    void seulLeNomDuPatientFinitParDesPointsDeSuspension() throws IOException {
        JsonObject lang = french();
        Layout l = CareScreenLayout.compute(320, 240);
        String label = fr(lang, CareScreenLayout.KEY_PATIENT, "");
        int room = l.patient().w() - FONT.applyAsInt(label);
        assertEquals("Lila_RP", CareScreenLayout.cut("Lila_RP", room, FONT), "un nom court reste entier");
        String longest = "W".repeat(CarePackets.MAX_NAME);
        String shown = CareScreenLayout.cut(longest, room, FONT);
        assertTrue(shown.endsWith("…") && FONT.applyAsInt(shown) <= room, "nom coupé qui tient : " + shown);
        assertEquals("", CareScreenLayout.cut("Lila_RP", 0, FONT), "aucune place : rien");
        assertEquals("WWWWWWWWWWWWWWWW", CareScreenLayout.cut("WWWWWWWWWWWWWWWW", 96, FONT), "16 caractères larges à 96 px : entier");
    }

    /** Le nom de l'objet n'est jamais coupé : il rétrécit, jusqu'à 0,75. */
    @Test
    void leNomDeLObjetRetrecitSansPointsDeSuspension() {
        assertEquals(1f, CareScreenLayout.itemScale(100, 120), 1e-6f);
        assertEquals(0.8f, CareScreenLayout.itemScale(150, 120), 1e-6f);
        assertEquals(0.75f, CareScreenLayout.itemScale(400, 120), 1e-6f, "plancher de lisibilité");
        assertEquals(1f, CareScreenLayout.itemScale(0, 120), 1e-6f);
    }

    @Test
    void lesSecondesSEcriventALaFrancaise() {
        assertEquals("1", CareScreenLayout.seconds(20, ','));
        assertEquals("1,5", CareScreenLayout.seconds(30, ','));
        assertEquals("13,5", CareScreenLayout.seconds(270, ','));
        assertEquals("0,5", CareScreenLayout.seconds(10, ','));
        assertEquals("1.5", CareScreenLayout.seconds(30, '.'));
        assertEquals("1,2", CareScreenLayout.hearts(2.4f, ','), "2,4 points = 1,2 cœur");
        assertEquals("2", CareScreenLayout.hearts(4f, ','));
    }

    // --- État de l'écran ------------------------------------------------------------------------------------------

    private static final EnumPlayerPart ARM = EnumPlayerPart.LEFT_ARM;

    @Test
    void unClicNeDemandeQuUneFoisEtSeulementUnePartieUtile() {
        CareScreenState s = new CareScreenState(true, 1 << EnumPlayerPart.HEAD.ordinal());
        assertFalse(s.request(EnumPlayerPart.HEAD), "partie grisée : aucune demande");
        assertTrue(s.request(ARM), "partie utile : une demande");
        assertFalse(s.request(EnumPlayerPart.BODY), "en attente de la réponse : rien de plus");
        assertTrue(s.waiting());
        s.progress(CarePackets.Status.RUNNING, ARM);
        assertTrue(s.running() && s.part() == ARM);
        assertFalse(s.request(EnumPlayerPart.BODY), "soin en cours : aucun autre choix");
    }

    @Test
    void unSoinSansPartieAChoisirNeDemandeRien() {
        CareScreenState s = new CareScreenState(false, 0);
        assertFalse(s.request(ARM), "le serveur choisit seul");
        s.progress(CarePackets.Status.RUNNING, EnumPlayerPart.BODY);
        assertTrue(s.running());
        assertTrue(s.closeSendsGiveUp(), "fermé avant la fin : le soignant renonce");
    }

    @Test
    void laFinOuLeRefusFermentLEcranSansRenoncer() {
        for (CarePackets.Status fin : List.of(CarePackets.Status.DONE, CarePackets.Status.INTERRUPTED,
                CarePackets.Status.REFUSED)) {
            CareScreenState s = new CareScreenState(true, 0);
            s.request(ARM);
            s.progress(CarePackets.Status.RUNNING, ARM);
            s.progress(fin, ARM);
            assertTrue(s.ended(), fin + " : l'écran se ferme");
            assertFalse(s.closeSendsGiveUp(), fin + " : rien à abandonner");
        }
        CareScreenState ouvert = new CareScreenState(true, 0);
        assertTrue(ouvert.closeSendsGiveUp(), "fermé sans choix : on renonce, une fois");
        assertFalse(ouvert.closeSendsGiveUp(), "jamais deux fois");
        CareScreenState enCours = new CareScreenState(true, 0);
        enCours.request(ARM);
        enCours.progress(CarePackets.Status.RUNNING, ARM);
        assertTrue(enCours.closeSendsGiveUp(), "fermé pendant le soin : on renonce");
    }

    /** La durée maximale d'un geste, pour le pire libellé de durée. */
    private static final class CarePacketsMax {
        static final int TICKS = 1200;
    }

    /** Lot M4 : à 320 x 240, la goutte et l'os (8 x 8) tiennent sur chaque partie, et leurs mots existent. */
    @Test
    void lesSignesTiennentSurLaSilhouetteEtSeDisent() throws IOException {
        for (int[] s : SIZES) {
            Layout l = CareScreenLayout.compute(s[0], s[1]);
            for (Box b : figure(l)) {
                assertTrue(b.w() >= 8 && b.h() >= 8, "une icône tient : " + b);
                for (int n = 1; n <= 2; n++) {
                    List<Box> icones = CareScreenLayout.icons(b, n);
                    assertEquals(n, icones.size());
                    for (Box i : icones) {
                        assertTrue(i.inside(b), "l'icône reste sur la partie : " + i + " / " + b);
                    }
                    // Au pied, les deux icônes se touchent d'un pixel au plus, en diagonale.
                    assertTrue(n == 1 || Math.abs(icones.get(0).x() - icones.get(1).x()) >= 7
                            || Math.abs(icones.get(0).y() - icones.get(1).y()) >= 8, "elles restent lisibles : " + icones);
                }
            }
        }
        JsonObject lang = french();
        int tout = WoundSigns.BLEEDING | WoundSigns.TOURNIQUET | WoundSigns.FRACTURE | WoundSigns.SPLINT;
        assertEquals(List.of(CareScreenLayout.KEY_SIGN_BLEEDING, CareScreenLayout.KEY_SIGN_TOURNIQUET,
                CareScreenLayout.KEY_SIGN_SPLINT), CareScreenLayout.signKeys(tout));
        assertEquals(List.of(CareScreenLayout.KEY_SIGN_CAST),
                CareScreenLayout.signKeys(WoundSigns.FRACTURE | WoundSigns.CAST));
        assertEquals(List.of(), CareScreenLayout.signKeys(0));
        // Une partie pleine qui porte un signe ne se lit jamais « Intacte ».
        assertEquals(CareScreenLayout.KEY_INTACT, CareScreenLayout.statusKey(true, 0));
        // Entamée et qui saigne : c'est le saignement qui la grise, pas un soin déjà fait.
        assertEquals(CareScreenLayout.KEY_SIGN_BLEEDING, CareScreenLayout.statusKey(false, WoundSigns.BLEEDING));
        assertEquals(CareScreenLayout.KEY_STABILIZED, CareScreenLayout.statusKey(false, 0));
        assertEquals(CareScreenLayout.KEY_STABILIZED, CareScreenLayout.statusKey(false, WoundSigns.FRACTURE));
        assertEquals(CareScreenLayout.KEY_SIGN_BLEEDING,
                CareScreenLayout.statusKey(true, WoundSigns.BLEEDING | WoundSigns.FRACTURE));
        assertEquals(CareScreenLayout.KEY_SIGN_TOURNIQUET, CareScreenLayout.statusKey(true, WoundSigns.TOURNIQUET));
        assertEquals(CareScreenLayout.KEY_SIGN_FRACTURE,
                CareScreenLayout.statusKey(true, WoundSigns.FRACTURE | WoundSigns.CAST));
        // Le blessé sait quoi faire d'un os cassé, et combien de temps son plâtre demande.
        String casse = lang.get("message.oneforallsurvival.fracture.begin").getAsString();
        assertTrue(casse.contains("attelle") && casse.contains("médecin"), casse);
        String platre = lang.get("message.oneforallsurvival.fracture.cast").getAsString();
        assertEquals(3, platre.split("%s", -1).length, platre);
        for (String k : new String[] {CareScreenLayout.KEY_SIGN_BLEEDING, CareScreenLayout.KEY_SIGN_TOURNIQUET,
                CareScreenLayout.KEY_SIGN_FRACTURE, CareScreenLayout.KEY_SIGN_SPLINT, CareScreenLayout.KEY_SIGN_CAST}) {
            fr(lang, k);
        }
    }
}
