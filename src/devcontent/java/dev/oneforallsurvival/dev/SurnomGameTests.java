package dev.oneforallsurvival.dev;

import com.mojang.authlib.GameProfile;
import dev.oneforallsurvival.nickname.NicknameCommands;
import dev.oneforallsurvival.nickname.NicknameData;
import dev.oneforallsurvival.nickname.NicknameSavedData;
import dev.oneforallsurvival.nickname.NicknameService;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.storage.DimensionDataStorage;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.appender.AbstractAppender;
import org.apache.logging.log4j.core.config.Property;

/**
 * {@code /nickname} (lot du surnom) : la commande de tous, ses refus précis, le délai, la persistance (écrite puis relue
 * du fichier du monde), les droits de l'équipe, le journal du {@code whois}, le nom affiché côté serveur (nom
 * d'affichage et liste des joueurs).
 *
 * <p>Le surnom est une donnée du monde : chaque essai prend des joueurs de nom propre (jamais ceux d'un autre essai) et
 * les nettoie à la fin. Tous les essais sont synchrones. Le rendu côté client (plaque, liste) se prouve à deux vrais
 * clients, pas ici.
 */
@GameTestHolder("oneforallsurvival")
@PrefixGameTestTemplate(false)
public final class SurnomGameTests {

    private static final String LOT = "surnom";
    private static final Vec3 JOUEUR = new Vec3(4.5, 0, 4.5);
    private static final long MINUTE = 60_000L;

    /** Les joueurs ouverts par un essai ; {@link #apres} rend ceux qu'un essai raté n'a pas rendus. Fil du serveur. */
    private static final List<Essai> OUVERTS = new ArrayList<>();

    private SurnomGameTests() {}

