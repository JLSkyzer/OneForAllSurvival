package dev.oneforallsurvival.dev;

import dev.oneforallsurvival.townhall.AnnouncementTexts;
import dev.oneforallsurvival.townhall.Announcements;
import dev.oneforallsurvival.townhall.RecordSubject;
import dev.oneforallsurvival.townhall.RecordText;
import dev.oneforallsurvival.townhall.TownFines;
import dev.oneforallsurvival.townhall.TownHallCommands;
import dev.oneforallsurvival.townhall.TownRecord;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.BeforeBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * Le barème des amendes (lot M2, tâche 2) : réglé par le maire, en vigueur au lendemain, inscrit et annoncé. Barème,
 * annonces et horloge de minuit sont ceux du serveur : un lot à lui, des essais qui tiennent dans leur tic.
 */
@GameTestHolder("oneforallsurvival")
@PrefixGameTestTemplate(false)
public final class BaremeGameTests {

    private static final String LOT = "maire_bareme";
    private static final String KEY = "command.oneforallsurvival.townhall.";

    private BaremeGameTests() {}

    @BeforeBatch(batch = LOT)
    public static void avant(ServerLevel level) {
        neuf(level);
    }

    @AfterBatch(batch = LOT)
    public static void apres(ServerLevel level) {
        neuf(level);
    }

    private static void neuf(ServerLevel level) {
        TownFines.get(level.getServer()).resetForTests();
        Announcements.get(level.getServer()).resetForTests();
    }

    private static long montant(BureauEssai e, String id) {
        return TownFines.get(e.serveur()).amount(id).orElse(-1L);
    }

    private static int commande(BureauEssai e, JoueurDeTest j, String commande) {
        return e.serveur().getCommands().performPrefixedCommand(j.joueur().createCommandSourceStack(), commande);
    }

    /** Fixé aujourd'hui, servi demain : la clôture de minuit le fait entrer. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void leBaremeChangeAuLendemain(GameTestHelper helper) {
        neuf(helper.getLevel());
        try (BureauEssai e = new BureauEssai(helper)) {
            JoueurDeTest maire = e.maire("ba_m");
            helper.assertTrue(montant(e, "vol") == 500L, "départ : " + montant(e, "vol"));
            helper.assertTrue(commande(e, maire, "townhall fine vol 800 marché") == 1, "réglé");
            helper.assertTrue(montant(e, "vol") == 500L, "rien le jour même : " + montant(e, "vol"));
            helper.assertTrue(TownFines.get(e.serveur()).motif("vol").orElseThrow().next().orElse(-1L) == 800L,
                    "le lendemain est annoncé");
            ImpotGameTests.clore(helper);
            helper.assertTrue(montant(e, "vol") == 800L, "après minuit : " + montant(e, "vol"));
            helper.assertTrue(TownFines.get(e.serveur()).motif("vol").orElseThrow().next().isEmpty(), "plus rien");
            helper.succeed();
        }
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void horsBorneEtMotifInconnuRefuses(GameTestHelper helper) {
        neuf(helper.getLevel());
        try (BureauEssai e = new BureauEssai(helper)) {
            JoueurDeTest maire = e.maire("hb_m");
            long ligne = e.dernier();
            maire.clesRecues();
            helper.assertTrue(commande(e, maire, "townhall fine vol 5001") == 0, "au-delà du maximum");
            helper.assertTrue(commande(e, maire, "townhall fine vol -1") == 0, "négatif");
            helper.assertTrue(maire.clesRecues().contains(KEY + "fine.range"), "la borne est dite");
            helper.assertTrue(commande(e, maire, "townhall fine piraterie 10") == 0, "motif inconnu");
            helper.assertTrue(maire.clesRecues().contains(KEY + "fine.unknown"), "le motif inconnu est dit");
            helper.assertTrue(e.dernier() == ligne && TownFines.get(e.serveur()).motifs().stream()
                    .allMatch(m -> m.next().isEmpty()), "rien d'écrit");
            helper.succeed();
        }
    }

    /** Un citoyen lit le barème mais ne le règle pas ; l'équipe le règle comme le maire. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void seulsLeMaireEtLEquipe(GameTestHelper helper) {
        neuf(helper.getLevel());
        try (BureauEssai e = new BureauEssai(helper)) {
            JoueurDeTest citoyen = e.citoyen("se_c");
            JoueurDeTest chef = e.equipe("se_e");
            long ligne = e.dernier();
            citoyen.clesRecues();
            helper.assertTrue(TownHallCommands.setFine(citoyen.joueur().createCommandSourceStack(),
                    TownFines.get(e.serveur()), "vol", 10L, "") == TownHallCommands.Result.NOT_ALLOWED, "refusé");
            helper.assertTrue(commande(e, citoyen, "townhall fine vol 10") == 0, "refusé en commande");
            helper.assertTrue(citoyen.clesRecues().contains(KEY + "fine.denied") && e.dernier() == ligne,
                    "dit, rien d'écrit");
            citoyen.textesRecus();
            helper.assertTrue(commande(e, citoyen, "townhall fines") >= 5, "lisible par tous");
            helper.assertTrue(citoyen.textesRecus().stream().anyMatch(t -> t.contains("Agression")),
                    "les motifs sont listés");
            helper.assertTrue(commande(e, chef, "townhall fine vol 10") == 1, "l'équipe règle");
            helper.succeed();
        }
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void registreEtAnnonce(GameTestHelper helper) {
        neuf(helper.getLevel());
        try (BureauEssai e = new BureauEssai(helper)) {
            JoueurDeTest maire = e.maire("ra_m");
            long avant = e.dernier();
            String motif = "marché " + e.sfx;
            helper.assertTrue(commande(e, maire, "townhall fine tapage 80 " + motif) == 1, "réglé");
            TownRecord.Entry ligne = e.tete();
            helper.assertTrue(ligne.seq() == avant + 1 && ligne.subject().equals(RecordSubject.FINE_SCALE.name())
                    && ligne.before().equals("50") && ligne.after().equals("80") && ligne.reason().equals(motif),
                    "registre : " + ligne);
            helper.assertTrue(RecordText.phrase(ligne).equals(
                    "Barème des amendes, « Tapage » : 50 → 80 cuivres (dès demain)"), RecordText.phrase(ligne));
            Announcements.Announcement a = Announcements.get(e.serveur()).latest().orElseThrow();
            String texte = AnnouncementTexts.forDecision(ligne).orElseThrow()[1];
            helper.assertTrue(a.automatic() && a.title().equals("Barème des amendes") && a.text().equals(texte)
                    && texte.contains("80 cuivres") && texte.contains(motif), "annonce : " + a);
            helper.succeed();
        }
    }
}
