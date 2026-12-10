package dev.oneforallsurvival.dev;

import dev.oneforallsurvival.dev.RegistreGestesGameTests.Essai;
import dev.oneforallsurvival.economy.EconomyClock;
import dev.oneforallsurvival.economy.EconomyConfig;
import dev.oneforallsurvival.phone.echo.EchoPost;
import dev.oneforallsurvival.phone.net.PhoneOperator;
import dev.oneforallsurvival.townhall.Announcements;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * Les annonces automatiques (lot M1, tâche 4) : un changement de taxe, une suppression confirmée, la nomination et le
 * retrait du maire s'annoncent d'eux-mêmes ; elles ne comptent pas au plafond du maire et une rafale est freinée.
 *
 * <p>Lot à lui (annonces, Écho et frein horaire sont globaux) ; chaque essai tient dans un seul appel.
 */
@GameTestHolder("oneforallsurvival")
@PrefixGameTestTemplate(false)
public final class AnnoncesAutoGameTests {

    private static final String LOT = "maire_annonces_auto";

    private AnnoncesAutoGameTests() {}

    @AfterBatch(batch = LOT)
    public static void apres(ServerLevel level) {
        Announcements.get(level.getServer()).resetForTests();
    }

    private static Announcements vides(Essai e) {
        Announcements a = AnnoncesGameTests.annonces(e.serveur());
        a.resetForTests();
        return a;
    }

    /** {@code /power tax 5 motif} : une annonce automatique, au chat et sur Écho, hors du plafond du maire. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void changerUneTaxeLAnnonce(GameTestHelper helper) {
        try (Essai e = new Essai(helper)) {
            JoueurDeTest maire = e.maire("aa_tx");
            JoueurDeTest citoyen = e.citoyen("aa_tx_c");
            Announcements store = vides(e);
            citoyen.messagesRecus();
            citoyen.textesRecus();
            Set<UUID> avant = AnnoncesGameTests.echo(e.serveur());
            helper.assertTrue(e.commande(maire, "power tax 5 financer le port") == 1, "taxe");
            helper.assertTrue(AnnoncesGameTests.recues(citoyen) == 1L, "une annonce au chat");
            String attendu = "La taxe sur l'électricité sera de 5 % à partir de demain (minuit). Motif : financer le port";
            helper.assertTrue(String.join("\n", citoyen.textesRecus()).contains(attendu), "en clair");
            Announcements.Announcement a = store.latest().orElseThrow();
            helper.assertTrue(a.automatic() && a.title().equals("Taxe sur l'électricité") && a.text().equals(attendu),
                    "gardée : " + a);
            List<EchoPost> nees = AnnoncesGameTests.nees(e.serveur(), avant);
            helper.assertTrue(nees.size() == 1 && nees.get(0).official()
                    && nees.get(0).text().equals("Taxe sur l'électricité — " + attendu), "sur Écho : " + nees);
            helper.assertTrue(store.manualToday(EconomyClock.now()) == 0, "hors du plafond du maire");
            for (int i = 0; i < EconomyConfig.mayorAnnouncementsPerDay(); i++) {
                helper.assertTrue(e.commande(maire, "townhall announce n" + i + " | texte") == 1,
                        "le maire garde ses annonces du jour : " + i);
            }
            AnnoncesGameTests.retirer(e.serveur(), avant);
            helper.succeed();
        }
    }

    /** La suppression d'un opérateur s'annonce à la confirmation, pas à la demande. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void supprimerUnOperateurLAnnonce(GameTestHelper helper) {
        try (Essai e = new Essai(helper)) {
            JoueurDeTest maire = e.maire("aa_su");
            JoueurDeTest fondateur = e.citoyen("aa_su_f");
            PhoneOperator op = e.operateur(fondateur, "Ondes");
            Announcements store = vides(e);
            maire.messagesRecus();
            Set<UUID> avant = AnnoncesGameTests.echo(e.serveur());
            helper.assertTrue(e.commande(maire, "operator remove \"" + op.name() + "\" fraude") == 1, "demande");
            helper.assertTrue(AnnoncesGameTests.recues(maire) == 0L && store.latest().isEmpty(), "rien à la demande");
            helper.assertTrue(e.commande(maire, "operator remove \"" + op.name() + "\" confirm") == 1, "confirmation");
            helper.assertTrue(AnnoncesGameTests.recues(maire) == 1L, "une annonce");
            Announcements.Announcement a = store.latest().orElseThrow();
            helper.assertTrue(a.text().equals("L'opérateur de téléphone « " + op.name()
                    + " » est supprimé. Motif : fraude"), "dit : " + a);
            AnnoncesGameTests.retirer(e.serveur(), avant);
            helper.succeed();
        }
    }

    /** Nommer puis retirer un maire : une annonce chacun. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void nommerUnMaireLAnnonce(GameTestHelper helper) {
        try (Essai e = new Essai(helper)) {
            JoueurDeTest equipe = e.equipe("aa_nm");
            JoueurDeTest futur = e.citoyen("aa_nm_f");
            String nom = futur.joueur().getGameProfile().getName();
            e.livre().removeMayor();
            Announcements store = vides(e);
            futur.messagesRecus();
            Set<UUID> avant = AnnoncesGameTests.echo(e.serveur());
            helper.assertTrue(e.commande(equipe, "role mayor set @a[name=" + nom + "]") == 1, "nomination");
            helper.assertTrue(AnnoncesGameTests.recues(futur) == 1L, "le nouveau maire reçoit l'annonce");
            helper.assertTrue(store.latest().orElseThrow().text().equals(nom + " est désormais le maire de l'île."),
                    "dit : " + store.latest());
            helper.assertTrue(e.commande(equipe, "role mayor remove") == 1, "retrait");
            helper.assertTrue(AnnoncesGameTests.recues(futur) == 1L
                    && store.latest().orElseThrow().text().equals(nom + " n'est plus le maire de l'île."),
                    "dit : " + store.latest());
            AnnoncesGameTests.retirer(e.serveur(), avant);
            helper.succeed();
        }
    }

    /** Vingt changements de suite : vingt lignes au registre, au plus six annonces. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void uneRafaleDeDecisionsNeNoiePasLeChat(GameTestHelper helper) {
        try (Essai e = new Essai(helper)) {
            JoueurDeTest citoyen = e.citoyen("aa_rf");
            vides(e);
            citoyen.messagesRecus();
            Set<UUID> avant = AnnoncesGameTests.echo(e.serveur());
            long ligne = e.registre().lastSeq();
            for (int i = 0; i < 20; i++) {
                helper.assertTrue(e.console("power tax " + (i % 5) + " rafale " + i) == 1, "changement " + i);
            }
            int frein = EconomyConfig.autoAnnouncementsPerHour();
            helper.assertTrue(e.registre().lastSeq() == ligne + 20, "vingt lignes au registre");
            long vues = AnnoncesGameTests.recues(citoyen);
            helper.assertTrue(vues == frein, frein + " annonces au chat, vu " + vues);
            int publications = AnnoncesGameTests.nees(e.serveur(), avant).size();
            helper.assertTrue(publications == frein, frein + " publications Écho, vu " + publications);
            AnnoncesGameTests.retirer(e.serveur(), avant);
            helper.succeed();
        }
    }
}
