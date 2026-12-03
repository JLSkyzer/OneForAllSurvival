package dev.oneforallsurvival.dev;

import com.mojang.authlib.GameProfile;
import dev.oneforallsurvival.dev.AppelGameTests.Essai;
import dev.oneforallsurvival.dev.AppelGameTests.Paire;
import dev.oneforallsurvival.economy.EconomyClock;
import dev.oneforallsurvival.phone.shadow.ShadowBook;
import dev.oneforallsurvival.phone.shadow.ShadowListener;
import dev.oneforallsurvival.phone.shadow.ShadowService;
import dev.oneforallsurvival.phone.shadow.ShadowService.Join;
import dev.oneforallsurvival.phone.shadow.ShadowService.SendOutcome;
import dev.oneforallsurvival.phone.shadow.ShadowService.Status;
import dev.oneforallsurvival.phone.social.ModerationLog;
import dev.oneforallsurvival.role.RoleBook;
import dev.oneforallsurvival.role.RoleSavedData;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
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
 * La modération d'Ombre par l'équipe (lot T5, tâche 5) : {@code /phone ombre qui | canal | retirer | bannir | lever |
 * fermer | journal}, au niveau 2 seulement ; un maire, un policier, un faux joueur au nom de l'équipe sont refusés ;
 * chaque consultation de l'équipe est notée au journal (qui a regardé quoi) ; le retrait, le bannissement et la
 * fermeture changent l'état persistant et préviennent les écouteurs (la page, tâche 8).
 *
 * <p>Lot {@code telephone_ombre_moderation}. Chaque essai a ses joueurs, ses pseudos et ses canaux sous des noms
 * propres. Dans les séquences, aucune exception autre qu'une assertion (leçon du 2026-11-20).
 */
@GameTestHolder("oneforallsurvival")
@PrefixGameTestTemplate(false)
public final class OmbreModerationGameTests {

    static final String LOT = "telephone_ombre_moderation";
    private static final List<UUID> POLICIERS = new ArrayList<>();
    private static final List<ShadowListener> ECOUTEURS = new ArrayList<>();
    private static volatile Optional<UUID> maireAvant = Optional.empty();

    private OmbreModerationGameTests() {}

    @BeforeBatch(batch = LOT)
    public static void avant(ServerLevel level) {
        maireAvant = RoleSavedData.get(level.getServer()).book().mayor();
        OmbreGameTests.monter(level);
    }

