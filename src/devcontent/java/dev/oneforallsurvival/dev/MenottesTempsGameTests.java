package dev.oneforallsurvival.dev;

import dev.oneforallsurvival.police.PoliceAction;
import dev.oneforallsurvival.police.PoliceRegistry;
import dev.oneforallsurvival.police.PoliceRestraints;
import dev.oneforallsurvival.police.Restraint;
import dev.oneforallsurvival.police.RestraintRules;
import dev.oneforallsurvival.police.RestraintService;
import dev.oneforallsurvival.police.RestraintService.Outcome;
import dev.oneforallsurvival.role.RoleBook;
import java.io.IOException;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * Le délai des menottes se compte en temps <b>connecté</b> (lot P1, tâche 4, Review Focus 2) : une déconnexion fige le
 * compte, rien ne compte hors ligne, les menottes survivent à l'écriture et à la relecture du playerdata (vraie reconnexion
 * d'un joueur d'essai de même nom), et tombent à 30 minutes connectées. L'horloge des échantillons est injectée.
 */
@GameTestHolder("oneforallsurvival")
@PrefixGameTestTemplate(false)
public final class MenottesTempsGameTests {

    private static final String LOT = "police_menottes_temps";
    private static final long MINUTE = 60_000L;
    private static final long DEPART = 7_000_000_000_000L;

    /** L'horloge du lot : chaque essai l'avance de son côté, ses joueurs sont les siens. */
    private static final AtomicLong HORLOGE = new AtomicLong(DEPART);

    private MenottesTempsGameTests() {}

    @AfterBatch(batch = LOT)
    public static void apres(ServerLevel level) {
        RestraintService.useClock(null);
        RestraintService.useRoll(null);
        RestraintService.reset();
        PoliceRestraints.useCuffs(null);
        SoinsGameTests.apres(level);
    }

    private static MinecraftServer serveur(GameTestHelper helper) {
        return helper.getLevel().getServer();
    }

    /** Une minute connectée de plus, échantillon par échantillon (l'écart d'un échantillon ne dépasse jamais une minute). */
    private static void passer(GameTestHelper helper, long minutes) {
        for (long i = 0; i < minutes; i++) {
            HORLOGE.addAndGet(MINUTE);
            RestraintService.sample(serveur(helper), HORLOGE.get());
        }
    }

    private static JoueurDeTest menotter(GameTestHelper helper, SoinsGameTests.Scene s, String nom, double x, double z,
            ItemStack menottes) {
        JoueurDeTest police = s.joueur(nom + "_p", RoleBook.POLICE_ROLE_ID, new Vec3(x - 1, 1, z));
        JoueurDeTest cible = s.joueur(nom, RoleBook.DEFAULT_ROLE_ID, new Vec3(x, 1, z));
        helper.assertTrue(MenottesGameTests.menotterUnEtourdi(police.joueur(), cible.joueur(), menottes) == Outcome.DONE,
                "départ : " + nom + " menotté");
        return cible;
    }

    /** Le compte (millisecondes) lu dans le playerdata écrit sur le disque par une sauvegarde automatique. */
    private static CompoundTag surLeDisque(MinecraftServer serveur, ServerPlayer p) throws IOException {
        SauvegardeDEssai.automatique(serveur);
        CompoundTag fichier = NbtIo.readCompressed(SauvegardeDEssai.fichierDuJoueur(serveur, p.getUUID()).toFile());
        return fichier.getCompound("ForgeData").getCompound("PlayerPersisted").getCompound(Restraint.KEY);
    }