    @AfterBatch(batch = LOT)
    public static void apres(ServerLevel level) {
        for (Essai essai : new ArrayList<>(OUVERTS)) {
            essai.close();
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Aides
    // ---------------------------------------------------------------------------------------------

    private static final class Essai implements AutoCloseable {
        final GameTestHelper helper;
        final MinecraftServer serveur;
        final List<JoueurDeTest> joueurs = new ArrayList<>();

        Essai(GameTestHelper helper) {
            this.helper = helper;
            this.serveur = helper.getLevel().getServer();
            OUVERTS.add(this);
        }

        JoueurDeTest joueur(String nom) {
            return joueur(nom, true);
        }

        /** {@code neuf} faux : le joueur revient avec le surnom qu'il avait (reconnexion). */
        JoueurDeTest joueur(String nom, boolean neuf) {
            JoueurDeTest j = JoueurDeTest.rejoindre(helper.getLevel(), nom, helper.absoluteVec(JOUEUR));
            joueurs.add(j);
            if (neuf) {
                // Un passage précédent a pu laisser un surnom à ce joueur : on repart sans.
                NicknameSavedData.get(serveur).data().reset(j.uuid());
            }
            return j;
        }

        NicknameData donnees() {
            return NicknameSavedData.get(serveur).data();
        }

        /** Lance une commande comme le joueur : tout le monde (niveau 0) ou l'équipe (niveau 2). */
        int commande(JoueurDeTest j, boolean equipe, String texte) {
            CommandSourceStack source = j.joueur().createCommandSourceStack();
            if (equipe) {
                source = source.withPermission(2);
            }
            return serveur.getCommands().performPrefixedCommand(source, texte);
        }

        /** Les clés des messages reçues par ce joueur depuis la dernière lecture. */
        List<String> cles(JoueurDeTest j) {
            return j.clesRecues();
        }

        @Override
        public void close() {
            if (!OUVERTS.remove(this)) {
                return;
            }
            for (JoueurDeTest j : joueurs) {
                donnees().reset(j.uuid());
                if (j.connecte()) {
                    j.quitter();
                }
            }
            NicknameSavedData.get(serveur).changed();
        }
    }

    private static String cle(String fin) {
        return NicknameCommands.KEY + fin;
    }

    private static void assertCle(GameTestHelper helper, List<String> recues, String fin, String contexte) {
        helper.assertTrue(recues.contains(cle(fin)), contexte + " : attendu " + cle(fin) + ", reçu " + recues);
    }

    /** Fait passer le délai d'un joueur : son dernier changement remonte de {@code minutes}. */
    private static void vieillir(Essai essai, JoueurDeTest j, long minutes) {
        NicknameData d = essai.donnees();
        Optional<String> nick = d.nickname(j.uuid());
        long avant = d.changedAt(j.uuid());
        d.set(j.uuid(), nick.orElse("tmp"), avant - minutes * MINUTE, true);
        if (nick.isEmpty()) {
            d.reset(j.uuid());
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Pour soi
    // ---------------------------------------------------------------------------------------------

    @GameTest(template = "test/plancher", batch = LOT)
    public static void tousLesJoueursPosentVoientEtRetirentLeurSurnom(GameTestHelper helper) {
        try (Essai e = new Essai(helper)) {
            JoueurDeTest robin = e.joueur("sn_robin");
            e.cles(robin);
            helper.assertTrue(e.commande(robin, false, "nickname") == 0, "sans surnom, la commande rend 0");
            assertCle(helper, e.cles(robin), "show.none", "affichage sans surnom");

            helper.assertTrue(e.commande(robin, false, "nickname Capitaine \u00C9clair") == 1, "pose du surnom");
            assertCle(helper, e.cles(robin), "set", "pose");
            helper.assertTrue(e.donnees().nickname(robin.uuid()).equals(Optional.of("Capitaine \u00C9clair")),
                    "surnom gardé : " + e.donnees().nickname(robin.uuid()));
            helper.assertTrue(e.commande(robin, false, "nickname") == 1, "affichage avec surnom");
            assertCle(helper, e.cles(robin), "show", "affichage");

            helper.assertTrue(e.commande(robin, false, "nickname reset") == 1, "retrait");
            assertCle(helper, e.cles(robin), "reset", "retrait");
            helper.assertTrue(e.donnees().nickname(robin.uuid()).isEmpty(), "surnom retiré");
            helper.assertTrue(e.commande(robin, false, "nickname reset") == 0, "rien à retirer");
            assertCle(helper, e.cles(robin), "reset.none", "retrait sans surnom");
            helper.succeed();
        }
    }

    /** « set » était réservé à l'équipe : un joueur ne voyait que « reset » en complétant, et « set <nom> » échouait. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void toutJoueurPeutPoserSonSurnomAvecSet(GameTestHelper helper) {
        try (Essai e = new Essai(helper)) {
            JoueurDeTest robin = e.joueur("sn_set_self");
            e.cles(robin);
            helper.assertTrue(e.commande(robin, false, "nickname set Moussaillon") == 1, "set <nom> par un joueur");
            assertCle(helper, e.cles(robin), "set", "pose par set");
            helper.assertTrue(e.donnees().nickname(robin.uuid()).equals(Optional.of("Moussaillon")),
                    "surnom gardé : " + e.donnees().nickname(robin.uuid()));

            // Un joueur ordinaire ne touche pas au surnom d'un autre : « set <joueur> <nom> » est lu comme SON surnom.
            JoueurDeTest maelle = e.joueur("sn_set_autre");
            e.cles(maelle);
            e.commande(robin, false, "nickname set sn_set_autre Intrus");
            helper.assertTrue(e.donnees().nickname(maelle.uuid()).isEmpty(), "le surnom d'un autre ne doit pas changer");
            helper.assertTrue(e.commande(robin, false, "nickname reset sn_set_autre") == 0, "reset <joueur> refusé");
            helper.succeed();
        }
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void chaqueRefusDitSaRaison(GameTestHelper helper) {
        try (Essai e = new Essai(helper)) {
            JoueurDeTest robin = e.joueur("sn_refus_a");
            JoueurDeTest maelle = e.joueur("sn_refus_b");
            e.commande(maelle, false, "nickname Pirate");
            e.cles(robin);
            e.cles(maelle);

            String[][] cas = {
                    {"nickname ab", "refused.too_short"},
                    {"nickname " + "a".repeat(21), "refused.too_long"},
                    {"nickname Ro\u200Bbin2", "refused.invisible"},
                    {"nickname Rob!n", "refused.bad_char"},
                    {"nickname R\u043Ebin2", "refused.bad_char"},
                    {"nickname Jean  Pierre", "refused.double_space"},
                    {"nickname reset2 x", null},
                    {"nickname Set Moore", "refused.reserved"},
                    {"nickname pirate", "refused.taken"},
                    {"nickname PIRATE", "refused.taken"},
                    {"nickname sn_refus_b", "refused.real_name"},
                    {"nickname SN-REFUS-B", "refused.real_name"},
            };
            for (String[] c : cas) {
                if (c[1] == null) {
                    continue;
                }
                int r = e.commande(robin, false, c[0]);
                List<String> cles = e.cles(robin);
                helper.assertTrue(r == 0, c[0] + " devait échouer");
                assertCle(helper, cles, c[1], c[0]);
                helper.assertTrue(e.donnees().nickname(robin.uuid()).isEmpty(), c[0] + " : aucun surnom ne doit être posé");
            }
            // Un surnom bon passe, un second identique est refusé.
            helper.assertTrue(e.commande(robin, false, "nickname Capitaine") == 1, "bon surnom");
            e.cles(robin);
            vieillir(e, robin, 11);
            helper.assertTrue(e.commande(robin, false, "nickname Capitaine") == 0, "même surnom");
            assertCle(helper, e.cles(robin), "refused.same", "même surnom");
            helper.succeed();
        }
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void leDelaiEntreDeuxChangementsEstTenu(GameTestHelper helper) {
        try (Essai e = new Essai(helper)) {
            JoueurDeTest robin = e.joueur("sn_delai");
            helper.assertTrue(e.commande(robin, false, "nickname Premier") == 1, "premier surnom, sans délai");
            e.cles(robin);
            helper.assertTrue(e.commande(robin, false, "nickname Second") == 0, "trop tôt");
            assertCle(helper, e.cles(robin), "refused.cooldown", "délai");
            helper.assertTrue(e.donnees().nickname(robin.uuid()).equals(Optional.of("Premier")), "surnom inchangé");
            // Le retrait n'est pas soumis au délai, mais ne l'efface pas.
            helper.assertTrue(e.commande(robin, false, "nickname reset") == 1, "retrait pendant le délai");
            e.cles(robin);
            helper.assertTrue(e.commande(robin, false, "nickname Second") == 0, "toujours trop tôt après un retrait");
            assertCle(helper, e.cles(robin), "refused.cooldown", "délai gardé après retrait");
            vieillir(e, robin, 9);
            helper.assertTrue(e.commande(robin, false, "nickname Second") == 0, "9 minutes ne suffisent pas");
            e.cles(robin);
            vieillir(e, robin, 2);
            helper.assertTrue(e.commande(robin, false, "nickname Second") == 1, "après 11 minutes");
            helper.succeed();
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Persistance
    // ---------------------------------------------------------------------------------------------

    @GameTest(template = "test/plancher", batch = LOT)
    public static void leSurnomSEcritEtSeReluDuFichierDuMonde(GameTestHelper helper) {
        try (Essai e = new Essai(helper)) {
            JoueurDeTest robin = e.joueur("sn_fichier");
            helper.assertTrue(e.commande(robin, false, "nickname Rescap\u00E9") == 1, "pose");
            e.serveur.overworld().getDataStorage().save();

            File dossier = e.serveur.getWorldPath(LevelResource.ROOT).resolve("data").toFile();
            helper.assertTrue(new File(dossier, NicknameSavedData.KEY + ".dat").isFile(), "fichier du monde absent");
            NicknameSavedData relu = new DimensionDataStorage(dossier, e.serveur.getFixerUpper())
                    .get(NicknameSavedData::load, NicknameSavedData.KEY);
            helper.assertTrue(relu != null && relu != NicknameSavedData.get(e.serveur), "données non relues du disque");
            helper.assertTrue(relu.data().nickname(robin.uuid()).equals(Optional.of("Rescap\u00E9")),
                    "surnom relu : " + relu.data().nickname(robin.uuid()));
            helper.assertTrue(relu.data().changedAt(robin.uuid()) > 0, "le délai est relu aussi");
            helper.assertTrue(relu.data().realName(robin.uuid()).equals(Optional.of("sn_fichier")),
                    "vrai nom noté à la connexion : " + relu.data().realName(robin.uuid()));

            // Retrait écrit à son tour.
            e.commande(robin, false, "nickname reset");
            e.serveur.overworld().getDataStorage().save();
            NicknameSavedData apres = new DimensionDataStorage(dossier, e.serveur.getFixerUpper())
                    .get(NicknameSavedData::load, NicknameSavedData.KEY);
            helper.assertTrue(apres != null && apres.data().nickname(robin.uuid()).isEmpty(), "retrait relu du disque");
            helper.succeed();
        }
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void leSurnomSuitLeJoueurQuiSeReconnecte(GameTestHelper helper) {
        try (Essai e = new Essai(helper)) {
            JoueurDeTest robin = e.joueur("sn_retour");
            e.commande(robin, false, "nickname Revenant");
            robin.quitter();
            JoueurDeTest revenu = e.joueur("sn_retour", false);
            helper.assertTrue(revenu.uuid().equals(robin.uuid()), "même identifiant");
            helper.assertTrue(e.donnees().nickname(revenu.uuid()).equals(Optional.of("Revenant")),
                    "surnom perdu à la reconnexion");
            helper.assertTrue(revenu.joueur().getDisplayName().getString().contains("Revenant"),
                    "nom d'affichage de la nouvelle session : " + revenu.joueur().getDisplayName().getString());
            helper.succeed();
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Nom affiché (serveur)
    // ---------------------------------------------------------------------------------------------

    @GameTest(template = "test/plancher", batch = LOT)
    public static void leNomAfficheEtLaListeDesJoueursSuiventLeSurnomSansToucherAuProfil(GameTestHelper helper) {
        try (Essai e = new Essai(helper)) {
            JoueurDeTest robin = e.joueur("sn_affiche");
            GameProfile profil = robin.joueur().getGameProfile();
            helper.assertTrue(robin.joueur().getDisplayName().getString().contains("sn_affiche"), "vrai nom au départ");
            helper.assertTrue(robin.joueur().getTabListDisplayName() == null, "liste : nom du jeu au départ");

            e.commande(robin, false, "nickname Capitaine");
            String affiche = robin.joueur().getDisplayName().getString();
            helper.assertTrue(affiche.contains("Capitaine") && !affiche.contains("sn_affiche"),
                    "nom d'affichage : " + affiche);
            helper.assertTrue(robin.joueur().getTabListDisplayName() != null
                    && robin.joueur().getTabListDisplayName().getString().equals("Capitaine"),
                    "liste des joueurs : " + robin.joueur().getTabListDisplayName());
            helper.assertTrue(robin.joueur().getName().getString().equals("sn_affiche"),
                    "getName reste le vrai nom : " + robin.joueur().getName().getString());
            helper.assertTrue(profil.getName().equals("sn_affiche") && robin.joueur().getGameProfile() == profil,
                    "le profil n'est jamais touché");
            helper.assertTrue(robin.joueur().getScoreboardName().equals("sn_affiche"), "l'identité des commandes reste le vrai nom");

            e.commande(robin, false, "nickname reset");
            helper.assertTrue(robin.joueur().getDisplayName().getString().contains("sn_affiche"), "vrai nom après retrait");
            helper.assertTrue(robin.joueur().getTabListDisplayName() == null, "liste : nom du jeu après retrait");
            helper.succeed();
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Équipe
    // ---------------------------------------------------------------------------------------------

    @GameTest(template = "test/plancher", batch = LOT)
    public static void seuleLEquipeCommandeLesSurnomsDesAutres(GameTestHelper helper) {
        try (Essai e = new Essai(helper)) {
            JoueurDeTest simple = e.joueur("sn_droits_a");
            JoueurDeTest cible = e.joueur("sn_droits_b");
            // Un joueur ordinaire ne peut ni poser, ni retirer, ni chercher.
            e.commande(simple, false, "nickname set sn_droits_b Voleur");
            e.commande(simple, false, "nickname reset sn_droits_b");
            e.commande(simple, false, "nickname whois sn_droits_b");
            helper.assertTrue(e.donnees().nickname(cible.uuid()).isEmpty(), "rien n'a été posé par un joueur");
            // Depuis que « set <nom> » est ouvert à tous, le texte est lu comme SON surnom (jamais celui de la cible).
            helper.assertTrue(e.donnees().nickname(simple.uuid()).equals(Optional.of("sn_droits_b Voleur")),
                    "« set <texte> » pose le surnom de celui qui l'écrit : " + e.donnees().nickname(simple.uuid()));

            // L'équipe pose sans délai ni règle de ressemblance, et la cible est prévenue.
            e.cles(cible);
            helper.assertTrue(e.commande(simple, true, "nickname set sn_droits_b Maelle") == 1,
                    "set par l'équipe, même sur un nom qui ressemble à un vrai nom");
            helper.assertTrue(e.donnees().nickname(cible.uuid()).equals(Optional.of("Maelle")), "surnom posé");
            assertCle(helper, e.cles(cible), "changed_by_staff", "la cible est prévenue");
            helper.assertTrue(e.commande(simple, true, "nickname set sn_droits_b Autre") == 1,
                    "set encore, sans délai");
            // Le délai du joueur lui-même n'a pas démarré : il pose librement.
            helper.assertTrue(e.commande(cible, false, "nickname Libre") == 1, "le joueur pose à son tour");
            helper.assertTrue(e.commande(simple, true, "nickname set sn_droits_b ab") == 0, "la forme reste exigée");
            helper.assertTrue(e.commande(simple, true, "nickname set personne_inconnue Test") == 0, "joueur inconnu");
            helper.assertTrue(e.commande(simple, true, "nickname reset sn_droits_b") == 1, "retrait par l'équipe");
            helper.assertTrue(e.donnees().nickname(cible.uuid()).isEmpty(), "surnom retiré");
            helper.assertTrue(e.commande(simple, true, "nickname reset sn_droits_b") == 0, "rien à retirer");
            helper.succeed();
        }
    }

    /** Garde les messages du journal d'un logger, le temps d'un essai. */
    private static final class Journal extends AbstractAppender {
        final List<String> lignes = new CopyOnWriteArrayList<>();

        Journal() {
            super("surnom-essai", null, null, true, Property.EMPTY_ARRAY);
        }

        @Override
        public void append(LogEvent event) {
            lignes.add(event.getLevel() + " " + event.getMessage().getFormattedMessage());
        }

        boolean vu(String... textes) {
            return lignes.stream().anyMatch(l -> {
                for (String t : textes) {
                    if (!l.contains(t)) {
                        return false;
                    }
                }
                return true;
            });
        }
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void whoisDonneLeVraiNomEtLeSurnomEtEcritAuJournal(GameTestHelper helper) {
        org.apache.logging.log4j.core.Logger logger =
                (org.apache.logging.log4j.core.Logger) LogManager.getLogger(NicknameCommands.class.getName());
        Journal journal = new Journal();
        journal.start();
        logger.addAppender(journal);
        try (Essai e = new Essai(helper)) {
            JoueurDeTest chef = e.joueur("sn_whois_a");
            JoueurDeTest masque = e.joueur("sn_whois_b");
            e.commande(masque, false, "nickname Le Corbeau");
            e.cles(chef);

            // Surnom -> vrai nom.
            helper.assertTrue(e.commande(chef, true, "nickname whois le corbeau") == 1, "whois par le surnom");
            assertCle(helper, e.cles(chef), "whois.nick", "surnom vers vrai nom");
            // Vrai nom -> surnom.
            helper.assertTrue(e.commande(chef, true, "nickname whois sn_whois_b") == 1, "whois par le vrai nom");
            assertCle(helper, e.cles(chef), "whois.real", "vrai nom vers surnom");
            // Un joueur sans surnom.
            helper.assertTrue(e.commande(chef, true, "nickname whois sn_whois_a") == 1, "whois sans surnom");
            assertCle(helper, e.cles(chef), "whois.real.none", "joueur sans surnom");
            // Rien de connu.
            helper.assertTrue(e.commande(chef, true, "nickname whois Fantome") == 0, "whois d'un inconnu");
            assertCle(helper, e.cles(chef), "whois.none", "inconnu");

            helper.assertTrue(journal.vu("INFO", "[surnom] whois par", "le corbeau", "sn_whois_b"),
                    "le whois par le surnom n'est pas au journal : " + journal.lignes);
            helper.assertTrue(journal.vu("INFO", "[surnom] whois par", "\"sn_whois_b\"", "Le Corbeau"),
                    "le whois par le vrai nom n'est pas au journal : " + journal.lignes);
            helper.assertTrue(journal.vu("INFO", "[surnom] whois par", "Fantome", "aucun"),
                    "le whois sans résultat n'est pas au journal : " + journal.lignes);
            helper.succeed();
        } finally {
            logger.removeAppender(journal);
            journal.stop();
        }
    }
}