    @AfterBatch(batch = LOT)
    public static void apres(ServerLevel level) {
        for (ShadowListener l : ECOUTEURS) {
            ShadowService.removeListener(l);
        }
        ECOUTEURS.clear();
        RoleBook roles = RoleSavedData.get(level.getServer()).book();
        for (UUID u : POLICIERS) {
            roles.assign(u, RoleBook.DEFAULT_ROLE_ID);
        }
        POLICIERS.clear();
        if (maireAvant.isPresent()) {
            roles.appointMayor(maireAvant.get());
        } else {
            roles.removeMayor();
        }
        OmbreGameTests.demonter(level);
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

    private static String texte(List<Component> sortie) {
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

    private static List<ModerationLog.Line> lignes(MinecraftServer serveur, ModerationLog.Kind genre) {
        return ModerationLog.get(serveur).recent(ModerationLog.Family.SHADOW, 2_000).stream()
                .filter(l -> l.kind() == genre).toList();
    }

    private static int total(MinecraftServer serveur) {
        return ModerationLog.get(serveur).size(ModerationLog.Family.SHADOW);
    }

    private static ModerationLog.Line derniere(MinecraftServer serveur, ModerationLog.Kind genre, UUID cible) {
        return lignes(serveur, genre).stream().filter(l -> l.target().equals(cible)).findFirst().orElse(null);
    }

    private static void ouvrir(GameTestHelper helper, Paire p) {
        AppelPaquetsGameTests.deverrouille(helper, p.m());
        AppelPaquetsGameTests.deverrouille(helper, p.l());
    }

    private static long maintenant() {
        return EconomyClock.now();
    }

    // ---------------------------------------------------------------------------------------------
    // Droits
    // ---------------------------------------------------------------------------------------------

    /**
     * Sans le niveau 2 (niveaux 0 et 1, le maire, un policier) ou en faux joueur au nom d'un membre de l'équipe avec le
     * niveau 4 : les sous-commandes sont refusées et rien ne change (message, canal, bannissement, journal). Le vrai
     * membre de l'équipe, lui, lève l'anonymat, sans que la réponse porte un UUID ni le {@code phone_id} entier.
     */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 400)
    public static void unMaireUnPolicierEtUnFauxJoueurSontRefusesLEquipeSeuleLeveLAnonymat(GameTestHelper helper) {
        MinecraftServer serveur = OmbreGameTests.serveur(helper);
        Paire p = OmbreGameTests.paire(helper, "mdr");
        Essai essai = p.essai();
        JoueurDeTest chef = essai.joueur("omm_dro_chef");
        JoueurDeTest flic = essai.joueur("omm_dro_flic");
        List<Component> sortie = new ArrayList<>();
        helper.startSequence()
                .thenWaitUntil(() -> OmbreGameTests.enService(helper, essai))
                .thenExecute(() -> {
                    ouvrir(helper, p);
                    OmbreGameTests.pseudo(helper, p.m(), "Droit_M");
                    OmbreGameTests.rejoindre(helper, p.m(), "Droit-canal", Join.JOINED, "M crée");
                    UUID message = OmbreGameTests.ecrire(helper, p.m(), "Droit-canal", "salut", SendOutcome.SENT, "M écrit");
                    RoleBook roles = RoleSavedData.get(serveur).book();
                    roles.appointMayor(p.l().uuid());
                    roles.assign(flic.uuid(), "policier");
                    POLICIERS.add(flic.uuid());
                    int lignes = total(serveur);
                    List<String> commandes = List.of("phone ombre qui Droit_M", "phone ombre canal \"Droit-canal\"",
                            "phone ombre canal \"Droit-canal\" 5", "phone ombre retirer " + message,
                            "phone ombre bannir Droit_M toujours", "phone ombre bannir Droit_M 5",
                            "phone ombre lever Droit_M", "phone ombre fermer Droit-canal", "phone ombre journal");
                    FakePlayer faux = FakePlayerFactory.get(helper.getLevel(), new GameProfile(chef.uuid(), "omm_dro_chef"));
                    CommandSourceStack fauxSource = faux.createCommandSourceStack().withSource(new Ecoute(sortie))
                            .withPermission(4);
                    helper.assertTrue(roles.isMayor(p.l().uuid()), "témoin : L est maire");
                    for (String c : commandes) {
                        helper.assertTrue(commande(serveur, source(p.l(), sortie, 0), c) == 0, "niveau 0 (maire) refusé : " + c);
                        helper.assertTrue(commande(serveur, source(p.l(), sortie, 1), c) == 0, "niveau 1 refusé : " + c);
                        helper.assertTrue(commande(serveur, source(flic, sortie, 0), c) == 0, "un policier refusé : " + c);
                        helper.assertTrue(commande(serveur, fauxSource, c) == 0, "un faux joueur est refusé : " + c);
                    }
                    helper.assertTrue(OmbreGameTests.livre(helper).messageCount("droit-canal") == 1, "le message est intact");
                    helper.assertTrue(OmbreGameTests.livre(helper).channelExists("droit-canal"), "le canal est intact");
                    helper.assertTrue(OmbreGameTests.livre(helper).banCount() == 0, "aucun bannissement posé");
                    helper.assertTrue(total(serveur) == lignes, "rien au journal");
                    helper.assertTrue(!texte(sortie).contains(nom(p.m())) && !texte(sortie).contains("salut"), "les refusés n'apprennent rien : " + texte(sortie));
                    sortie.clear();
                    // Le vrai membre de l'équipe.
                    helper.assertTrue(commande(serveur, source(chef, sortie, 2), "phone ombre qui droit_m") == 1,
                            "l'équipe lève l'anonymat : " + texte(sortie));
                    String reponse = texte(sortie);
                    UUID telephone = OmbreGameTests.telephone(p, p.m());
                    helper.assertTrue(reponse.contains("Droit_M") && reponse.contains(nom(p.m())), "pseudo et nom : " + reponse);
                    helper.assertTrue(!reponse.contains(p.m().uuid().toString()) && !reponse.contains(telephone.toString()),
                            "ni l'UUID du joueur ni le phone_id entier dans la réponse : " + reponse);
                    ModerationLog.Line l = derniere(serveur, ModerationLog.Kind.UNMASKED, telephone);
                    helper.assertTrue(l != null && chef.uuid().equals(l.staff()) && p.m().uuid().equals(l.author())
                            && nom(p.m()).equals(l.authorName()), "la consultation est notée : qui a regardé quoi");
                    essai.fermer();
                })
                .thenSucceed();
    }

    // ---------------------------------------------------------------------------------------------
    // Consultation : qui, canal, journal
    // ---------------------------------------------------------------------------------------------

    /**
     * {@code canal} rend les messages avec leurs auteurs réels (noms, pas d'UUID), du plus ancien au plus récent, {@code n}
     * au plus ; {@code qui} le joueur et la date ; chaque consultation réussie est une ligne du journal (le canal par un
     * identifiant tiré de sa clé, jamais son nom) ; une cible inconnue ne laisse aucune ligne ; {@code journal} se lit
     * par la ligne la plus récente, sans un mot des messages ; la page d'un lecteur reste anonyme.
     */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 400)
    public static void chaqueConsultationDeLEquipeEstNoteAuJournalEtLesAuteursSontLusParLEquipeSeule(GameTestHelper helper) {
        MinecraftServer serveur = OmbreGameTests.serveur(helper);
        Paire p = OmbreGameTests.paire(helper, "mco");
        Essai essai = p.essai();
        JoueurDeTest chef = essai.joueur("omm_con_chef");
        List<Component> sortie = new ArrayList<>();
        helper.startSequence()
                .thenWaitUntil(() -> OmbreGameTests.enService(helper, essai))
                .thenExecute(() -> {
                    ouvrir(helper, p);
                    OmbreGameTests.pseudo(helper, p.m(), "Cons_M");
                    OmbreGameTests.pseudo(helper, p.l(), "Cons_L");
                    OmbreGameTests.rejoindre(helper, p.m(), "Cons canal", Join.JOINED, "M crée");
                    OmbreGameTests.rejoindre(helper, p.l(), "cons CANAL", Join.JOINED, "L rejoint");
                    OmbreGameTests.ecrire(helper, p.m(), "Cons canal", "bonjour de M", SendOutcome.SENT, "M");
                    OmbreGameTests.ecrire(helper, p.l(), "Cons canal", "bonjour de L", SendOutcome.SENT, "L");
                    int avant = total(serveur);
                    helper.assertTrue(commande(serveur, source(chef, sortie, 2), "phone ombre canal \"cons CANAL\"") == 2,
                            "deux messages : " + texte(sortie));
                    String vu = texte(sortie);
                    helper.assertTrue(vu.contains("bonjour de M") && vu.contains("bonjour de L") && vu.contains(nom(p.m()))
                            && vu.contains(nom(p.l())) && vu.contains("Cons_M") && vu.contains("Cons_L"),
                            "textes, pseudos et noms réels : " + vu);
                    helper.assertTrue(vu.indexOf("bonjour de M") < vu.indexOf("bonjour de L"), "du plus ancien au plus récent");
                    for (String secret : new String[] {p.m().uuid().toString(), p.l().uuid().toString(),
                            OmbreGameTests.telephone(p, p.m()).toString(), OmbreGameTests.telephone(p, p.l()).toString()}) {
                        helper.assertTrue(!vu.contains(secret), "aucun UUID ni phone_id dans la réponse");
                    }
                    sortie.clear();
                    helper.assertTrue(commande(serveur, source(chef, sortie, 2), "phone ombre canal \"Cons canal\" 1") == 1,
                            "n = 1 : le plus récent");
                    helper.assertTrue(texte(sortie).contains("bonjour de L") && !texte(sortie).contains("bonjour de M"),
                            "n = 1 : " + texte(sortie));
                    sortie.clear();
                    helper.assertTrue(commande(serveur, source(chef, sortie, 2), "phone ombre qui Cons_L") == 1, "qui");
                    helper.assertTrue(texte(sortie).contains(nom(p.l())), "qui rend le nom : " + texte(sortie));
                    UUID canal = ShadowService.channelId("cons canal");
                    List<ModerationLog.Line> lus = lignes(serveur, ModerationLog.Kind.CHANNEL_READ);
                    helper.assertTrue(total(serveur) == avant + 3 && lus.size() >= 2, "trois consultations, trois lignes");
                    helper.assertTrue(lus.get(0).target().equals(canal) && chef.uuid().equals(lus.get(0).staff())
                            && lus.get(0).author() == null && lus.get(0).authorName().isEmpty(),
                            "la ligne du canal : identifiant tiré de la clé, jamais le nom");
                    helper.assertTrue(derniere(serveur, ModerationLog.Kind.UNMASKED, OmbreGameTests.telephone(p, p.l())) != null,
                            "ligne de « qui »");
                    // Une cible inconnue ne laisse aucune ligne.
                    int notes = total(serveur);
                    helper.assertTrue(commande(serveur, source(chef, sortie, 2), "phone ombre canal \"Canal-inconnu\"") == 0
                            && commande(serveur, source(chef, sortie, 2), "phone ombre qui Pseudo_Inconnu") == 0
                            && commande(serveur, source(chef, sortie, 2), "phone ombre qui ab") == 0,
                            "cibles inconnues refusées");
                    helper.assertTrue(total(serveur) == notes, "aucune ligne pour une cible inconnue");
                    // Le journal se lit par la ligne la plus récente, sans un mot des messages.
                    sortie.clear();
                    int lues = commande(serveur, source(chef, sortie, 2), "phone ombre journal");
                    String journal = texte(sortie);
                    helper.assertTrue(lues >= 3 && journal.contains("Cons canal") && journal.contains(nom(chef)),
                            "le journal dit le canal et qui a regardé : " + journal);
                    helper.assertTrue(journal.indexOf("kind.unmasked") < journal.indexOf("kind.channel_read"),
                            "la plus récente d'abord : " + journal);
                    helper.assertTrue(!journal.contains("bonjour"), "aucun texte de message au journal");
                    helper.assertTrue(commande(serveur, source(chef, sortie, 2), "phone ombre journal 0") == 0
                            && commande(serveur, source(chef, sortie, 2), "phone ombre journal 101") == 0, "bornes du journal");
                    // Un lecteur ne voit toujours que le pseudo.
                    ShadowService.Page page = OmbreGameTests.lire(p.l(), OmbreGameTests.session(helper, p.l()), "Cons canal");
                    helper.assertTrue(!OmbreGameTests.tout(page).contains(nom(p.m())), "la page reste anonyme");
                    essai.fermer();
                })
                .thenSucceed();
    }

