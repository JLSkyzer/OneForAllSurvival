package dev.oneforallsurvival.dev;

import dev.oneforallsurvival.bench.BenchNetwork;
import dev.oneforallsurvival.police.PoliceRegistry;
import dev.oneforallsurvival.police.Restraint;
import dev.oneforallsurvival.police.RestraintService;
import dev.oneforallsurvival.police.RestraintService.Outcome;
import dev.oneforallsurvival.police.RestraintStatePacket;
import dev.oneforallsurvival.police.StrugglePacket;
import dev.oneforallsurvival.role.RoleBook;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.network.simple.SimpleChannel;

/**
 * Le réseau de la contrainte (lot P1, tâche 5), côté serveur et sur les octets réellement envoyés : le protocole « 20 »,
 * l'état que le client apprend à la pose, à l'ouverture et à la reconnexion, la touche « se débattre » venue par son paquet
 * et relâchée quand le client se tait. Ce que le client en fait se voit dans un vrai client.
 */
@GameTestHolder("oneforallsurvival")
@PrefixGameTestTemplate(false)
public final class PoliceReseauGameTests {

    private static final String LOT = "police_reseau";

    private PoliceReseauGameTests() {}

    @AfterBatch(batch = LOT)
    public static void apres(ServerLevel level) {
        RestraintService.useRoll(null);
        RestraintService.useClock(null);
        RestraintService.reset();
        SoinsGameTests.apres(level);
    }

