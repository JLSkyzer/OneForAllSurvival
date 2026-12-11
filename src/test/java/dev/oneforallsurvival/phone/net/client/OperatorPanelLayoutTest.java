package dev.oneforallsurvival.phone.net.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.oneforallsurvival.machine.MachineState;
import dev.oneforallsurvival.phone.net.AntennaLoad;
import dev.oneforallsurvival.phone.net.OperatorActionPacket.Action;
import dev.oneforallsurvival.phone.net.OperatorView;
import dev.oneforallsurvival.phone.net.PhoneBillingRules;
import dev.oneforallsurvival.phone.net.PhoneNetwork;
import dev.oneforallsurvival.phone.net.SimCard;
import dev.oneforallsurvival.phone.net.client.OperatorPanelLayout.Button;
import dev.oneforallsurvival.phone.net.client.OperatorPanelLayout.Layout;
import dev.oneforallsurvival.phone.net.client.OperatorPanelLayout.Pane;
import dev.oneforallsurvival.phone.net.client.OperatorPanelLayout.Rect;
import dev.oneforallsurvival.phone.net.client.OperatorPanelLayout.Row;
import dev.oneforallsurvival.phone.net.client.OperatorPanelLayout.Text;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.ToIntFunction;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

/**
 * La mise en page du panneau de l'opérateur (lot T2, tâche 9), sans lancer le jeu, avec une police factice de 6 pixels
 * par caractère (plus large que la vraie pour presque tous les caractères) et les textes français de {@code fr_fr.json} :
 * le contenu le plus long tient de 320 × 240 à 1920 × 1080 sans aucun texte coupé ni rétréci sous 0,75 ; une antenne à
 * fonder ne montre que le champ du nom ; un regardeur sans droit aux cartes n'a aucun bouton de carte ; une antenne qui
 * consomme au-delà de ce qu'elle reçoit est en rouge.
 */
class OperatorPanelLayoutTest {

    private static final ToIntFunction<String> SIX = s -> 6 * s.codePointCount(0, s.length());
    private static final String NOM_24 = "Compagnie des Eaux Vives";
    private static final String TITULAIRE_16 = "Abcdefghijklmnop";
    private static final int[][] TAILLES = {{320, 240}, {427, 240}, {480, 270}, {640, 360}, {854, 480},
            {960, 540}, {1280, 720}, {1920, 1080}};

