package dev.oneforallsurvival.dev;

import com.mojang.authlib.GameProfile;
import dev.oneforallsurvival.dev.RegistreGestesGameTests.Essai;
import dev.oneforallsurvival.economy.EconomyClock;
import dev.oneforallsurvival.phone.PhoneConfig;
import dev.oneforallsurvival.phone.echo.EchoBook;
import dev.oneforallsurvival.phone.echo.EchoPost;
import dev.oneforallsurvival.townhall.Announcements;
import dev.oneforallsurvival.townhall.RecordAuthor;
import dev.oneforallsurvival.townhall.RecordSubject;
import dev.oneforallsurvival.townhall.RecordText;
import dev.oneforallsurvival.townhall.TownHallCommands;
import dev.oneforallsurvival.townhall.TownRecord;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * Les annonces officielles de la mairie (lot M1, tâche 4) : au chat des connectés, au registre et sur Écho, plafond du
 * jour, textes refusés ou nettoyés, annonces des 24 dernières heures montrées une fois à la connexion, droit.
 *
 * <p>Les annonces et Écho sont globaux : lot à lui, chaque essai tient dans un seul appel (rien ne s'intercale), repart
 * d'annonces vides et retire ses publications d'Écho.
 */
@GameTestHolder("oneforallsurvival")
@PrefixGameTestTemplate(false)
public final class AnnoncesGameTests {

    private static final String LOT = "maire_annonces";
    static final String CLE = "message.oneforallsurvival.townhall.announcement";
    private static final long MINUTE = 60_000L;
    private static final long HEURE = 60 * MINUTE;

    private AnnoncesGameTests() {}

    @AfterBatch(batch = LOT)
    public static void apres(ServerLevel level) {
        EconomyClock.reset();
        Announcements.get(level.getServer()).resetForTests();
    }

    static Announcements annonces(MinecraftServer serveur) {
        return Announcements.get(serveur);
    }

    /** Les identifiants des publications d'Écho présentes. */
    static Set<UUID> echo(MinecraftServer serveur) {
        return EchoBook.get(serveur).all().stream().map(EchoPost::id).collect(Collectors.toSet());
    }

    /** Les publications d'Écho nées depuis le relevé {@code avant}. */
    static List<EchoPost> nees(MinecraftServer serveur, Set<UUID> avant) {
        return EchoBook.get(serveur).all().stream().filter(p -> !avant.contains(p.id())).toList();
    }

    static void retirer(MinecraftServer serveur, Set<UUID> avant) {
        for (EchoPost p : nees(serveur, avant)) {
            EchoBook.get(serveur).remove(p.id());
        }
    }

    /** Combien d'annonces ce joueur a reçues depuis le dernier relevé. */
    static long recues(JoueurDeTest j) {
        return j.messagesRecus().stream().filter(CLE::equals).count();
    }

    private static long aLaConnexion(JoueurDeTest j) {
        return j.messagesALaConnexion().stream().filter(CLE::equals).count();
    }

    /** Les annonces reçues à la connexion, en clair. */
    private static List<String> textes(JoueurDeTest j) {
        List<String> out = new ArrayList<>();
        for (Component c : j.composantsALaConnexion()) {
            if (c.getString().contains("[Town hall]") || c.getString().contains("[Mairie]")) {
                out.add(c.getString());
            }
        }
        return out;
    }

    private static Announcements.Outcome annonce(Essai e, CommandSourceStack source, String brut) {
        return TownHallCommands.announce(source, annonces(e.serveur()), brut);
    }

    private static CommandSourceStack source(JoueurDeTest j) {
        return j.joueur().createCommandSourceStack();
    }

    /** Le maire annonce : un message à chaque connecté, une publication officielle sur Écho, une ligne au registre. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void leMaireAnnonceATousLesConnectes(GameTestHelper helper) {
        try (Essai e = new Essai(helper)) {
            annonces(e.serveur()).resetForTests();
            JoueurDeTest maire = e.maire("an_m");
            JoueurDeTest citoyen = e.citoyen("an_c");
            maire.messagesRecus();
            citoyen.messagesRecus();
            citoyen.textesRecus();
            Set<UUID> avant = echo(e.serveur());
            String titre = "Fête du port " + e.sfx;
            helper.assertTrue(e.commande(maire, "townhall announce " + titre + " | Rendez-vous samedi à 20 h.") == 1,
                    "le maire annonce");
            helper.assertTrue(recues(maire) == 1L, "le maire : un message");
            helper.assertTrue(recues(citoyen) == 1L, "le citoyen : un message");
            String chat = String.join("\n", citoyen.textesRecus());
            helper.assertTrue(chat.contains(titre) && chat.contains("Rendez-vous samedi à 20 h."), "au chat : " + chat);

            List<EchoPost> nees = nees(e.serveur(), avant);
            helper.assertTrue(nees.size() == 1 && nees.get(0).official()
                    && nees.get(0).text().equals(titre + " — Rendez-vous samedi à 20 h."), "sur Écho : " + nees);

            TownRecord.Entry ligne = e.tete();
            helper.assertTrue(ligne.subject().equals(RecordSubject.ANNOUNCEMENT.name()) && ligne.target().equals(titre)
                    && ligne.reason().equals("Rendez-vous samedi à 20 h.")
                    && ligne.author().kind() == RecordAuthor.Kind.MAYOR, "au registre : " + RecordText.line(ligne));
            Announcements.Announcement derniere = annonces(e.serveur()).latest().orElse(null);
            helper.assertTrue(derniere != null && !derniere.automatic() && derniere.title().equals(titre),
                    "gardée : " + derniere);

            helper.assertTrue(e.commande(citoyen, "townhall announcements") == 1, "tout le monde relit les annonces");
            helper.assertTrue(String.join("\n", citoyen.textesRecus()).contains(titre), "la liste dit le titre");
            helper.assertTrue(e.commande(citoyen, "townhall") == 1, "et la page de la mairie");
            helper.assertTrue(citoyen.clesRecues().contains("command.oneforallsurvival.townhall.last_announcement"),
                    "avec la dernière annonce");
            retirer(e.serveur(), avant);
            helper.succeed();
        }
    }

    /** Trois annonces par jour : la quatrième n'écrit rien nulle part ; le lendemain elle passe. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void laLimiteDuJourTient(GameTestHelper helper) {
        long midi = EchoGameTests.quatorzeHeures();
        EconomyClock.setClock(() -> midi);
        try (Essai e = new Essai(helper)) {
            annonces(e.serveur()).resetForTests();
            JoueurDeTest maire = e.maire("an_lm");
            JoueurDeTest equipe = e.equipe("an_le");
            Set<UUID> avant = echo(e.serveur());
            helper.assertTrue(annonce(e, source(maire), "un | a") == Announcements.Outcome.PUBLISHED, "une");
            helper.assertTrue(annonce(e, source(maire), "deux | b") == Announcements.Outcome.PUBLISHED, "deux");
            helper.assertTrue(annonce(e, source(equipe), "trois | c") == Announcements.Outcome.PUBLISHED,
                    "trois : le compte est commun au maire et à l'équipe");
            long ligne = e.registre().lastSeq();
            int publications = echo(e.serveur()).size();
            maire.messagesRecus();
            helper.assertTrue(annonce(e, source(maire), "quatre | d") == Announcements.Outcome.DAILY_LIMIT,
                    "la quatrième");
            helper.assertTrue(e.registre().lastSeq() == ligne && echo(e.serveur()).size() == publications
                    && recues(maire) == 0L
                    && annonces(e.serveur()).latest().orElseThrow().title().equals("trois"), "rien d'écrit");
            EconomyClock.setClock(() -> midi + 24 * HEURE);
            helper.assertTrue(annonce(e, source(maire), "cinq | e") == Announcements.Outcome.PUBLISHED, "le lendemain");
            retirer(e.serveur(), avant);
            helper.succeed();
        } finally {
            EconomyClock.reset();
        }
    }

    /** « § », sauts de ligne, 10 000 caractères, « @Robin », sans « | », titre vide, 280 pile : refus ou nettoyage. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void uneAnnonceRefuseOuNettoieSonTexte(GameTestHelper helper) {
        try (Essai e = new Essai(helper)) {
            annonces(e.serveur()).resetForTests();
            JoueurDeTest maire = e.maire("an_tx");
            JoueurDeTest citoyen = e.citoyen("an_tx_c");
            Set<UUID> avant = echo(e.serveur());
            long ligne = e.registre().lastSeq();
            citoyen.messagesRecus();
            record Cas(String brut, Announcements.Outcome attendu) {}
            for (Cas cas : List.of(
                    new Cas("sans séparateur", Announcements.Outcome.NO_SEPARATOR),
                    new Cas(" | un texte", Announcements.Outcome.EMPTY),
                    new Cas("§ | un texte", Announcements.Outcome.EMPTY),
                    new Cas("titre | \n ", Announcements.Outcome.EMPTY),
                    new Cas("t".repeat(49) + " | un texte", Announcements.Outcome.TOO_LONG),
                    new Cas("titre | " + "x".repeat(281), Announcements.Outcome.TOO_LONG),
                    new Cas("titre | " + "x".repeat(10_000), Announcements.Outcome.TOO_LONG))) {
                Announcements.Outcome vu = annonce(e, source(maire), cas.brut());
                helper.assertTrue(vu == cas.attendu(), cas.attendu() + " attendu, vu " + vu);
            }
            helper.assertTrue(e.registre().lastSeq() == ligne && echo(e.serveur()).equals(avant)
                    && annonces(e.serveur()).latest().isEmpty() && recues(citoyen) == 0L
                    && annonces(e.serveur()).manualToday(EconomyClock.now()) == 0, "un refus n'écrit ni ne compte rien");

            String nom = citoyen.joueur().getGameProfile().getName();
            citoyen.composantsRecus();
            helper.assertTrue(annonce(e, source(maire), "§cRouge | ligne un\nligne deux @" + nom)
                    == Announcements.Outcome.PUBLISHED, "nettoyée et publiée");
            Announcements.Announcement a = annonces(e.serveur()).latest().orElseThrow();
            helper.assertTrue(a.title().equals("cRouge") && a.text().equals("ligne un ligne deux @" + nom),
                    "nettoyée : " + a);
            List<Component> recus = citoyen.composantsRecus();
            helper.assertTrue(recus.size() == 1 && JoueurDeTest.commandes(recus.get(0)).isEmpty()
                    && !recus.get(0).getString().contains("§"), "ni clic ni mise en forme : " + recus);
            List<EchoPost> nees = nees(e.serveur(), avant);
            helper.assertTrue(nees.size() == 1 && nees.get(0).mentions().isEmpty(), "aucune mention Écho : " + nees);

            String plein = "x".repeat(280);
            helper.assertTrue(annonce(e, source(maire), "Plein | " + plein) == Announcements.Outcome.PUBLISHED,
                    "280 pile accepté");
            helper.assertTrue(e.tete().reason().equals(plein), "et entier au registre : " + e.tete().reason().length());
            helper.assertTrue(nees(e.serveur(), avant).stream().anyMatch(p -> p.text().startsWith("Plein — x")
                    && p.text().length() == PhoneConfig.echoMaxText() && p.text().endsWith("…")),
                    "la copie d'Écho est coupée à sa borne");
            retirer(e.serveur(), avant);
            helper.succeed();
        }
    }

    /** Absent à la publication : l'annonce se montre une fois à la connexion pendant 24 h, jamais après. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void laConnexionMontreLesAnnoncesDe24hUneSeuleFois(GameTestHelper helper) {
        long t0 = EchoGameTests.quatorzeHeures();
        EconomyClock.setClock(() -> t0);
        try (Essai e = new Essai(helper)) {
            annonces(e.serveur()).resetForTests();
            JoueurDeTest equipe = e.equipe("an_cx_e");
            e.citoyen("an_cx_a").quitter();
            e.citoyen("an_cx_b").quitter();
            Set<UUID> avant = echo(e.serveur());
            helper.assertTrue(annonce(e, source(equipe), "Alpha " + e.sfx + " | a") == Announcements.Outcome.PUBLISHED,
                    "annonce A");

            EconomyClock.setClock(() -> t0 + 24 * HEURE - MINUTE);
            JoueurDeTest a = e.citoyen("an_cx_a");
            helper.assertTrue(aLaConnexion(a) == 1L, "à 23 h 59 : une fois, vu " + a.messagesALaConnexion());
            List<String> recus = a.messagesALaConnexion();
            helper.assertTrue(recus.get(recus.size() - 1).equals(CLE), "après les autres avis : " + recus);
            a.quitter();
            a = e.citoyen("an_cx_a");
            helper.assertTrue(aLaConnexion(a) == 0L, "jamais deux fois");
            helper.assertTrue(annonce(e, source(equipe), "Bravo " + e.sfx + " | b") == Announcements.Outcome.PUBLISHED,
                    "annonce B, A connecté la voit");
            a.quitter();

            EconomyClock.setClock(() -> t0 + 24 * HEURE + MINUTE);
            JoueurDeTest b = e.citoyen("an_cx_b");
            helper.assertTrue(aLaConnexion(b) == 1L && textes(b).get(0).contains("Bravo " + e.sfx),
                    "à 24 h 01 : la récente seule, vu " + textes(b));
            a = e.citoyen("an_cx_a");
            helper.assertTrue(aLaConnexion(a) == 0L, "celui qui l'a vue en direct ne la revoit pas");
            b.quitter();

            EconomyClock.setClock(() -> t0 + HEURE);
            b = e.citoyen("an_cx_b");
            helper.assertTrue(aLaConnexion(b) == 0L, "horloge reculée : rien de plus, vu " + textes(b));
            JoueurDeTest neuf = e.citoyen("an_cx_n");
            helper.assertTrue(aLaConnexion(neuf) == 1L && textes(neuf).get(0).contains("Bravo " + e.sfx),
                    "un nouveau venu ne revoit pas l'annonce close : " + textes(neuf));
            retirer(e.serveur(), avant);
            helper.succeed();
        } finally {
            EconomyClock.reset();
        }
    }

    /** Citoyen, ingénieur, faux joueur au nom du maire : refus, rien d'écrit. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void unCitoyenNAnnoncePas(GameTestHelper helper) {
        try (Essai e = new Essai(helper)) {
            annonces(e.serveur()).resetForTests();
            JoueurDeTest maire = e.maire("an_dr_m");
            JoueurDeTest citoyen = e.citoyen("an_dr_c");
            JoueurDeTest ingenieur = e.citoyen("an_dr_i");
            e.livre().assign(ingenieur.uuid(), "ingenieur");
            FakePlayer faux = FakePlayerFactory.get(helper.getLevel(), new GameProfile(maire.uuid(), "[Automate]"));
            Set<UUID> avant = echo(e.serveur());
            long ligne = e.registre().lastSeq();
            for (CommandSourceStack s : List.of(source(citoyen), source(ingenieur), faux.createCommandSourceStack())) {
                Announcements.Outcome vu = annonce(e, s, "intrus | texte");
                helper.assertTrue(vu == Announcements.Outcome.NOT_ALLOWED, "refusé, vu " + vu);
            }
            helper.assertTrue(e.commande(citoyen, "townhall announce intrus | texte") == 0, "la commande aussi");
            helper.assertTrue(e.registre().lastSeq() == ligne && echo(e.serveur()).equals(avant)
                    && annonces(e.serveur()).latest().isEmpty(), "rien d'écrit");
            helper.succeed();
        }
    }

    /** Sans maire, l'équipe annonce (console comprise) et le registre la nomme « Équipe du serveur ». */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void sansMaireLEquipeAnnonce(GameTestHelper helper) {
        try (Essai e = new Essai(helper)) {
            annonces(e.serveur()).resetForTests();
            e.livre().removeMayor();
            Set<UUID> avant = echo(e.serveur());
            helper.assertTrue(e.console("townhall announce Entretien " + e.sfx + " | Le port ferme ce soir.") == 1,
                    "la console annonce");
            TownRecord.Entry ligne = e.tete();
            helper.assertTrue(ligne.subject().equals(RecordSubject.ANNOUNCEMENT.name())
                    && ligne.author().kind() == RecordAuthor.Kind.STAFF
                    && RecordText.line(ligne).contains("Équipe du serveur"), "dit : " + RecordText.line(ligne));
            retirer(e.serveur(), avant);
            helper.succeed();
        }
    }
}