    // ---------------------------------------------------------------------------------------------
    // Retrait d'un message
    // ---------------------------------------------------------------------------------------------

    /**
     * Un message retiré par l'équipe disparaît de la page de tous les membres et du disque (relu après relance), la ligne
     * {@code REMOVED} porte l'auteur réel et le membre de l'équipe, les écouteurs de la page en sont prévenus ; un
     * deuxième retrait, un message inconnu : refusés sans rien écrire.
     */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 400)
    public static void unMessageRetireDisparaitPourTousSeRelitSansLuiEtPrevientLesEcouteurs(GameTestHelper helper) {
        MinecraftServer serveur = OmbreGameTests.serveur(helper);
        Paire p = OmbreGameTests.paire(helper, "mre");
        Essai essai = p.essai();
        JoueurDeTest chef = essai.joueur("omm_ret_chef");
        List<Component> sortie = new ArrayList<>();
        List<UUID> retires = new ArrayList<>();
        List<Set<UUID>> membresPrevenus = new ArrayList<>();
        ShadowListener ecouteur = new ShadowListener() {
            @Override
            public void messageRemoved(String channelKey, UUID message, Set<UUID> members) {
                retires.add(message);
                membresPrevenus.add(members);
            }
        };
        ShadowService.addListener(ecouteur);
        ECOUTEURS.add(ecouteur);
        helper.startSequence()
                .thenWaitUntil(() -> OmbreGameTests.enService(helper, essai))
                .thenExecute(() -> {
                    ouvrir(helper, p);
                    int sl = OmbreGameTests.session(helper, p.l());
                    OmbreGameTests.pseudo(helper, p.m(), "Ret_M");
                    OmbreGameTests.pseudo(helper, p.l(), "Ret_L");
                    OmbreGameTests.rejoindre(helper, p.m(), "Ret canal", Join.JOINED, "M crée");
                    OmbreGameTests.rejoindre(helper, p.l(), "Ret canal", Join.JOINED, "L rejoint");
                    UUID mauvais = OmbreGameTests.ecrire(helper, p.m(), "Ret canal", "message à retirer", SendOutcome.SENT, "1");
                    UUID bon = OmbreGameTests.ecrire(helper, p.m(), "Ret canal", "message gardé", SendOutcome.SENT, "2");
                    int avant = total(serveur);
                    helper.assertTrue(commande(serveur, source(chef, sortie, 2), "phone ombre retirer " + mauvais) == 1,
                            "retrait : " + texte(sortie));
                    ShadowService.Page page = OmbreGameTests.lire(p.l(), sl, "Ret canal");
                    helper.assertTrue(page.messages().size() == 1 && page.messages().get(0).id().equals(bon),
                            "L ne lit plus que le message gardé");
                    ShadowBook relu = ShadowBook.load(OmbreGameTests.livre(helper).save(new CompoundTag()));
                    helper.assertTrue(relu.messageCount("ret canal") == 1 && relu.findMessage(mauvais).isEmpty(),
                            "après relance : plus de message retiré, et il ne se relit pas par son identifiant");
                    ModerationLog.Line l = derniere(serveur, ModerationLog.Kind.REMOVED, mauvais);
                    helper.assertTrue(l != null && total(serveur) == avant + 1 && chef.uuid().equals(l.staff())
                            && p.m().uuid().equals(l.author()) && nom(p.m()).equals(l.authorName()),
                            "ligne REMOVED : auteur réel et membre de l'équipe");
                    helper.assertTrue(retires.equals(List.of(mauvais)) && membresPrevenus.get(0).size() == 2
                            && membresPrevenus.get(0).contains(OmbreGameTests.telephone(p, p.l())),
                            "les écouteurs sont prévenus, avec les membres : " + retires);
                    helper.assertTrue(commande(serveur, source(chef, sortie, 2), "phone ombre retirer " + mauvais) == 0
                            && commande(serveur, source(chef, sortie, 2), "phone ombre retirer " + UUID.randomUUID()) == 0,
                            "deuxième retrait et inconnu refusés");
                    helper.assertTrue(total(serveur) == avant + 1 && retires.size() == 1, "rien d'écrit ni de poussé au refus");
                    essai.fermer();
                })
                .thenSucceed();
    }

    // ---------------------------------------------------------------------------------------------
    // Bannissement
    // ---------------------------------------------------------------------------------------------

    /**
     * Un bannissement ferme à un pseudo (et à son joueur, et à son téléphone) l'envoi et « Rejoindre » ; lire reste
     * permis ; un autre n'est pas touché ; « toujours » se relit après relance ; une durée tient tant que l'équipe ne la
     * lève pas ; un joueur sans pseudo se bannit par son nom ; la levée est notée, une levée sans bannissement ne l'est
     * pas ; durées hors bornes et cibles inconnues refusées.
     */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 400)
    public static void unBannissementFermeEnvoiEtRejoindreSeRelitApresRelanceEtSeLeve(GameTestHelper helper) {
        MinecraftServer serveur = OmbreGameTests.serveur(helper);
        Paire p = OmbreGameTests.paire(helper, "mba");
        Essai essai = p.essai();
        JoueurDeTest chef = essai.joueur("omm_ban_chef");
        JoueurDeTest quidam = essai.joueur("omm_ban_vic");
        List<Component> sortie = new ArrayList<>();
        helper.startSequence()
                .thenWaitUntil(() -> OmbreGameTests.enService(helper, essai))
                .thenExecute(() -> {
                    ouvrir(helper, p);
                    int sm = OmbreGameTests.session(helper, p.m());
                    OmbreGameTests.pseudo(helper, p.m(), "Ban_M");
                    OmbreGameTests.pseudo(helper, p.l(), "Ban_L");
                    OmbreGameTests.rejoindre(helper, p.m(), "Ban canal", Join.JOINED, "M crée");
                    OmbreGameTests.rejoindre(helper, p.l(), "Ban canal", Join.JOINED, "L rejoint");
                    UUID telM = OmbreGameTests.telephone(p, p.m());
                    helper.assertTrue(commande(serveur, source(chef, sortie, 2), "phone ombre bannir ban_m toujours") == 1,
                            "bannir toujours : " + texte(sortie));
                    OmbreGameTests.ecrire(helper, p.m(), "Ban canal", "interdit", SendOutcome.BANNED, "M banni écrit");
                    OmbreGameTests.rejoindre(helper, p.m(), "Autre ban", Join.BANNED, "M banni rejoint");
                    helper.assertTrue(!OmbreGameTests.livre(helper).channelExists("autre ban"), "un refus ne crée rien");
                    helper.assertTrue(OmbreGameTests.lire(p.m(), sm, "Ban canal").status() == Status.OK, "lire reste permis");
                    OmbreGameTests.ecrire(helper, p.l(), "Ban canal", "L n'est pas touché", SendOutcome.SENT, "L");
                    helper.assertTrue(OmbreGameTests.livre(helper).banned(p.m().uuid(), new UUID(5, 5), maintenant()),
                            "le joueur, sur un autre téléphone");
                    helper.assertTrue(OmbreGameTests.livre(helper).banned(new UUID(5, 5), telM, maintenant()),
                            "le téléphone, avec un autre joueur");
                    ModerationLog.Line b = derniere(serveur, ModerationLog.Kind.BANNED, telM);
                    helper.assertTrue(b != null && chef.uuid().equals(b.staff()) && p.m().uuid().equals(b.author()),
                            "ligne BANNED : auteur réel et membre de l'équipe");
                    ShadowBook relu = ShadowBook.load(OmbreGameTests.livre(helper).save(new CompoundTag()));
                    helper.assertTrue(relu.banned(p.m().uuid(), telM, maintenant()), "« toujours » tient après relance");
                    // Une durée : tient jusqu'à la levée ; le balayage ne la lève pas avant l'heure.
                    helper.assertTrue(commande(serveur, source(chef, sortie, 2), "phone ombre bannir Ban_L 1") == 1, "une heure");
                    ShadowService.sweep(serveur);
                    OmbreGameTests.ecrire(helper, p.l(), "Ban canal", "interdit", SendOutcome.BANNED, "L banni écrit");
                    int notes = total(serveur);
                    helper.assertTrue(commande(serveur, source(chef, sortie, 2), "phone ombre lever Ban_L") == 1, "lever");
                    OmbreGameTests.ecrire(helper, p.l(), "Ban canal", "de retour", SendOutcome.SENT, "L levé écrit");
                    helper.assertTrue(total(serveur) == notes + 1 && derniere(serveur, ModerationLog.Kind.UNBANNED,
                            OmbreGameTests.telephone(p, p.l())) != null, "la levée est notée");
                    helper.assertTrue(commande(serveur, source(chef, sortie, 2), "phone ombre lever Ban_L") == 0
                            && total(serveur) == notes + 1, "lever sans bannissement : refusé, rien noté");
                    // Un joueur sans pseudo se bannit par son nom.
                    helper.assertTrue(commande(serveur, source(chef, sortie, 2), "phone ombre bannir omm_ban_vic 2") == 1,
                            "bannir un joueur par son nom : " + texte(sortie));
                    helper.assertTrue(OmbreGameTests.livre(helper).banned(quidam.uuid(), new UUID(6, 6), maintenant()),
                            "le joueur nommé est banni");
                    helper.assertTrue(commande(serveur, source(chef, sortie, 2), "phone ombre lever omm_ban_vic") == 1, "levé");
                    // Bornes et cibles inconnues.
                    int fin = total(serveur);
                    for (String c : List.of("phone ombre bannir Ban_M 0", "phone ombre bannir Ban_M 9000",
                            "phone ombre bannir Pseudo_Inconnu toujours", "phone ombre lever Pseudo_Inconnu")) {
                        helper.assertTrue(commande(serveur, source(chef, sortie, 2), c) == 0, "refusé : " + c);
                    }
                    helper.assertTrue(total(serveur) == fin, "rien noté pour ces refus");
                    helper.assertTrue(commande(serveur, source(chef, sortie, 2), "phone ombre lever Ban_M") == 1, "lever M");
                    OmbreGameTests.ecrire(helper, p.m(), "Ban canal", "libre", SendOutcome.SENT, "M levé écrit");
                    essai.fermer();
                })
                .thenSucceed();
    }

    // ---------------------------------------------------------------------------------------------
    // Fermeture d'un canal
    // ---------------------------------------------------------------------------------------------

    /**
     * Un canal fermé perd ses membres et ses messages (pour tous, après relance aussi), son identifiant de journal le
     * dit, les écouteurs reçoivent ses membres ; fermer un canal inconnu : refusé, rien noté ; le nom se comprend comme
     * « Rejoindre » (casse et espaces de bord ignorés).
     */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 400)
    public static void unCanalFermePerdSesMembresEtSesMessagesEtPrevientLesEcouteurs(GameTestHelper helper) {
        MinecraftServer serveur = OmbreGameTests.serveur(helper);
        Paire p = OmbreGameTests.paire(helper, "mfe");
        Essai essai = p.essai();
        JoueurDeTest chef = essai.joueur("omm_fer_chef");
        List<Component> sortie = new ArrayList<>();
        List<Set<UUID>> fermes = new ArrayList<>();
        ShadowListener ecouteur = new ShadowListener() {
            @Override
            public void channelClosed(String channelKey, Set<UUID> members) {
                fermes.add(members);
            }
        };
        ShadowService.addListener(ecouteur);
        ECOUTEURS.add(ecouteur);
        helper.startSequence()
                .thenWaitUntil(() -> OmbreGameTests.enService(helper, essai))
                .thenExecute(() -> {
                    ouvrir(helper, p);
                    int sm = OmbreGameTests.session(helper, p.m());
                    OmbreGameTests.pseudo(helper, p.m(), "Fer_M");
                    OmbreGameTests.pseudo(helper, p.l(), "Fer_L");
                    OmbreGameTests.rejoindre(helper, p.m(), "Ferme canal", Join.JOINED, "M crée");
                    OmbreGameTests.rejoindre(helper, p.l(), "Ferme canal", Join.JOINED, "L rejoint");
                    OmbreGameTests.ecrire(helper, p.m(), "Ferme canal", "avant la fermeture", SendOutcome.SENT, "M");
                    int notes = total(serveur);
                    helper.assertTrue(commande(serveur, source(chef, sortie, 2), "phone ombre fermer Inconnu canal") == 0
                            && total(serveur) == notes && fermes.isEmpty(), "canal inconnu : refusé, rien noté");
                    helper.assertTrue(commande(serveur, source(chef, sortie, 2), "phone ombre fermer   FERME canal ") == 1,
                            "fermer : " + texte(sortie));
                    helper.assertTrue(!OmbreGameTests.livre(helper).channelExists("ferme canal")
                            && OmbreGameTests.livre(helper).messageCount("ferme canal") == 0, "canal et messages partis");
                    helper.assertTrue(OmbreGameTests.lire(p.m(), sm, "Ferme canal").status() == Status.NOT_MEMBER
                            && ShadowService.joined(p.m().joueur(), sm).isEmpty(), "M n'en est plus membre");
                    ShadowBook relu = ShadowBook.load(OmbreGameTests.livre(helper).save(new CompoundTag()));
                    helper.assertTrue(!relu.channelExists("ferme canal"), "après relance : plus de canal");
                    ModerationLog.Line l = derniere(serveur, ModerationLog.Kind.CHANNEL_CLOSED,
                            ShadowService.channelId("ferme canal"));
                    helper.assertTrue(l != null && chef.uuid().equals(l.staff()) && total(serveur) == notes + 1,
                            "ligne CHANNEL_CLOSED");
                    helper.assertTrue(fermes.size() == 1 && fermes.get(0).size() == 2
                            && fermes.get(0).contains(OmbreGameTests.telephone(p, p.m())), "écouteurs : les deux membres");
                    helper.assertTrue(commande(serveur, source(chef, sortie, 2), "phone ombre fermer ferme canal") == 0,
                            "fermer deux fois : refusé");
                    OmbreGameTests.rejoindre(helper, p.m(), "Ferme canal", Join.JOINED, "le nom se reprend : canal neuf");
                    helper.assertTrue(OmbreGameTests.lire(p.m(), sm, "Ferme canal").messages().isEmpty(), "canal neuf et vide");
                    essai.fermer();
                })
                .thenSucceed();
    }
}