    private static JsonObject fr() {
        String racine = System.getProperty("oneforallsurvival.mainResources");
        assertNotNull(racine, "propriété oneforallsurvival.mainResources absente");
        try {
            return JsonParser.parseString(Files.readString(Paths.get(racine).resolve(
                    "assets/oneforallsurvival/lang/fr_fr.json"), StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Les textes français : la clé lue dans fr_fr.json ; une caisse à cinq coupures pour tout montant. */
    private static OperatorPanelLayout.Texts francais() {
        JsonObject fr = fr();
        return new OperatorPanelLayout.Texts() {
            @Override
            public String t(String key, Object... args) {
                assertTrue(fr.has(key), "clé absente de fr_fr.json : " + key);
                return String.format(fr.get(key).getAsString(), args);
            }

            @Override
            public String coins(long amount) {
                return amount >= 1_000_000L ? "1 rubis 3 émeraudes 9 or 5 argent 7 cuivres"
                        : amount == 0L ? "0 cuivre" : "9 or 9 argent 9 cuivres";
            }

            @Override
            public String number(long value) {
                return String.format("%,d", value).replace(',', ' ');
            }
        };
    }

    /** Le contenu le plus long : nom de 24, 32 antennes, 32 cartes aux titulaires de 16, 32 demandes, 32 opérateurs. */
    private static OperatorView leContenuLePlusLong(OperatorView.Rights droits) {
        List<OperatorView.AntennaLine> antennes = new ArrayList<>();
        for (int i = 0; i < OperatorView.MAX_LIST; i++) {
            antennes.add(new OperatorView.AntennaLine(new UUID(1, i), "minecraft:the_nether",
                    new BlockPos(-29_999_999, -64, 29_999_999), MachineState.values()[i % 4],
                    new AntennaLoad.Breakdown(9_999, 99_999, 99_999), 6_912_000_000L, 6_912_000_000L, i == 0,
                    i % 2 == 1));
        }
        List<OperatorView.CardLine> cartes = new ArrayList<>();
        for (int i = 0; i < OperatorView.MAX_LIST; i++) {
            // Chaque régime avec chaque état, avec et sans impayé (lot T6, tâche 6).
            cartes.add(new OperatorView.CardLine(new UUID(2, i), "0612345678", i % 5 == 0 ? "" : TITULAIRE_16,
                    SimCard.State.values()[i % 3], PhoneBillingRules.Regime.values()[i / 3 % 3],
                    i / 9 % 2 == 0 ? 5_000_000L : 0L));
        }
        List<OperatorView.RequestLine> demandes = new ArrayList<>();
        for (int i = 0; i < OperatorView.MAX_LIST; i++) {
            demandes.add(new OperatorView.RequestLine(new UUID(3, i), TITULAIRE_16, 1_789_000_000_000L));
        }
        List<PhoneNetwork.RelayState> relais = new ArrayList<>();
        for (int i = 0; i < OperatorView.MAX_LIST; i++) {
            relais.add(new PhoneNetwork.RelayState(String.format("%012x", i), NOM_24, 32, i % 2 == 0 ? 0 : 16));
        }
        return new OperatorView(OperatorView.Source.BLOCK, new BlockPos(1, 64, 1), 3, "0123456789ab", NOM_24, droits,
                1_000L, 999L, 1_000L, 5_000_000L, antennes, 99, 100, 3_200, cartes, demandes, relais, 160_000_000L, 20);
    }

    private static final OperatorView.Rights FONDATEUR = new OperatorView.Rights(true, true, true, false);

    private static List<Text> textes(Layout l) {
        List<Text> out = new ArrayList<>();
        out.add(l.title());
        out.addAll(l.tabLabels());
        if (l.name() != null) {
            out.add(l.name().label());
            out.add(l.name().buttonLabel());
        }
        for (Pane p : l.panes()) {
            for (Row r : p.rows()) {
                out.addAll(r.texts());
                for (Button b : r.buttons()) {
                    out.add(b.label());
                }
            }
        }
        return out;
    }

    private static void dedans(Rect cadre, Rect r, String quoi) {
        assertTrue(cadre.contains(r), quoi + " " + r + " hors de " + cadre);
    }

    /** Tout tient, sans « Désactiver » armé puis avec celui de la première carte armé (« Confirmer ? »). */
    @Test
    void toutTientEn320Par240() {
        toutTient("");
        toutTient(new UUID(2, 0).toString());
    }

    private static void toutTient(String arme) {
        OperatorPanelLayout.Texts fr = francais();
        for (int[] taille : TAILLES) {
            String ou = taille[0] + "x" + taille[1] + (arme.isEmpty() ? "" : " (armé)") + " : ";
            Layout l = OperatorPanelLayout.of(taille[0], taille[1], SIX, leContenuLePlusLong(FONDATEUR), fr, "", arme);
            Rect ecran = new Rect(0, 0, taille[0], taille[1]);
            dedans(ecran, l.frame(), ou + "cadre");
            assertNull(l.name(), ou + "un opérateur fondé n'a pas de champ du nom");
            assertEquals(3, l.tabs().size(), ou + "trois onglets");
            for (Rect onglet : l.tabs()) {
                dedans(l.frame(), onglet, ou + "onglet");
            }
            for (Text t : textes(l)) {
                assertFalse(t.cut(), ou + "texte coupé : « " + t.full() + " » montré « " + t.shown() + " »");
                assertTrue(t.scale() >= OperatorPanelLayout.MIN_SCALE, ou + "texte trop petit : " + t);
                assertTrue(t.width() * t.scale() <= t.room() + 0.001f, ou + "texte plus large que sa place : " + t);
            }
            for (Pane p : l.panes()) {
                dedans(l.frame(), p.list(), ou + "liste");
                assertFalse(p.rows().isEmpty(), ou + "volet vide");
                int bas = p.list().y();
                for (Row r : p.rows()) {
                    assertTrue(r.box().x() >= p.list().x() && r.box().x() + r.box().w() <= p.list().x() + p.list().w(),
                            ou + "ligne hors de la liste en largeur : " + r.id());
                    assertTrue(r.box().y() >= bas, ou + "lignes qui se chevauchent : " + r.id());
                    bas = r.box().y() + r.box().h();
                    for (Text t : r.texts()) {
                        dedans(r.box(), t.area(), ou + "texte de " + r.id());
                    }
                    for (Button b : r.buttons()) {
                        dedans(r.box(), b.box(), ou + "bouton de " + r.id());
                        for (Text t : r.texts()) {
                            assertFalse(b.box().intersects(t.drawn()), ou + "bouton sur un texte dans " + r.id()
                                    + " : " + t.full());
                        }
                    }
                    if (r.field() != null) {
                        dedans(r.box(), r.field(), ou + "champ de " + r.id());
                    }
                }
                assertEquals(Math.max(0, bas - p.list().y() - p.list().h()), p.scrollMax(), ou + "défilement");
            }
        }
    }

    /** Lot maire M3 : le champ du motif, sous les onglets, à l'onglet du tarif seulement, sans rien recouvrir. */
    @Test
    void leChampDuMotifTientSansRienRecouvrir() {
        OperatorView.Rights maire = new OperatorView.Rights(false, true, false, false, true);
        for (int[] taille : TAILLES) {
            String ou = taille[0] + "x" + taille[1] + " : ";
            Layout l = OperatorPanelLayout.of(taille[0], taille[1], SIX, leContenuLePlusLong(maire), francais());
            assertNotNull(l.reason(), ou + "un champ du motif");
            assertFalse(l.reason().label().cut(), ou + "libellé coupé");
            dedans(l.frame(), l.reason().field(), ou + "champ du motif");
            dedans(l.frame(), l.reason().label().area(), ou + "libellé du motif");
            assertFalse(l.reason().field().intersects(l.reason().label().drawn()), ou + "champ sur son libellé");
            for (Rect onglet : l.tabs()) {
                assertFalse(onglet.intersects(l.reason().field()), ou + "champ sur un onglet");
            }
            Pane tarif = l.panes().get(OperatorPanelLayout.Tab.TARIFF.ordinal());
            assertFalse(tarif.list().intersects(l.reason().field()), ou + "champ sur la liste du tarif");
            assertFalse(tarif.list().intersects(l.reason().label().area()), ou + "libellé sur la liste du tarif");
            for (Text t : l.status()) {
                assertFalse(t.area().intersects(l.reason().field()), ou + "champ sur la ligne d'état");
            }
            assertEquals(l.panes().get(0).list().y(), l.panes().get(1).list().y(),
                    ou + "les autres onglets gardent leur place");
        }
        assertNull(OperatorPanelLayout.of(320, 240, SIX, leContenuLePlusLong(FONDATEUR), francais()).reason(),
                "le fondateur chez lui : aucun champ");
    }

    @Test
    void uneAntenneAFonderMontreLeChampDuNom() {
        OperatorView aFonder = new OperatorView(OperatorView.Source.BLOCK, new BlockPos(1, 64, 1), 1, "", "",
                new OperatorView.Rights(false, false, false, true), 0L, null, 0L, 0L, List.of(), 0, 0, 0, List.of(),
                List.of(), List.of(), 0L, 0);
        for (int[] taille : TAILLES) {
            Layout l = OperatorPanelLayout.of(taille[0], taille[1], SIX, aFonder, francais());
            assertNotNull(l.name(), "le champ du nom");
            assertTrue(l.tabs().isEmpty() && l.panes().isEmpty(), "rien d'autre qu'un nom à donner");
            dedans(l.frame(), l.name().field(), "champ du nom");
            dedans(l.frame(), l.name().button(), "bouton « Fonder »");
            assertFalse(l.name().field().intersects(l.name().button()), "champ et bouton se chevauchent");
            assertFalse(l.name().label().cut() || l.name().buttonLabel().cut(), "libellés coupés");
        }
        // Sans le droit de nommer (ingénieur outillé devant l'antenne d'un autre) : aucun champ.
        OperatorView sansDroit = new OperatorView(OperatorView.Source.BLOCK, new BlockPos(1, 64, 1), 1, "", "",
                new OperatorView.Rights(false, false, false, false), 0L, null, 0L, 0L, List.of(), 0, 0, 0, List.of(),
                List.of(), List.of(), 0L, 0);
        assertNull(OperatorPanelLayout.of(320, 240, SIX, sansDroit, francais()).name(), "aucun champ sans le droit");
    }

    @Test
    void unRegardeurSansDroitAuxCartesNeVoitPasLesBoutons() {
        List<Action> deCarte = List.of(Action.ISSUE, Action.REFUSE, Action.ISSUE_ANONYMOUS, Action.SUSPEND,
                Action.REACTIVATE, Action.REPLACE, Action.DEACTIVATE, Action.SET_MAIN);
        // Le maire : le tarif, pas les cartes ni la caisse.
        Layout maire = OperatorPanelLayout.of(320, 240, SIX,
                leContenuLePlusLong(new OperatorView.Rights(false, true, false, false)), francais());
        List<Action> vus = new ArrayList<>();
        boolean champ = false;
        for (Pane p : maire.panes()) {
            for (Row r : p.rows()) {
                r.buttons().forEach(b -> vus.add(b.action()));
                champ |= r.field() != null;
            }
        }
        for (Action a : deCarte) {
            assertFalse(vus.contains(a), "le maire ne doit pas voir " + a);
        }
        assertFalse(vus.contains(Action.OPEN_TILL), "le maire n'ouvre pas la caisse");
        assertTrue(vus.contains(Action.SET_TARIFF) && champ, "le maire règle le tarif");
        // Témoin : le fondateur voit chaque geste de carte.
        Layout fondateur = OperatorPanelLayout.of(320, 240, SIX, leContenuLePlusLong(FONDATEUR), francais());
        List<Action> tous = new ArrayList<>();
        for (Pane p : fondateur.panes()) {
            for (Row r : p.rows()) {
                r.buttons().forEach(b -> tous.add(b.action()));
            }
        }
        for (Action a : deCarte) {
            assertTrue(tous.contains(a), "le fondateur doit voir " + a);
        }
        assertTrue(tous.contains(Action.OPEN_TILL) && tous.contains(Action.PAGE), "caisse et pages du fondateur");
        // Un ingénieur outillé : ni tarif, ni cartes, ni caisse ; aucun champ.
        Layout ingenieur = OperatorPanelLayout.of(320, 240, SIX,
                leContenuLePlusLong(new OperatorView.Rights(false, false, false, false)), francais());
        for (Pane p : ingenieur.panes()) {
            for (Row r : p.rows()) {
                assertTrue(r.field() == null, "aucun champ pour l'ingénieur");
                for (Button b : r.buttons()) {
                    assertEquals(Action.PAGE, b.action(), "l'ingénieur ne voit que les pages : " + b.action());
                }
            }
        }
    }

    /**
     * Tâche 15 : « Désactiver » à côté de chaque carte active ou suspendue (jamais d'une désactivée), sur son identifiant ;
     * seule la carte armée dit « Confirmer ? », les autres « Désactiver » ; une carte inconnue armée ne change rien.
     */
    @Test
    void desactiverACoteDeChaqueCarteActiveOuSuspendue() {
        OperatorView vue = leContenuLePlusLong(FONDATEUR);
        String premiere = vue.cards().get(0).simId().toString();
        for (String arme : List.of("", premiere, new UUID(9, 9).toString())) {
            Layout l = OperatorPanelLayout.of(320, 240, SIX, vue, francais(), "", arme);
            Pane cartes = l.panes().get(OperatorPanelLayout.Tab.CARDS.ordinal());
            int vues = 0;
            for (OperatorView.CardLine c : vue.cards()) {
                List<Button> boutons = new ArrayList<>();
                for (Row r : cartes.rows()) {
                    for (Button b : r.buttons()) {
                        if (b.action() == Action.DEACTIVATE && b.arg().equals(c.simId().toString())) {
                            boutons.add(b);
                        }
                    }
                }
                if (c.state() == SimCard.State.DEACTIVATED) {
                    assertTrue(boutons.isEmpty(), "une carte désactivée n'a pas de « Désactiver »");
                    continue;
                }
                assertEquals(1, boutons.size(), "un « Désactiver » par carte " + c.state());
                String attendu = c.simId().toString().equals(arme) ? "Confirmer ?" : "Désactiver";
                assertEquals(attendu, boutons.get(0).label().full(), "libellé de la carte " + c.simId());
                vues++;
            }
            assertTrue(vues > 0, "aucune carte active ou suspendue dans l'essai");
        }
    }

    /** Tâche 15 : le premier appui arme ; seul un second sur la même carte, dans les 5 secondes, confirme. */
    @Test
    void leSecondAppuiConfirmeDansLesCinqSecondes() {
        String a = new UUID(2, 1).toString();
        String b = new UUID(2, 2).toString();
        OperatorPanelLayout.Armed arme = new OperatorPanelLayout.Armed(a, 10_000L);
        assertTrue(arme.live(10_000L) && arme.live(15_000L), "vivant de 0 à 5 s");
        assertFalse(arme.live(15_001L), "éteint après 5 s");
        assertFalse(arme.live(9_999L), "une horloge qui recule n'arme rien");
        assertTrue(arme.confirms(a, 12_000L), "second appui sur la même carte à 2 s");
        assertTrue(arme.confirms(a, 15_000L), "second appui à 5 s pile");
        assertFalse(arme.confirms(a, 15_001L), "trop tard");
        assertFalse(arme.confirms(b, 12_000L), "une autre carte ne confirme pas");
        assertEquals(5_000L, OperatorPanelLayout.CONFIRM_MS);
        // Revue de la tâche 15 : un double-clic machinal (second appui à moins de 0,4 s) ne confirme pas.
        assertFalse(arme.confirms(a, 10_000L), "à 0 ms");
        assertFalse(arme.confirms(a, 10_399L), "à 399 ms");
        assertTrue(arme.confirms(a, 10_400L), "à 400 ms");
        assertEquals(400L, OperatorPanelLayout.CONFIRM_MIN_MS);
        assertEquals(OperatorPanelLayout.Press.ARM, OperatorPanelLayout.press(null, a, 10_100L), "premier appui");
        assertEquals(OperatorPanelLayout.Press.IGNORE, OperatorPanelLayout.press(arme, a, 10_100L),
                "trop tôt : rien, l'attente reste");
        assertEquals(OperatorPanelLayout.Press.CONFIRM, OperatorPanelLayout.press(arme, a, 11_000L), "à 1 s");
        assertEquals(OperatorPanelLayout.Press.ARM, OperatorPanelLayout.press(arme, b, 11_000L), "une autre carte");
        assertEquals(OperatorPanelLayout.Press.ARM, OperatorPanelLayout.press(arme, a, 15_001L), "expiré : réarmé");
    }

    /** La page attend les mêmes délais que le panneau (règle écrite deux fois : leçon du 2026-11-24). */
    @Test
    void laPageAttendLesMemesDelais() throws java.io.IOException {
        String js = Files.readString(Paths.get(System.getProperty("oneforallsurvival.mainResources"))
                .resolve("assets/oneforallsurvival/html/phone/phone.js"), StandardCharsets.UTF_8);
        assertTrue(js.contains("var CONFIRM_MS = " + OperatorPanelLayout.CONFIRM_MS + ";"), "CONFIRM_MS de la page");
        assertTrue(js.contains("var CONFIRM_MIN_MS = " + OperatorPanelLayout.CONFIRM_MIN_MS + ";"),
                "CONFIRM_MIN_MS de la page");
    }

    /**
     * Revue de la tâche 9 (mineur 2) : le dernier retour du serveur se lit dans le panneau, sur deux lignes au plus,
     * jamais sous 0,75, sans chevaucher la liste, même à 320 × 240 avec le message le plus long.
     */
    @Test
    void laLigneDEtatMontreLeDernierRetour() {
        JsonObject fr = fr();
        List<String> messages = new ArrayList<>();
        for (String cle : fr.keySet()) {
            if (cle.startsWith("message.oneforallsurvival.operator_panel.")) {
                messages.add(String.format(fr.get(cle).getAsString(), NOM_24, "1 rubis 3 émeraudes 9 or 5 argent 7 cuivres"));
            }
        }
        assertTrue(messages.size() >= 15, "messages du panneau lus : " + messages.size());
        for (int[] taille : TAILLES) {
            for (String m : messages) {
                String ou = taille[0] + "x" + taille[1] + " « " + m + " » : ";
                Layout l = OperatorPanelLayout.of(taille[0], taille[1], SIX, leContenuLePlusLong(FONDATEUR), francais(),
                        m);
                assertFalse(l.status().isEmpty(), ou + "aucune ligne d'état");
                assertTrue(l.status().size() <= 2, ou + "plus de deux lignes");
                StringBuilder lu = new StringBuilder();
                for (Text t : l.status()) {
                    dedans(l.frame(), t.area(), ou + "ligne d'état");
                    assertTrue(t.scale() >= OperatorPanelLayout.MIN_SCALE, ou + "trop petit : " + t);
                    assertTrue(t.width() * t.scale() <= t.room() + 0.001f, ou + "plus large que sa place : " + t);
                    for (Pane p : l.panes()) {
                        assertFalse(p.list().intersects(t.area()), ou + "la ligne d'état chevauche la liste");
                    }
                    lu.append(lu.length() == 0 ? "" : " ").append(t.shown());
                }
                if (taille[0] >= 427) {
                    assertEquals(m, lu.toString(), ou + "message coupé");
                }
            }
            Layout vide = OperatorPanelLayout.of(taille[0], taille[1], SIX, leContenuLePlusLong(FONDATEUR), francais(),
                    "");
            assertTrue(vide.status().isEmpty(), "sans message, aucune ligne d'état");
        }
    }

    /** Revue de la tâche 9 : le panneau ouvert depuis le téléphone ne se ferme pas à 8 blocs de (0, 0, 0). */
    @Test
    void lePanneauDuTelephoneNeSeFermePasAuLoin() {
        OperatorView bloc = leContenuLePlusLong(FONDATEUR);
        OperatorView telephone = new OperatorView(OperatorView.Source.PHONE, BlockPos.ZERO, 3, bloc.operatorId(),
                bloc.name(), bloc.rights(), 0L, null, 0L, 0L, List.of(), 0, 1, 0, List.of(), List.of(), List.of(), 0L, 0);
        assertTrue(OperatorPanelLayout.closesAtDistance(bloc, 65.0), "bloc : au-delà de 8 blocs, fermé");
        assertFalse(OperatorPanelLayout.closesAtDistance(bloc, 64.0), "bloc : à 8 blocs, ouvert");
        assertFalse(OperatorPanelLayout.closesAtDistance(telephone, 1.0e12), "téléphone : jamais fermé par la distance");
    }

    /** Revue de la tâche 10 (mineur 3) : « 1 antenne » et « 0 antenne » au singulier, « 2 antennes » au pluriel. */
    @Test
    void leRelaisAccordeLeNombreDAntennes() {
        OperatorView base = leContenuLePlusLong(FONDATEUR);
        OperatorView v = new OperatorView(base.source(), base.pos(), base.session(), base.operatorId(), base.name(),
                base.rights(), 0L, null, 0L, 0L, List.of(), 0, 1, 0, List.of(), List.of(),
                List.of(new PhoneNetwork.RelayState("a", "Zero", 0, 0), new PhoneNetwork.RelayState("b", "Une", 1, 1),
                        new PhoneNetwork.RelayState("c", "Deux", 2, 1)), 0L, 0);
        Layout l = OperatorPanelLayout.of(640, 360, SIX, v, francais());
        List<String> lignes = new ArrayList<>();
        for (Row r : l.panes().get(OperatorPanelLayout.Tab.NETWORK.ordinal()).rows()) {
            if (r.id().startsWith("relay-") && !r.id().equals("relay-header")) {
                lignes.add(r.texts().get(1).full());
            }
        }
        assertEquals(3, lignes.size(), "trois lignes de relais : " + lignes);
        assertTrue(lignes.get(0).startsWith("0 antenne,") && lignes.get(1).startsWith("1 antenne,")
                && lignes.get(2).startsWith("2 antennes,"), "accord : " + lignes);
    }

    /**
     * Revue de la tâche 10 (mineur 1) : un panneau retiré sans Échap ni fermeture par le serveur prévient le serveur ;
     * celui du téléphone ferme aussi la session du téléphone ; jamais deux fois.
     */
    @Test
    void unPanneauRetireSansEchapPrevientLeServeur() {
        assertEquals(OperatorPanelLayout.Removal.PANEL_AND_PHONE, OperatorPanelLayout.onRemoval(true, false, false));
        assertEquals(OperatorPanelLayout.Removal.PANEL, OperatorPanelLayout.onRemoval(false, false, false));
        assertEquals(OperatorPanelLayout.Removal.NONE, OperatorPanelLayout.onRemoval(true, true, false),
                "sortie par Échap : déjà dit");
        assertEquals(OperatorPanelLayout.Removal.NONE, OperatorPanelLayout.onRemoval(true, false, true),
                "fermé par le serveur : rien à dire");
        assertEquals(OperatorPanelLayout.Removal.NONE, OperatorPanelLayout.onRemoval(false, true, false));
    }

    /**
     * Revue de la tâche 12 (M1) : « Émettre une SIM sans nom » tient à l'échelle 1 avec au moins 4 px de marge de chaque
     * côté, dans le cadre, à toutes les tailles (320 × 240 compris).
     */
    @Test
    void leBoutonSimSansNomAUneMarge() {
        for (int[] taille : TAILLES) {
            Layout l = OperatorPanelLayout.of(taille[0], taille[1], SIX, leContenuLePlusLong(FONDATEUR), francais());
            Pane cartes = l.panes().get(OperatorPanelLayout.Tab.CARDS.ordinal());
            Row r = cartes.rows().stream().filter(x -> x.id().equals("anonymous")).findFirst().orElseThrow();
            OperatorPanelLayout.Button b = r.buttons().get(0);
            Text t = b.label();
            String ou = taille[0] + "x" + taille[1] + " : ";
            assertFalse(t.cut(), ou + "libellé coupé");
            assertEquals(1f, t.scale(), 0.001f, ou + "libellé rétréci");
            int drawn = t.drawn().w();
            assertTrue(t.x() - b.box().x() >= 4, ou + "marge gauche " + (t.x() - b.box().x()));
            assertTrue(b.box().x() + b.box().w() - (t.x() + drawn) >= 4,
                    ou + "marge droite " + (b.box().x() + b.box().w() - t.x() - drawn));
            // Les lignes sont placées avant défilement (en dessous du cadre au contenu le plus long) : on compare en x.
            assertTrue(r.box().contains(b.box()), ou + "bouton hors de sa ligne");
            assertTrue(b.box().x() >= cartes.list().x()
                    && b.box().x() + b.box().w() <= cartes.list().x() + cartes.list().w(), ou + "bouton hors de la liste");
        }
    }

    private static OperatorView.CardLine carte(int i, SimCard.State etat, PhoneBillingRules.Regime regime, long du) {
        return new OperatorView.CardLine(new UUID(4, i), "0612345678", "", etat, regime, du);
    }

    private static OperatorView abonnements(OperatorView.Rights droits, long total, int taxe,
            List<OperatorView.CardLine> cartes) {
        return new OperatorView(OperatorView.Source.PHONE, BlockPos.ZERO, 3, "0123456789ab", NOM_24, droits, 7L, null,
                20L, 0L, List.of(), 0, 1, cartes.size(), cartes, List.of(), List.of(), total, taxe);
    }

    private static List<String> lus(Row r) {
        return r.texts().stream().map(Text::full).toList();
    }

    private static Row ligne(Layout l, OperatorPanelLayout.Tab onglet, String id) {
        return l.panes().get(onglet.ordinal()).rows().stream().filter(r -> r.id().equals(id)).findFirst()
                .orElse(null);
    }

    /**
     * Lot T6, tâche 6 : comme dans l'appli « Antenne », le total des impayés en tête des cartes, sous chaque carte son
     * régime (lu dans {@code regime}, jamais dans un titulaire vide ; rien sous une carte désactivée) puis son impayé,
     * en rouge ; la taxe dans l'onglet du tarif.
     */
    @Test
    void lesImpayesLeRegimeEtLaTaxeSeLisent() {
        List<OperatorView.CardLine> cartes = List.of(
                carte(0, SimCard.State.ACTIVE, PhoneBillingRules.Regime.BILLED, 14L),
                carte(1, SimCard.State.ACTIVE, PhoneBillingRules.Regime.PREPAID, 0L),
                carte(2, SimCard.State.SUSPENDED, PhoneBillingRules.Regime.FOUNDER, 14L),
                carte(3, SimCard.State.DEACTIVATED, PhoneBillingRules.Regime.PREPAID, 0L),
                carte(4, SimCard.State.DEACTIVATED, PhoneBillingRules.Regime.FOUNDER, 14L),
                carte(5, SimCard.State.ACTIVE, PhoneBillingRules.Regime.BILLED, 0L));
        for (OperatorView.Rights droits : List.of(FONDATEUR, new OperatorView.Rights(false, true, false, false))) {
            for (int[] taille : TAILLES) {
                Layout l = OperatorPanelLayout.of(taille[0], taille[1], SIX, abonnements(droits, 42L, 20, cartes),
                        francais());
                for (Text t : textes(l)) {
                    assertFalse(t.cut(), "texte coupé à " + taille[0] + " : " + t.full());
                }
                List<String> ids = l.panes().get(OperatorPanelLayout.Tab.CARDS.ordinal()).rows().stream()
                        .map(Row::id).toList();
                assertEquals(ids.indexOf("cards-header") + 1, ids.indexOf("cards-unpaid"), "total en tête : " + ids);
                assertEquals(ids.indexOf("cards-unpaid") + 1, ids.indexOf("card-0"), "puis les cartes : " + ids);
                Row total = ligne(l, OperatorPanelLayout.Tab.CARDS, "cards-unpaid");
                assertEquals(List.of("Impayés : 9 or 9 argent 9 cuivres"), lus(total));
                assertTrue(total.alert(), "le total en rouge");
                String[][] sous = {{"Impayé 9 or 9 argent 9 cuivres"}, {"Prépayée"},
                        {"Gratuite", "Impayé 9 or 9 argent 9 cuivres"}, {}, {"Impayé 9 or 9 argent 9 cuivres"}, {}};
                for (int i = 0; i < sous.length; i++) {
                    Row r = ligne(l, OperatorPanelLayout.Tab.CARDS, "card-" + i);
                    assertEquals(List.of(sous[i]), lus(r).subList(2, lus(r).size()), "sous la carte " + i);
                    assertFalse(r.alert(), "la carte elle-même ne rougit pas");
                    boolean du = cartes.get(i).unpaid() > 0L;
                    assertEquals(du, r.due() != null, "impayé de la carte " + i);
                    if (du) {
                        assertEquals(r.texts().get(r.texts().size() - 1), r.due(), "l'impayé en dernier, en rouge");
                    }
                    for (Text t : r.texts()) {
                        dedans(r.box(), t.area(), "texte de la carte " + i);
                        for (Button b : r.buttons()) {
                            assertFalse(b.box().intersects(t.drawn()), "bouton sur « " + t.full() + " »");
                        }
                    }
                }
                assertEquals(List.of("Taxe téléphone : 20 %"),
                        lus(ligne(l, OperatorPanelLayout.Tab.TARIFF, "tax")), "taxe");
                List<String> tarif = l.panes().get(OperatorPanelLayout.Tab.TARIFF.ordinal()).rows().stream()
                        .map(Row::id).toList();
                assertEquals(tarif.indexOf("cap") + 1, tarif.indexOf("tax"), "sous le plafond : " + tarif);
            }
        }
        Layout sans = OperatorPanelLayout.of(320, 240, SIX, abonnements(FONDATEUR, 0L, 0, List.of(cartes.get(5))),
                francais());
        assertNull(ligne(sans, OperatorPanelLayout.Tab.CARDS, "cards-unpaid"), "sans impayé, pas de total");
        assertNull(ligne(sans, OperatorPanelLayout.Tab.CARDS, "card-0").due());
        assertEquals(List.of("Taxe téléphone : 0 %"), lus(ligne(sans, OperatorPanelLayout.Tab.TARIFF, "tax")));
    }

    @Test
    void audelaDeLaReceptionEnRouge() {
        Layout l = OperatorPanelLayout.of(320, 240, SIX, leContenuLePlusLong(FONDATEUR), francais());
        Pane reseau = l.panes().get(OperatorPanelLayout.Tab.NETWORK.ordinal());
        int vues = 0;
        for (Row r : reseau.rows()) {
            if (r.id().startsWith("antenna-")) {
                int i = Integer.parseInt(r.id().substring("antenna-".length()));
                assertEquals(i % 2 == 1, r.alert(), "antenne " + i + " : rouge seulement au-delà de la réception");
                vues++;
            } else {
                assertFalse(r.alert(), "seules les antennes passent en rouge : " + r.id());
            }
        }
        assertEquals(OperatorView.MAX_LIST, vues, "une ligne par antenne");
    }
}
