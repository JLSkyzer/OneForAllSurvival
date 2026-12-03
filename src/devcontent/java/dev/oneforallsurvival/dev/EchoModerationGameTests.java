package dev.oneforallsurvival.dev;

import com.mojang.authlib.GameProfile;
import dev.oneforallsurvival.dev.AppelGameTests.Essai;
import dev.oneforallsurvival.dev.AppelGameTests.Paire;
import dev.oneforallsurvival.economy.EconomyClock;
import dev.oneforallsurvival.phone.echo.EchoBook;
import dev.oneforallsurvival.phone.echo.EchoListener;
import dev.oneforallsurvival.phone.echo.EchoPost;
import dev.oneforallsurvival.phone.echo.EchoRules;
import dev.oneforallsurvival.phone.echo.EchoService;
import dev.oneforallsurvival.phone.echo.EchoService.Feed;
import dev.oneforallsurvival.phone.echo.EchoService.LikeOutcome;
import dev.oneforallsurvival.phone.echo.EchoService.Outcome;
import dev.oneforallsurvival.phone.echo.EchoView;
import dev.oneforallsurvival.phone.photo.PhotoAccess;
import dev.oneforallsurvival.phone.photo.PhotoStore;
import dev.oneforallsurvival.phone.social.ModerationLog;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.commands.CommandSource;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.BeforeBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * La modération d'Écho par l'équipe (lot T5, tâche 3) : {@code /phone echo journal | de | retirer | suspendre | lever},
 * au niveau 2 seulement, un faux joueur au nom d'un membre de l'équipe refusé ; un retrait cache la publication de
 * tous les fils et de sa photo, se relit après relance et prévient l'auteur sans nommer l'équipe (tout de suite, ou à sa
 * connexion s'il est absent) ; la suspension bloque publier et aimer, se lève à l'heure dite, « toujours » tient après
 * relance ; le journal se lit par la ligne la plus récente et reste borné.
 *
 * <p>Lot {@code telephone_echo_moderation} : l'horloge de l'économie est fixée à 14 h (les essais qui la font avancer la
 * rendent dans la même étape). Chaque essai a ses joueurs sous des noms propres. Dans les séquences, aucune exception
 * autre qu'une assertion (leçon du 2026-11-20).
 */
@GameTestHolder("oneforallsurvival")
@PrefixGameTestTemplate(false)
public final class EchoModerationGameTests {

    static final String LOT = "telephone_echo_moderation";
    private static final String CLE_AVIS = "message.oneforallsurvival.echo.removed_notice";
    private static final String CLE_AVIS_PLUSIEURS = "message.oneforallsurvival.echo.removed_notice_many";

    private EchoModerationGameTests() {}

    @BeforeBatch(batch = LOT)
    public static void avant(ServerLevel level) {
        EchoGameTests.monter(level);
        long quatorze = EchoGameTests.quatorzeHeures();
        EconomyClock.setClock(() -> quatorze);
    }

    @AfterBatch(batch = LOT)
    public static void apres(ServerLevel level) {
        EconomyClock.reset();
        EchoGameTests.demonter(level);
    }

    // ---------------------------------------------------------------------------------------------
    // Aides
    // ---------------------------------------------------------------------------------------------

    /** Une source de commande qui garde ce qu'on lui dit. */
    private record Ecoute(List<Component> messages) implements CommandSource {
        @Override
        public void sendSystemMessage(Component message) {
            messages.add(message);
        }

        @Override
        public boolean acceptsSuccess() {
            return true;
        }

        @Override
        public boolean acceptsFailure() {
            return true;
        }

        @Override
        public boolean shouldInformAdmins() {
            return false;
        }
    }

    /** Le texte d'un message traduit sans fichier de langue : la clé puis ses arguments, à plat. */
    private static String aplat(Component message) {
        StringBuilder out = new StringBuilder();
        if (message.getContents() instanceof TranslatableContents t) {
            out.append(t.getKey());
            for (Object arg : t.getArgs()) {
                out.append(' ').append(arg instanceof Component c ? aplat(c) : String.valueOf(arg));
            }
        } else {
            out.append(message.getString());
        }
        for (Component enfant : message.getSiblings()) {
            out.append(' ').append(aplat(enfant));
        }
        return out.toString();
    }

    private static String tout(List<Component> sortie) {
        StringBuilder out = new StringBuilder();
        for (Component c : sortie) {
            out.append(aplat(c)).append('\n');
        }
        return out.toString();
    }

    private static int commande(MinecraftServer serveur, CommandSourceStack source, String texte) {
        return serveur.getCommands().performPrefixedCommand(source, texte);
    }

    private static CommandSourceStack source(JoueurDeTest joueur, List<Component> sortie, int niveau) {
        return joueur.joueur().createCommandSourceStack().withSource(new Ecoute(sortie)).withPermission(niveau);
    }

    private static String nom(JoueurDeTest j) {
        return j.joueur().getGameProfile().getName();
    }

    private static ModerationLog.Line ligne(MinecraftServer serveur, UUID cible, ModerationLog.Kind genre) {
        return ModerationLog.get(serveur).recent(ModerationLog.Family.ECHO, 200).stream()
                .filter(l -> l.target().equals(cible) && l.kind() == genre).findFirst().orElse(null);
    }

    private static boolean vignetteSurDisque(GameTestHelper helper, UUID photo) {
        return Files.exists(PhotoStore.engine(EchoGameTests.serveur(helper)).files().directory().resolve("echo-thumbs")
                .resolve(photo + ".jpg"));
    }

    // ---------------------------------------------------------------------------------------------
    // Droits
    // ---------------------------------------------------------------------------------------------

    /**
     * Sans le niveau 2, ou en faux joueur au nom d'un membre de l'équipe avec le niveau 4 : les cinq sous-commandes sont
     * refusées et rien ne change (publication, suspension, journal). Le vrai membre de l'équipe, lui, retire.
     */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 400)
    public static void unJoueurSansDroitEtUnFauxJoueurAuNomDeLEquipeSontRefuses(GameTestHelper helper) {
        MinecraftServer serveur = EchoGameTests.serveur(helper);
        Paire p = EchoGameTests.paire(helper, "mdroit");
        Essai essai = p.essai();
        JoueurDeTest chef = essai.joueur("ec_mdroit_chef");
        List<Component> sortie = new ArrayList<>();
        helper.startSequence()
                .thenWaitUntil(() -> EchoGameTests.enService(helper, essai))
                .thenExecute(() -> {
                    AppelPaquetsGameTests.deverrouille(helper, p.m());
                    EchoService.Published r = EchoGameTests.publier(helper, p.m(), "ma publication", null);
                    EchoGameTests.issue(helper, r, Outcome.POSTED, "publication");
                    UUID id = r.id();
                    int lignes = ModerationLog.get(serveur).size(ModerationLog.Family.ECHO);
                    String joueur = nom(p.m());
                    List<String> commandes = List.of("phone echo retirer " + id, "phone echo journal",
                            "phone echo de " + joueur, "phone echo suspendre " + joueur + " toujours",
                            "phone echo suspendre " + joueur + " 5", "phone echo lever " + joueur);
                    FakePlayer faux = FakePlayerFactory.get(helper.getLevel(), new GameProfile(chef.uuid(), "ec_mdroit_chef"));
                    CommandSourceStack fauxSource = faux.createCommandSourceStack().withSource(new Ecoute(sortie))
                            .withPermission(4);
                    for (String c : commandes) {
                        helper.assertTrue(commande(serveur, source(p.l(), sortie, 0), c) == 0, "niveau 0 refusé : " + c);
                        helper.assertTrue(commande(serveur, source(p.l(), sortie, 1), c) == 0, "niveau 1 refusé : " + c);
                        helper.assertTrue(commande(serveur, fauxSource, c) == 0, "un faux joueur est refusé : " + c);
                    }
                    helper.assertTrue(EchoGameTests.livre(helper).visible(id).isPresent(), "la publication est intacte");
                    helper.assertTrue(!EchoGameTests.livre(helper).suspended(p.m().uuid(), EconomyClock.now()),
                            "aucune suspension posée");
                    helper.assertTrue(ModerationLog.get(serveur).size(ModerationLog.Family.ECHO) == lignes,
                            "rien au journal");
                    helper.assertTrue(commande(serveur, source(chef, sortie, 2), "phone echo retirer " + id) == 1,
                            "le vrai membre de l'équipe retire : " + tout(sortie));
                    essai.fermer();
                })
                .thenSucceed();
    }

    // ---------------------------------------------------------------------------------------------
    // Retrait
    // ---------------------------------------------------------------------------------------------

    /**
     * Un retrait : invisible dans « Tout », « Mentions » et « Mes publications », plus de « j'aime », plus de mention non
     * vue, plus de droit de voir sa photo ni sa vignette (l'équipe n'a pas retiré la photo : elle reste à son auteur),
     * ligne REMOVED au journal avec l'auteur réel et le membre de l'équipe, lecteurs prévenus, deuxième retrait refusé,
     * et tout cela se relit après une relance du monde. Une autre publication du même auteur, elle, reste.
     */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 600)
    public static void unRetraitCacheLaPublicationDeTousLesFilsEtDeSaPhotoEtSeRelitApresRelance(GameTestHelper helper) {
        MinecraftServer serveur = EchoGameTests.serveur(helper);
        Paire p = EchoGameTests.paire(helper, "mret");
        Essai essai = p.essai();
        JoueurDeTest chef = essai.joueur("ec_mret_chef");
        List<Component> sortie = new ArrayList<>();
        List<UUID> tombees = new ArrayList<>();
        EchoListener ecouteur = new EchoListener() {
            @Override
            public void postRemoved(UUID publication) {
                tombees.add(publication);
            }
        };
        EchoGameTests.ECOUTEURS.add(ecouteur);
        EchoService.addListener(ecouteur);
        UUID[] photo = new UUID[1];
        UUID[] ids = new UUID[2];
        helper.startSequence()
                .thenWaitUntil(() -> EchoGameTests.enService(helper, essai))
                .thenExecute(() -> {
                    AppelPaquetsGameTests.deverrouille(helper, p.m());
                    AppelPaquetsGameTests.deverrouille(helper, p.l());
                    photo[0] = EchoGameTests.deposer(helper, p.m(), p.phoneM(), 21, true);
                    EchoService.Published a = EchoGameTests.publier(helper, p.m(), "à retirer @" + nom(p.l()), photo[0]);
                    EchoService.Published b = EchoGameTests.publier(helper, p.m(), "celle-ci reste", null);
                    EchoGameTests.issue(helper, a, Outcome.POSTED, "la première");
                    EchoGameTests.issue(helper, b, Outcome.POSTED, "la seconde");
                    ids[0] = a.id();
                    ids[1] = b.id();
                    helper.assertTrue(EchoService.like(p.l().joueur(), ids[0], true) == LikeOutcome.DONE, "un « j'aime »");
                    helper.assertTrue(EchoService.unreadMentions(p.l().uuid(), serveur) == 1, "une mention non vue");
                })
                .thenWaitUntil(() -> helper.assertTrue(EchoGameTests.vignettePrete(helper, ids[0]), "vignette pas prête"))
                .thenExecute(() -> {
                    helper.assertTrue(EchoGameTests.vue(p.l(), ids[0]).isPresent(), "avant : visible");
                    helper.assertTrue(PhotoAccess.maySee(p.l().joueur(), EchoGameTests.sessionDe(helper, p.l()), photo[0]),
                            "avant : L voit la photo");
                    helper.assertTrue(vignetteSurDisque(helper, photo[0]), "avant : vignette sur disque");
                    helper.assertTrue(commande(serveur, source(chef, sortie, 2), "phone echo retirer " + ids[0]) == 1,
                            "retrait accepté : " + tout(sortie));
                    // Les trois fils.
                    helper.assertTrue(EchoService.page(p.l().joueur(), Feed.ALL, null, 20).stream()
                            .noneMatch(v -> v.id().equals(ids[0])), "absente de « Tout »");
                    helper.assertTrue(EchoService.page(p.l().joueur(), Feed.MENTIONS, null, 20).isEmpty(),
                            "absente de « Mentions »");
                    helper.assertTrue(EchoService.page(p.m().joueur(), Feed.MINE, null, 20).stream()
                            .noneMatch(v -> v.id().equals(ids[0])), "absente de « Mes publications »");
                    helper.assertTrue(EchoService.page(p.m().joueur(), Feed.MINE, null, 20).stream()
                            .anyMatch(v -> v.id().equals(ids[1])), "l'autre publication reste");
                    helper.assertTrue(EchoGameTests.vue(p.l(), ids[0]).isEmpty(), "plus de vue par identifiant");
                    helper.assertTrue(EchoService.unreadMentions(p.l().uuid(), serveur) == 0, "la mention ne compte plus");
                    helper.assertTrue(EchoService.like(p.l().joueur(), ids[0], false) == LikeOutcome.NO_SUCH_POST
                            && EchoService.like(p.l().joueur(), ids[0], true) == LikeOutcome.NO_SUCH_POST,
                            "on ne l'aime ni ne la désaime plus");
                    helper.assertTrue(EchoGameTests.livre(helper).likeCount(ids[0]) == 0, "ses « j'aime » sont partis");
                    helper.assertTrue(!EchoService.delete(p.m().joueur(), ids[0]), "l'auteur ne la supprime plus");
                    // La photo.
                    helper.assertTrue(!PhotoAccess.maySee(p.l().joueur(), EchoGameTests.sessionDe(helper, p.l()), photo[0]),
                            "L ne voit plus la photo");
                    helper.assertTrue(!EchoService.readThumb(p.l().joueur(), EchoGameTests.sessionDe(helper, p.l()),
                            photo[0], r -> { }), "plus de vignette à lire");
                    helper.assertTrue(PhotoAccess.maySee(p.m().joueur(), EchoGameTests.sessionDe(helper, p.m()), photo[0]),
                            "elle reste dans la galerie de son auteur");
                    // Le journal et les lecteurs.
                    ModerationLog.Line l = ligne(serveur, ids[0], ModerationLog.Kind.REMOVED);
                    helper.assertTrue(l != null && p.m().uuid().equals(l.author()) && chef.uuid().equals(l.staff())
                            && l.authorName().equals(nom(p.m())), "ligne REMOVED : " + l);
                    helper.assertTrue(tombees.contains(ids[0]) && !tombees.contains(ids[1]),
                            "les lecteurs branchés sont prévenus du retrait seul");
                    sortie.clear();
                    helper.assertTrue(commande(serveur, source(chef, sortie, 2), "phone echo retirer " + ids[0]) == 0,
                            "déjà retirée : refusé");
                    helper.assertTrue(commande(serveur, source(chef, sortie, 2), "phone echo retirer " + UUID.randomUUID())
                            == 0, "inconnue : refusé");
                    helper.assertTrue(!EchoService.remove(serveur, ids[0], chef.uuid()), "le service la refuse aussi");
                    // La relance : le livre écrit puis relu garde le retrait.
                    EchoBook relu = EchoBook.load(EchoGameTests.livre(helper).save(new CompoundTag()));
                    helper.assertTrue(relu.get(ids[0]).filter(EchoPost::removed).isPresent()
                            && relu.visible(ids[0]).isEmpty(), "retirée après relance");
                    helper.assertTrue(relu.newestFirst(q -> true, null, 20).stream().noneMatch(q -> q.id().equals(ids[0])),
                            "absente de « Tout » après relance");
                    helper.assertTrue(relu.newestFirst(q -> q.mentions().contains(p.l().uuid()), null, 20).isEmpty(),
                            "absente de « Mentions » après relance");
                    helper.assertTrue(relu.newestFirst(q -> q.author().equals(p.m().uuid()), null, 20).size() == 1,
                            "absente de « Mes publications » après relance");
                    helper.assertTrue(!relu.referencedPhotos().contains(photo[0]), "elle ne retient plus sa photo");
                })
                .thenWaitUntil(() -> helper.assertTrue(!vignetteSurDisque(helper, photo[0]), "vignette pas encore effacée"))
                .thenExecute(essai::fermer)
                .thenSucceed();
    }

    /**
     * Deux publications citent la même photo : en retirer une garde la vignette de l'autre ; retirer la seconde l'efface.
     */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 600)
    public static void laVignetteEstGardeeTantQuUnePublicationVisibleCiteLaPhoto(GameTestHelper helper) {
        MinecraftServer serveur = EchoGameTests.serveur(helper);
        Paire p = EchoGameTests.paire(helper, "mdeux");
        Essai essai = p.essai();
        UUID[] photo = new UUID[1];
        UUID[] ids = new UUID[2];
        helper.startSequence()
                .thenWaitUntil(() -> EchoGameTests.enService(helper, essai))
                .thenExecute(() -> {
                    AppelPaquetsGameTests.deverrouille(helper, p.m());
                    AppelPaquetsGameTests.deverrouille(helper, p.l());
                    photo[0] = EchoGameTests.deposer(helper, p.m(), p.phoneM(), 22, true);
                    EchoService.Published a = EchoGameTests.publier(helper, p.m(), "une", photo[0]);
                    EchoService.Published b = EchoGameTests.publier(helper, p.m(), "deux", photo[0]);
                    EchoGameTests.issue(helper, a, Outcome.POSTED, "la première");
                    EchoGameTests.issue(helper, b, Outcome.POSTED, "la seconde");
                    ids[0] = a.id();
                    ids[1] = b.id();
                })
                .thenWaitUntil(() -> helper.assertTrue(EchoGameTests.vignettePrete(helper, ids[0])
                        && EchoGameTests.vignettePrete(helper, ids[1]), "vignettes pas prêtes"))
                .thenExecute(() -> {
                    helper.assertTrue(EchoService.remove(serveur, ids[0], new UUID(5, 5)), "la première retirée");
                })
                // Le fil d'entrées-sorties a le temps d'effacer à tort : on regarde le disque plus tard.
                .thenIdle(20)
                .thenExecute(() -> {
                    helper.assertTrue(vignetteSurDisque(helper, photo[0]), "la vignette reste : l'autre la cite");
                    helper.assertTrue(PhotoAccess.maySee(p.l().joueur(), EchoGameTests.sessionDe(helper, p.l()), photo[0]),
                            "la photo reste visible par la seconde");
                    Optional<EchoView> v = EchoGameTests.vue(p.l(), ids[1]);
                    helper.assertTrue(v.isPresent() && v.get().hasThumb(), "la seconde garde sa vignette : " + v);
                    helper.assertTrue(EchoService.remove(serveur, ids[1], new UUID(5, 5)), "la seconde retirée");
                    helper.assertTrue(!PhotoAccess.maySee(p.l().joueur(), EchoGameTests.sessionDe(helper, p.l()), photo[0]),
                            "plus aucune publication visible : la photo ne se voit plus");
                })
                .thenWaitUntil(() -> helper.assertTrue(!vignetteSurDisque(helper, photo[0]), "vignette pas encore effacée"))
                .thenExecute(essai::fermer)
                .thenSucceed();
    }

    /**
     * L'avis à l'auteur : tout de suite s'il est en ligne, sans le nom du membre de l'équipe ; gardé s'il est absent
     * (relu après une écriture du livre), remis une seule fois à sa connexion (une seule ligne pour plusieurs retraits).
     */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 400)
    public static void lAuteurEnLigneEstPreveniToutDeSuiteEtLAbsentASaConnexion(GameTestHelper helper) {
        MinecraftServer serveur = EchoGameTests.serveur(helper);
        Paire p = EchoGameTests.paire(helper, "mavis");
        Essai essai = p.essai();
        JoueurDeTest chef = essai.joueur("ec_mavis_chef");
        List<Component> sortie = new ArrayList<>();
        helper.startSequence()
                .thenWaitUntil(() -> EchoGameTests.enService(helper, essai))
                .thenExecute(() -> {
                    AppelPaquetsGameTests.deverrouille(helper, p.m());
                    EchoService.Published a = EchoGameTests.publier(helper, p.m(), "première", null);
                    EchoGameTests.issue(helper, a, Outcome.POSTED, "première");
                    p.m().composantsRecus();
                    helper.assertTrue(commande(serveur, source(chef, sortie, 2), "phone echo retirer " + a.id()) == 1,
                            "retrait : " + tout(sortie));
                    List<Component> recus = p.m().composantsRecus();
                    helper.assertTrue(recus.stream().anyMatch(c -> aplat(c).equals(CLE_AVIS)),
                            "avis tout de suite : " + recus.stream().map(EchoModerationGameTests::aplat).toList());
                    helper.assertTrue(recus.stream().noneMatch(c -> aplat(c).contains("ec_mavis_chef")),
                            "le nom du membre de l'équipe n'est pas dit à l'auteur");
                    helper.assertTrue(EchoGameTests.livre(helper).pendingRemovalNotices(p.m().uuid()) == 0,
                            "aucun avis gardé : il est en ligne");
                    EchoService.Published b = EchoGameTests.publier(helper, p.m(), "deuxième", null);
                    EchoService.Published c = EchoGameTests.publier(helper, p.m(), "troisième", null);
                    EchoGameTests.issue(helper, b, Outcome.POSTED, "deuxième");
                    EchoGameTests.issue(helper, c, Outcome.POSTED, "troisième");
                    p.m().quitter();
                    helper.assertTrue(EchoService.remove(serveur, b.id(), chef.uuid())
                            && EchoService.remove(serveur, c.id(), chef.uuid()), "deux retraits pendant l'absence");
                    helper.assertTrue(EchoGameTests.livre(helper).pendingRemovalNotices(p.m().uuid()) == 2,
                            "avis gardés pour l'absent");
                    EchoBook relu = EchoBook.load(EchoGameTests.livre(helper).save(new CompoundTag()));
                    helper.assertTrue(relu.pendingRemovalNotices(p.m().uuid()) == 2, "avis relus");
                    JoueurDeTest revenu = JoueurDeTest.rejoindre(helper.getLevel(), nom(p.m()),
                            helper.absoluteVec(EchoGameTests.ICI));
                    EchoGameTests.REJOINTS.add(revenu);
                    List<Component> alaConnexion = revenu.composantsALaConnexion();
                    helper.assertTrue(alaConnexion.stream().anyMatch(x -> aplat(x).equals(CLE_AVIS_PLUSIEURS + " 2")),
                            "avis remis à la connexion : "
                                    + alaConnexion.stream().map(EchoModerationGameTests::aplat).toList());
                    helper.assertTrue(EchoGameTests.livre(helper).pendingRemovalNotices(p.m().uuid()) == 0,
                            "remis une seule fois");
                    revenu.quitter();
                    JoueurDeTest encore = JoueurDeTest.rejoindre(helper.getLevel(), nom(p.m()),
                            helper.absoluteVec(EchoGameTests.ICI));
                    EchoGameTests.REJOINTS.add(encore);
                    helper.assertTrue(encore.composantsALaConnexion().stream()
                            .noneMatch(x -> aplat(x).startsWith("message.oneforallsurvival.echo.removed_notice")),
                            "plus d'avis à la connexion suivante");
                    essai.fermer();
                })
                .thenSucceed();
    }

    // ---------------------------------------------------------------------------------------------
    // Suspension
    // ---------------------------------------------------------------------------------------------

    /**
     * Suspendre : publier et aimer refusés (les autres publient), ses publications restent visibles, journal SUSPENDED ;
     * à durée, la levée vient d'elle-même à l'heure dite ; « toujours » tient après relance ; lever rend la parole (journal
     * LIFTED), lever un compte qui ne l'est pas est refusé ; heures hors bornes et joueur inconnu refusés.
     */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 400)
    public static void uneSuspensionBloquePublierEtAimerSeLeveALHeureDiteEtToujoursTientApresRelance(GameTestHelper helper) {
        MinecraftServer serveur = EchoGameTests.serveur(helper);
        Paire p = EchoGameTests.paire(helper, "msusp");
        Essai essai = p.essai();
        JoueurDeTest chef = essai.joueur("ec_msusp_chef");
        List<Component> sortie = new ArrayList<>();
        long t0 = EconomyClock.now();
        helper.startSequence()
                .thenWaitUntil(() -> EchoGameTests.enService(helper, essai))
                .thenExecute(() -> {
                    AppelPaquetsGameTests.deverrouille(helper, p.m());
                    AppelPaquetsGameTests.deverrouille(helper, p.l());
                    String m = nom(p.m());
                    EchoService.Published avant = EchoGameTests.publier(helper, p.m(), "avant la suspension", null);
                    EchoGameTests.issue(helper, avant, Outcome.POSTED, "avant");
                    EchoService.Published deL = EchoGameTests.publier(helper, p.l(), "de L", null);
                    EchoGameTests.issue(helper, deL, Outcome.POSTED, "L");
                    helper.assertTrue(commande(serveur, source(chef, sortie, 2), "phone echo suspendre " + m + " 2") == 1,
                            "suspension de deux heures : " + tout(sortie));
                    ModerationLog.Line l = ligne(serveur, p.m().uuid(), ModerationLog.Kind.SUSPENDED);
                    helper.assertTrue(l != null && chef.uuid().equals(l.staff()) && m.equals(l.authorName()),
                            "ligne SUSPENDED : " + l);
                    EchoGameTests.issue(helper, EchoGameTests.publier(helper, p.m(), "muet", null), Outcome.SUSPENDED,
                            "publier");
                    helper.assertTrue(EchoService.like(p.m().joueur(), deL.id(), true) == LikeOutcome.SUSPENDED,
                            "aimer");
                    helper.assertTrue(EchoGameTests.vue(p.l(), avant.id()).isPresent(),
                            "ses publications restent visibles");
                    EchoGameTests.issue(helper, EchoGameTests.publier(helper, p.l(), "L publie", null), Outcome.POSTED,
                            "les autres ne sont pas touchés");
                    long deuxHeures = 2 * 3_600_000L;
                    EconomyClock.setClock(() -> t0 + deuxHeures - 1);
                    EchoGameTests.issue(helper, EchoGameTests.publier(helper, p.m(), "muet", null), Outcome.SUSPENDED,
                            "une milliseconde avant la fin");
                    EconomyClock.setClock(() -> t0 + deuxHeures);
                    EchoGameTests.issue(helper, EchoGameTests.publier(helper, p.m(), "libre", null), Outcome.POSTED,
                            "à l'heure dite");
                    EconomyClock.setClock(() -> t0);
                    // « Toujours » tient, aussi après relance.
                    sortie.clear();
                    helper.assertTrue(commande(serveur, source(chef, sortie, 2), "phone echo suspendre " + m + " toujours")
                            == 1, "suspension sans fin : " + tout(sortie));
                    EconomyClock.setClock(() -> t0 + 400L * EchoRules.DAY);
                    EchoGameTests.issue(helper, EchoGameTests.publier(helper, p.m(), "muet", null), Outcome.SUSPENDED,
                            "« toujours » tient quatre cents jours plus tard");
                    EchoBook relu = EchoBook.load(EchoGameTests.livre(helper).save(new CompoundTag()));
                    helper.assertTrue(relu.suspended(p.m().uuid(), t0 + 400L * EchoRules.DAY), "« toujours » tient après relance");
                    EconomyClock.setClock(() -> t0);
                    // Bornes et inconnus.
                    helper.assertTrue(commande(serveur, source(chef, sortie, 2), "phone echo suspendre " + m + " 0") == 0,
                            "0 heure refusée");
                    helper.assertTrue(commande(serveur, source(chef, sortie, 2), "phone echo suspendre " + m + " 8785") == 0,
                            "plus d'un an refusé");
                    helper.assertTrue(commande(serveur, source(chef, sortie, 2), "phone echo suspendre " + m + " deux") == 0,
                            "durée illisible refusée");
                    helper.assertTrue(commande(serveur, source(chef, sortie, 2),
                            "phone echo suspendre PersonneDeCeNom9 toujours") == 0, "joueur inconnu refusé");
                    helper.assertTrue(commande(serveur, source(chef, sortie, 2), "phone echo lever PersonneDeCeNom9") == 0,
                            "lever un inconnu : refusé");
                    // Lever.
                    helper.assertTrue(commande(serveur, source(chef, sortie, 2), "phone echo lever " + m) == 1, "levée");
                    ModerationLog.Line levee = ligne(serveur, p.m().uuid(), ModerationLog.Kind.LIFTED);
                    helper.assertTrue(levee != null && chef.uuid().equals(levee.staff()), "ligne LIFTED : " + levee);
                    EchoGameTests.issue(helper, EchoGameTests.publier(helper, p.m(), "enfin", null), Outcome.POSTED,
                            "après la levée");
                    helper.assertTrue(EchoService.like(p.m().joueur(), deL.id(), true) == LikeOutcome.DONE, "aimer de nouveau");
                    int lignes = ModerationLog.get(serveur).size(ModerationLog.Family.ECHO);
                    helper.assertTrue(commande(serveur, source(chef, sortie, 2), "phone echo lever " + m) == 0,
                            "lever un compte qui ne l'est pas : refusé");
                    helper.assertTrue(ModerationLog.get(serveur).size(ModerationLog.Family.ECHO) == lignes,
                            "rien au journal pour une levée sans objet");
                    essai.fermer();
                })
                .thenSucceed();
    }

    // ---------------------------------------------------------------------------------------------
    // Journal et consultation
    // ---------------------------------------------------------------------------------------------

    /**
     * Le journal se lit par la ligne la plus récente d'abord, reste borné à 2 000 lignes par famille, refuse plus de
     * 100 lignes, et ne dit ni UUID de joueur ni texte de publication.
     */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 200)
    public static void leJournalSeLitParLaLigneLaPlusRecenteEtResteBorne(GameTestHelper helper) {
        MinecraftServer serveur = EchoGameTests.serveur(helper);
        JoueurDeTest chef = PhotoStockageGameTests.joueur(helper, "EchoModChefJ");
        List<Component> sortie = new ArrayList<>();
        helper.startSequence()
                .thenExecute(() -> {
                    ModerationLog log = ModerationLog.get(serveur);
                    UUID auteur = UUID.nameUUIDFromBytes("EchoModJournal".getBytes());
                    // Plus de lignes que la borne : la plus ancienne tombe. Dans une même étape, aucun autre essai
                    // ne s'intercale.
                    for (int i = 0; i < ModerationLog.MAX_PER_FAMILY + 10; i++) {
                        log.add(new ModerationLog.Line(i, ModerationLog.Family.ECHO, ModerationLog.Kind.REMOVED,
                                UUID.randomUUID(), auteur, "EchoModJournal", chef.uuid()));
                    }
                    UUID recente = UUID.randomUUID();
                    log.add(new ModerationLog.Line(10_000_000L, ModerationLog.Family.ECHO, ModerationLog.Kind.SUSPENDED,
                            recente, auteur, "EchoModJournal", chef.uuid()));
                    helper.assertTrue(log.size(ModerationLog.Family.ECHO) == ModerationLog.MAX_PER_FAMILY,
                            "journal borné : " + log.size(ModerationLog.Family.ECHO));
                    int r = commande(serveur, source(chef, sortie, 2), "phone echo journal 1");
                    String texte = tout(sortie);
                    helper.assertTrue(r == 1 && texte.contains(recente.toString()) && texte.contains("EchoModJournal")
                            && texte.contains("EchoModChefJ") && texte.contains("kind.suspended"),
                            "la ligne la plus récente d'abord : " + r + " " + texte);
                    helper.assertTrue(!texte.contains(auteur.toString()) && !texte.contains(chef.uuid().toString()),
                            "aucun UUID de joueur dans la réponse");
                    sortie.clear();
                    helper.assertTrue(commande(serveur, source(chef, sortie, 2), "phone echo journal 5") == 5,
                            "cinq lignes demandées");
                    sortie.clear();
                    helper.assertTrue(commande(serveur, source(chef, sortie, 2), "phone echo journal") == 10,
                            "dix lignes par défaut");
                    helper.assertTrue(commande(serveur, source(chef, sortie, 2), "phone echo journal 101") == 0,
                            "plus de 100 : refusé à l'analyse");
                    helper.assertTrue(commande(serveur, source(chef, sortie, 2), "phone echo journal 0") == 0,
                            "zéro : refusé à l'analyse");
                })
                .thenSucceed();
    }

    /**
     * {@code de <joueur>} : les publications de ce joueur (casse ignorée), la plus récente d'abord, avec leur état (visible
     * ou retirée) et un texte abrégé à 80 caractères, sans UUID ; un nom sans publication ne rend rien ; la suspension en
     * cours est dite.
     */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 400)
    public static void deListeLesPublicationsDUnJoueurAvecLEtatEtSaSuspension(GameTestHelper helper) {
        MinecraftServer serveur = EchoGameTests.serveur(helper);
        Paire p = EchoGameTests.paire(helper, "mde");
        Essai essai = p.essai();
        JoueurDeTest chef = essai.joueur("ec_mde_chef");
        List<Component> sortie = new ArrayList<>();
        helper.startSequence()
                .thenWaitUntil(() -> EchoGameTests.enService(helper, essai))
                .thenExecute(() -> {
                    AppelPaquetsGameTests.deverrouille(helper, p.m());
                    EchoService.Published longue = EchoGameTests.publier(helper, p.m(), "x".repeat(100), null);
                    EchoService.Published courte = EchoGameTests.publier(helper, p.m(), "bonjour l'île", null);
                    EchoGameTests.issue(helper, longue, Outcome.POSTED, "longue");
                    EchoGameTests.issue(helper, courte, Outcome.POSTED, "courte");
                    helper.assertTrue(EchoService.remove(serveur, courte.id(), chef.uuid()), "une retirée");
                    int r = commande(serveur, source(chef, sortie, 2), "phone echo de " + nom(p.m()).toUpperCase());
                    String texte = tout(sortie);
                    helper.assertTrue(r == 2 && texte.contains(longue.id().toString()) && texte.contains(courte.id().toString())
                            && texte.contains("state.visible") && texte.contains("state.removed"),
                            "les deux, visible et retirée : " + r + " " + texte);
                    helper.assertTrue(texte.contains("x".repeat(80) + "…") && !texte.contains("x".repeat(81)),
                            "texte abrégé à 80 caractères");
                    helper.assertTrue(texte.indexOf(courte.id().toString()) < texte.indexOf(longue.id().toString()),
                            "la plus récente d'abord");
                    helper.assertTrue(!texte.contains(p.m().uuid().toString()), "aucun UUID de joueur");
                    helper.assertTrue(!texte.contains("de.suspended"), "pas suspendu : rien à dire");
                    sortie.clear();
                    helper.assertTrue(commande(serveur, source(chef, sortie, 2), "phone echo de PersonneDeCeNom9") == 0,
                            "aucune publication d'un inconnu");
                    sortie.clear();
                    helper.assertTrue(commande(serveur, source(chef, sortie, 2),
                            "phone echo suspendre " + nom(p.m()) + " toujours") == 1, "suspension");
                    sortie.clear();
                    helper.assertTrue(commande(serveur, source(chef, sortie, 2), "phone echo de " + nom(p.m())) == 2,
                            "toujours deux");
                    helper.assertTrue(tout(sortie).contains("de.suspended_forever"), "la suspension est dite : " + tout(sortie));
                    essai.fermer();
                })
                .thenSucceed();
    }
}