    /**
     * 20 min connectées, départ, 2 h hors ligne, retour : toujours menotté à 20 min ; 10 min de plus : libéré, menottes
     * au sol à ses pieds. Le compte et la pile renommée sont écrits sur le disque et relus par une vraie reconnexion.
     */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 400)
    public static void leDelaiSeCompteEnTempsConnecteEtSurvitALaRelecture(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        JoueurDeTest retour = null;
        try {
            HORLOGE.set(DEPART);
            RestraintService.useClock(HORLOGE::get);
            ItemStack menottes = new ItemStack(PoliceRegistry.HANDCUFFS.get());
            menottes.setHoverName(Component.literal("Menottes de Moore"));
            JoueurDeTest joueur = menotter(helper, s, "mt_delai", 3.5, 3.5, menottes);
            ServerPlayer p = joueur.joueur();
            String nom = p.getGameProfile().getName();
            java.util.UUID uuid = p.getUUID();
            passer(helper, 20);
            Restraint etat = Restraint.read(p).orElseThrow();
            helper.assertTrue(etat.connectedMillis() == 20 * MINUTE, "20 min connectées : " + etat.connectedMillis());

            CompoundTag disque = surLeDisque(serveur(helper), p);
            helper.assertTrue(disque.getLong("connected") == 20 * MINUTE, "sur le disque : 20 min : " + disque.getLong("connected"));
            helper.assertTrue(Restraint.read(p).orElseThrow().cuffs().getHoverName().getString().equals("Menottes de Moore")
                    && disque.getCompound("cuffs").toString().contains("Menottes de Moore"),
                    "la pile renommée est écrite telle quelle : " + disque.getCompound("cuffs"));

            // Départ : le compte est figé ; 2 h hors ligne ; retour (vraie connexion, le playerdata est relu).
            joueur.quitter();
            HORLOGE.addAndGet(120 * MINUTE);
            retour = JoueurDeTest.rejoindre(helper.getLevel(), nom, helper.absoluteVec(new Vec3(3.5, 1, 3.5)));
            ServerPlayer revenu = retour.joueur();
            helper.assertTrue(revenu.getUUID().equals(uuid), "même joueur");
            etat = Restraint.read(revenu).orElse(null);
            helper.assertTrue(etat != null && PoliceRestraints.level(revenu) == RestraintRules.Level.CUFFED,
                    "de retour : toujours menotté");
            helper.assertTrue(etat.connectedMillis() == 20 * MINUTE, "retour : 20 min, pas une de plus : "
                    + etat.connectedMillis());
            HORLOGE.addAndGet(1_000L);
            RestraintService.sample(serveur(helper), HORLOGE.get());
            helper.assertTrue(Restraint.read(revenu).orElseThrow().connectedMillis() <= 20 * MINUTE + 2_000L,
                    "une seconde en ligne : 20 min et une seconde : " + Restraint.read(revenu).orElseThrow().connectedMillis());

            passer(helper, 9);
            helper.assertTrue(Restraint.isCuffed(revenu), "29 min connectées : toujours menotté");
            passer(helper, 1);
            helper.assertTrue(!Restraint.isCuffed(revenu), "30 min connectées : libéré");
            List<ItemEntity> sol = MenottesGameTests.auSol(helper);
            helper.assertTrue(sol.size() == 1 && sol.get(0).getItem().getHoverName().getString().equals("Menottes de Moore"),
                    "les menottes sont au sol, à ses pieds : " + sol.size());
            helper.assertTrue(MenottesGameTests.lignes(helper, PoliceAction.UNCUFF_TIMEOUT, revenu).size() == 1,
                    "une ligne UNCUFF_TIMEOUT");
        } catch (IOException e) {
            throw new IllegalStateException(e);
        } finally {
            RestraintService.useClock(null);
            if (retour != null && retour.connecte()) {
                retour.quitter();
            }
            s.ranger();
        }
        helper.succeed();
    }

    /** Se déconnecter menotté ne libère pas : trois départs d'une heure, le compte n'a presque pas bougé. */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 400)
    public static void seDeconnecterMenotteNeLiberePas(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        JoueurDeTest present = null;
        try {
            HORLOGE.set(DEPART);
            RestraintService.useClock(HORLOGE::get);
            JoueurDeTest actuel = menotter(helper, s, "mt_deco", 3.5, 3.5, new ItemStack(PoliceRegistry.HANDCUFFS.get()));
            String nom = actuel.joueur().getGameProfile().getName();
            passer(helper, 5);
            ServerPlayer courant = actuel.joueur();
            for (int i = 0; i < 3; i++) {
                actuel.quitter();
                HORLOGE.addAndGet(60 * MINUTE);
                present = JoueurDeTest.rejoindre(helper.getLevel(), nom, helper.absoluteVec(new Vec3(3.5, 1, 3.5)));
                actuel = present;
                courant = present.joueur();
                helper.assertTrue(Restraint.isCuffed(courant), "retour " + (i + 1) + " : toujours menotté");
                HORLOGE.addAndGet(1_000L);
                RestraintService.sample(serveur(helper), HORLOGE.get());
            }
            long compte = Restraint.read(courant).orElseThrow().connectedMillis();
            helper.assertTrue(compte >= 5 * MINUTE && compte <= 5 * MINUTE + 4_000L,
                    "5 min connectées et trois secondes de retour, pas trois heures : " + compte);
            helper.assertTrue(MenottesGameTests.lignes(helper, PoliceAction.UNCUFF_TIMEOUT, courant).isEmpty(),
                    "aucune libération au délai");
        } finally {
            RestraintService.useClock(null);
            if (present != null && present.connecte()) {
                present.quitter();
            }
            s.ranger();
        }
        helper.succeed();
    }

    /** Chaque cause d'ouverture laisse sa ligne au journal ET au casier de la personne : clé, lutte, délai, mort, équipe. */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 300)
    public static void chaqueLiberationLaisseSaLigne(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            HORLOGE.set(DEPART);
            RestraintService.useClock(HORLOGE::get);
            JoueurDeTest gardien = s.joueur("mt_l_g", RoleBook.POLICE_ROLE_ID, new Vec3(1.5, 1, 1.5));
            ServerPlayer cle = menotter(helper, s, "mt_l_cle", 3.5, 2.5, new ItemStack(PoliceRegistry.HANDCUFFS.get())).joueur();
            ServerPlayer lutte = menotter(helper, s, "mt_l_lu", 3.5, 4.5, new ItemStack(PoliceRegistry.HANDCUFFS.get())).joueur();
            ServerPlayer delai = menotter(helper, s, "mt_l_de", 5.5, 2.5, new ItemStack(PoliceRegistry.HANDCUFFS.get())).joueur();
            ServerPlayer mort = menotter(helper, s, "mt_l_mo", 5.5, 4.5, new ItemStack(PoliceRegistry.HANDCUFFS.get())).joueur();
            ServerPlayer equipe = menotter(helper, s, "mt_l_eq", 6.5, 6.5, new ItemStack(PoliceRegistry.HANDCUFFS.get())).joueur();
            helper.assertTrue(RestraintService.release(cle, RestraintService.Reason.KEY, gardien.joueur()), "clé");
            RestraintService.onDeath(new net.minecraftforge.event.entity.living.LivingDeathEvent(mort,
                    mort.damageSources().generic()));
            helper.getLevel().getServer().getCommands().performPrefixedCommand(
                    gardien.joueur().createCommandSourceStack().withPermission(2),
                    "police release " + equipe.getGameProfile().getName());
            // Les autres comptent leurs minutes : la lutte (tirage heureux) se joue au premier échantillon, le délai au trentième.
            RestraintService.useRoll(() -> 0.0);
            RestraintService.struggle(lutte, true);
            RestraintService.sample(serveur(helper), HORLOGE.addAndGet(MINUTE));
            helper.assertTrue(!Restraint.isCuffed(lutte), "lutte");
            RestraintService.useRoll(() -> 99.9);
            passer(helper, 29);
            helper.assertTrue(!Restraint.isCuffed(delai), "délai");
            Object[][] attendus = {{cle, PoliceAction.UNCUFF_KEY}, {lutte, PoliceAction.UNCUFF_STRUGGLE},
                    {delai, PoliceAction.UNCUFF_TIMEOUT}, {mort, PoliceAction.UNCUFF_DEATH},
                    {equipe, PoliceAction.UNCUFF_STAFF}};
            for (Object[] ligne : attendus) {
                ServerPlayer p = (ServerPlayer) ligne[0];
                PoliceAction action = (PoliceAction) ligne[1];
                helper.assertTrue(!Restraint.isCuffed(p), action + " : libéré");
                helper.assertTrue(MenottesGameTests.lignes(helper, action, p).size() == 1, action + " : une ligne au journal");
                helper.assertTrue(MenottesGameTests.casier(helper, p, action).size() == 1, action + " : une ligne au casier");
            }
            helper.assertTrue(MenottesGameTests.auSol(helper).size() == 4,
                    "les menottes de quatre libérés tombent au sol (la cinquième est à la clé) : "
                            + MenottesGameTests.auSol(helper).size());
        } finally {
            RestraintService.useClock(null);
            RestraintService.useRoll(null);
            s.ranger();
        }
        helper.succeed();
    }

}