    /** Menotte la cible (étourdie le temps du geste) par un policier neuf. */
    private static JoueurDeTest menotte(GameTestHelper helper, SoinsGameTests.Scene s, String nom, JoueurDeTest cible) {
        JoueurDeTest police = s.joueur(nom, RoleBook.POLICE_ROLE_ID, new Vec3(2.5, 1, 2.5));
        helper.assertTrue(MenottesGameTests.menotterUnEtourdi(police.joueur(), cible.joueur(),
                new ItemStack(PoliceRegistry.HANDCUFFS.get())) == Outcome.DONE, "départ : menotté");
        return police;
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void unClientEn19EstRefuse(GameTestHelper helper) {
        try {
            Field champ = SimpleChannel.class.getDeclaredField("instance");
            champ.setAccessible(true);
            Object instance = champ.get(BenchNetwork.CHANNEL);
            Method client = instance.getClass().getDeclaredMethod("tryClientVersionOnServer", String.class);
            Method serveur = instance.getClass().getDeclaredMethod("tryServerVersionOnClient", String.class);
            client.setAccessible(true);
            serveur.setAccessible(true);
            helper.assertTrue(!(Boolean) client.invoke(instance, "19") && !(Boolean) serveur.invoke(instance, "19"),
                    "le protocole « 19 » doit être refusé");
            helper.assertTrue((Boolean) client.invoke(instance, "23") && (Boolean) serveur.invoke(instance, "23"),
                    "le protocole « 23 » est accepté");
        } catch (ReflectiveOperationException ex) {
            helper.fail("canal du mod illisible : " + ex);
        }
        helper.succeed();
    }

    /** La pose et l'ouverture partent au menotté, et à lui seul ; une reconnexion menotté le redit. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void leClientApprendLesMenottesEtLeurOuverture(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        JoueurDeTest retour = null;
        try {
            JoueurDeTest cible = s.joueur("rs_etat", RoleBook.DEFAULT_ROLE_ID, new Vec3(3.5, 1, 2.5));
            JoueurDeTest temoin = s.joueur("rs_temoin", RoleBook.DEFAULT_ROLE_ID, new Vec3(5.5, 1, 5.5));
            helper.assertTrue(cible.contraintesRecues().isEmpty(), "un joueur libre ne reçoit rien à la connexion");
            JoueurDeTest police = menotte(helper, s, "rs_pol", cible);
            List<RestraintStatePacket> recus = cible.contraintesRecues();
            helper.assertTrue(recus.size() == 1 && recus.get(0).cuffed() && recus.get(0).connectedMillis() == 0L
                    && recus.get(0).escortedBy().isEmpty(), "à la pose : menotté : " + recus);
            helper.assertTrue(police.contraintesRecues().isEmpty() && temoin.contraintesRecues().isEmpty(),
                    "ni le policier ni un témoin ne reçoivent l'état");

            helper.assertTrue(RestraintService.release(cible.joueur(), RestraintService.Reason.STAFF, null), "ouvertes");
            recus = cible.contraintesRecues();
            helper.assertTrue(recus.size() == 1 && !recus.get(0).cuffed(), "à l'ouverture : libre : " + recus);

            helper.assertTrue(MenottesGameTests.menotterUnEtourdi(police.joueur(), cible.joueur(),
                    new ItemStack(PoliceRegistry.HANDCUFFS.get())) == Outcome.DONE, "de nouveau menotté");
            String nom = cible.joueur().getGameProfile().getName();
            cible.quitter();
            retour = JoueurDeTest.rejoindre(helper.getLevel(), nom, helper.absoluteVec(new Vec3(3.5, 1, 2.5)));
            recus = retour.contraintesRecues();
            helper.assertTrue(recus.size() == 1 && recus.get(0).cuffed(), "à la reconnexion : menotté : " + recus);
            helper.assertTrue(RestraintService.release(retour.joueur(), RestraintService.Reason.STAFF, null), "rangé");
        } finally {
            if (retour != null && retour.connecte()) {
                retour.quitter();
            }
            s.ranger();
        }
        helper.succeed();
    }

    /** La touche entre par le paquet du client ; celle d'un joueur libre est ignorée ; le relâchement l'arrête. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void laToucheVientParLePaquet(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            JoueurDeTest cible = s.joueur("rs_touche", RoleBook.DEFAULT_ROLE_ID, new Vec3(3.5, 1, 2.5));
            JoueurDeTest libre = s.joueur("rs_libre", RoleBook.DEFAULT_ROLE_ID, new Vec3(5.5, 1, 5.5));
            menotte(helper, s, "rs_pol2", cible);
            libre.envoyer(new StrugglePacket(true));
            helper.assertTrue(!RestraintService.isStruggling(libre.joueur()), "un joueur libre ne se débat pas");
            cible.envoyer(new StrugglePacket(true));
            helper.assertTrue(RestraintService.isStruggling(cible.joueur()), "touche maintenue : il se débat");
            cible.envoyer(new StrugglePacket(false));
            helper.assertTrue(!RestraintService.isStruggling(cible.joueur()), "relâchée : il ne se débat plus");
        } finally {
            s.ranger();
        }
        helper.succeed();
    }

    /** Un client qui se tait 2 s ne se débat plus ; redite, la touche compte de nouveau. */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 200)
    public static void sansNouvelleDeuxSecondesLaToucheEstRelachee(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        JoueurDeTest cible = s.joueur("rs_muet", RoleBook.DEFAULT_ROLE_ID, new Vec3(3.5, 1, 2.5));
        menotte(helper, s, "rs_pol3", cible);
        ServerPlayer p = cible.joueur();
        // Le tirage reste trop haut pendant l'attente : le tic du serveur échantillonne lui aussi.
        RestraintService.useRoll(() -> 99.9);
        cible.envoyer(new StrugglePacket(true));
        helper.startSequence()
                .thenIdle(RestraintService.STRUGGLE_TIMEOUT_TICKS - 5)
                .thenExecute(() -> helper.assertTrue(RestraintService.isStruggling(p), "avant 2 s : encore tenue"))
                .thenIdle(10)
                .thenExecute(() -> {
                    helper.assertTrue(!RestraintService.isStruggling(p), "après 2 s de silence : relâchée");
                    RestraintService.useRoll(() -> 0.0);
                    RestraintService.sample(helper.getLevel().getServer(), System.currentTimeMillis());
                    helper.assertTrue(Restraint.isCuffed(p), "même avec un tirage heureux : toujours menotté");
                    cible.envoyer(new StrugglePacket(true));
                    RestraintService.sample(helper.getLevel().getServer(), System.currentTimeMillis());
                    helper.assertTrue(!Restraint.isCuffed(p), "touche redite et tirage heureux : libéré");
                    RestraintService.useRoll(null);
                    s.ranger();
                })
                .thenSucceed();
    }
}
