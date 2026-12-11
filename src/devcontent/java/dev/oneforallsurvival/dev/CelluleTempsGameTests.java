package dev.oneforallsurvival.dev;

import dev.oneforallsurvival.medical.DownedState;
import dev.oneforallsurvival.medical.MedicalEffects;
import dev.oneforallsurvival.medical.MedicalRegistry;
import dev.oneforallsurvival.police.PoliceRestraints;
import dev.oneforallsurvival.police.Restraint;
import dev.oneforallsurvival.police.RestraintService;
import dev.oneforallsurvival.police.cell.CellDoorBlock;
import dev.oneforallsurvival.police.cell.CellService;
import dev.oneforallsurvival.police.cell.CellService.Outcome;
import dev.oneforallsurvival.police.cell.Detention;
import dev.oneforallsurvival.role.RoleBook;
import dev.oneforallsurvival.role.RoleSavedData;
import java.io.IOException;
import java.util.concurrent.atomic.AtomicLong;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * La peine en temps <b>connecté</b> (lot P2, tâche 6) : figée à la déconnexion, relue du disque, et jamais sans fin. La
 * salle et les gestes sont ceux de {@link CelluleGameTests} ; l'horloge des échantillons est injectée.
 */
@GameTestHolder("oneforallsurvival")
@PrefixGameTestTemplate(false)
public final class CelluleTempsGameTests {

    private static final String LOT = "police_cellule_temps";
    private static final long MINUTE = 60_000L;
    private static final long DEPART = 9_000_000_000_000L;
    private static final AtomicLong HORLOGE = new AtomicLong(DEPART);

    private CelluleTempsGameTests() {}

    @AfterBatch(batch = LOT)
    public static void apres(ServerLevel level) {
        CelluleGameTests.rendre(level);
    }

    private record Scene(SoinsGameTests.Scene s, JoueurDeTest police, JoueurDeTest detenu) {}

    /** La salle, le détenu menotté et incarcéré pour {@code minutes}. */
    private static Scene incarcere(GameTestHelper helper, int minutes) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        JoueurDeTest police = CelluleGameTests.officier(s, "ct_pol", 2.5);
        JoueurDeTest detenu = CelluleGameTests.citoyen(s, "ct_det", 2.5, 2, 2.5);
        PorteCelluleGameTests.salle(helper);
        CellService.useClock(HORLOGE::get);
        RestraintService.useClock(HORLOGE::get);
        CelluleGameTests.menotter(helper, police, detenu);
        Outcome r = CelluleGameTests.incarcerer(helper, police, detenu, minutes);
        helper.assertTrue(r == Outcome.DONE, "départ : incarcéré : " + r);
        return new Scene(s, police, detenu);
    }

    private static void passer(GameTestHelper helper, long millis) {
        CelluleGameTests.passer(helper, HORLOGE, millis);
    }

    private static void finir(Scene c, JoueurDeTest retour) {
        if (retour != null && retour.connecte()) {
            CellService.release(retour.joueur(), CellService.CellRelease.STAFF, null);
            RestraintService.release(retour.joueur(), RestraintService.Reason.STAFF, null);
            retour.quitter();
        }
        if (c.detenu().connecte()) {
            CellService.release(c.detenu().joueur(), CellService.CellRelease.STAFF, null);
            RestraintService.release(c.detenu().joueur(), RestraintService.Reason.STAFF, null);
        }
        CellService.useClock(null);
        RestraintService.useClock(null);
        c.s().ranger();
    }

    private static long purge(ServerPlayer p) {
        return Detention.read(p).orElseThrow().servedMillis();
    }

    private static CompoundTag surLeDisque(MinecraftServer serveur, ServerPlayer p) throws IOException {
        SauvegardeDEssai.automatique(serveur);
        CompoundTag fichier = NbtIo.readCompressed(SauvegardeDEssai.fichierDuJoueur(serveur, p.getUUID()).toFile());
        return fichier.getCompound("ForgeData").getCompound("PlayerPersisted").getCompound(Detention.KEY);
    }

    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 400)
    public static void laPeineSeFigeALaDeconnexion(GameTestHelper helper) {
        Scene c = incarcere(helper, 10);
        JoueurDeTest retour = null;
        try {
            String nom = c.detenu().joueur().getGameProfile().getName();
            passer(helper, 3 * MINUTE);
            helper.assertTrue(purge(c.detenu().joueur()) == 3 * MINUTE, "3 min : " + purge(c.detenu().joueur()));
            c.detenu().quitter();
            HORLOGE.addAndGet(120 * MINUTE);
            CellService.sample(helper.getLevel().getServer(), HORLOGE.get());
            retour = JoueurDeTest.rejoindre(helper.getLevel(), nom, helper.absoluteVec(new Vec3(2.5, 2, 2.5)));
            ServerPlayer revenu = retour.joueur();
            helper.assertTrue(CellService.isJailed(revenu) && purge(revenu) == 3 * MINUTE,
                    "de retour : 3 min, pas une de plus");
            passer(helper, 1_000L);
            helper.assertTrue(purge(revenu) == 3 * MINUTE + 1_000L, "une seconde en ligne : " + purge(revenu));
            passer(helper, 7 * MINUTE);
            helper.assertTrue(!CellService.isJailed(revenu), "10 min connectées : libre");
            helper.assertTrue(!CelluleGameTests.porteVerrouillee(helper), "porte déverrouillée");
        } finally {
            finir(c, retour);
        }
        helper.succeed();
    }

    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 400)
    public static void elleSurvitALaRelecture(GameTestHelper helper) {
        Scene c = incarcere(helper, 10);
        JoueurDeTest retour = null;
        try {
            ServerPlayer p = c.detenu().joueur();
            String nom = p.getGameProfile().getName();
            passer(helper, 4 * MINUTE);
            Detention avant = Detention.read(p).orElseThrow();
            CompoundTag disque = surLeDisque(helper.getLevel().getServer(), p);
            helper.assertTrue(disque.getLong("served") == 4 * MINUTE && disque.getLong("duration") == 10 * MINUTE
                    && disque.getLongArray("inside").length == 8, "sur le disque : " + disque);
            c.detenu().quitter();
            retour = JoueurDeTest.rejoindre(helper.getLevel(), nom, helper.absoluteVec(new Vec3(2.5, 2, 2.5)));
            Detention apres = Detention.read(retour.joueur()).orElse(null);
            helper.assertTrue(avant.equals(apres), "relue telle quelle : " + apres);
        } catch (IOException ex) {
            helper.fail("playerdata illisible : " + ex);
        } finally {
            finir(c, retour);
        }
        helper.succeed();
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void aucuneSituationNeLaisseUnDetenuSansFin(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        // Le policier parti et sans rôle, une paroi retirée par l'équipe : la peine se purge.
        Scene c = incarcere(helper, 2);
        try {
            ServerPlayer p = c.detenu().joueur();
            RoleSavedData.get(level.getServer()).book().assign(c.police().uuid(), RoleBook.DEFAULT_ROLE_ID);
            c.police().quitter();
            helper.setBlock(new BlockPos(4, 2, 2), Blocks.AIR);
            passer(helper, 2 * MINUTE);
            helper.assertTrue(!CellService.isJailed(p) && !CelluleGameTests.porteVerrouillee(helper),
                    "policier parti : peine purgée, porte rendue");
        } finally {
            finir(c, null);
        }
        // La porte détruite.
        c = incarcere(helper, 30);
        try {
            ServerPlayer p = c.detenu().joueur();
            level.destroyBlock(helper.absolutePos(CelluleGameTests.DOOR), false);
            passer(helper, 1_000L);
            helper.assertTrue(!CellService.isJailed(p), "porte détruite : la détention tombe");
        } finally {
            finir(c, null);
        }
        // La porte déverrouillée par la police : sortir est une libération.
        c = incarcere(helper, 30);
        try {
            ServerPlayer p = c.detenu().joueur();
            ((CellDoorBlock) level.getBlockState(helper.absolutePos(CelluleGameTests.DOOR)).getBlock())
                    .setLocked(level, helper.absolutePos(CelluleGameTests.DOOR), false);
            c.detenu().messagesRecus();
            CelluleGameTests.placer(helper, c.detenu(), 6.5, 1, 2.5);
            passer(helper, 1_000L);
            passer(helper, 6_000L);
            helper.assertTrue(!CellService.isJailed(p) && c.detenu().messagesRecus()
                    .contains("message.oneforallsurvival.cell.end_you.police"), "sorti porte ouverte : libéré");
        } finally {
            finir(c, null);
        }
        // À terre : la peine continue de courir, même emporté dehors ; la police ne le libère pas ; la mort la lève.
        c = incarcere(helper, 30);
        try {
            ServerPlayer p = c.detenu().joueur();
            DownedState.put(p, new DownedState(6000, level.getGameTime()));
            CelluleGameTests.placer(helper, c.detenu(), 6.5, 1, 2.5);
            passer(helper, 1_000L);
            passer(helper, MINUTE);
            helper.assertTrue(CellService.isJailed(p) && purge(p) >= MINUTE, "à terre : toujours détenu, temps compté");
            Outcome r = CellService.freeByPolice(c.police().joueur(), p,
                    helper.absolutePos(CelluleGameTests.DOOR));
            helper.assertTrue(r == Outcome.NOT_ALLOWED, "aucun geste de police sur un joueur à terre : " + r);
            DownedState.clear(p);
            MedicalEffects.remove(p, MedicalRegistry.DOWNED.get());
            p.setForcedPose(null);
            CelluleGameTests.placer(helper, c.detenu(), 2.5, 2, 2.5);
            p.kill();
            helper.assertTrue(!CellService.isJailed(p) && !CelluleGameTests.porteVerrouillee(helper),
                    "mort : la peine finit, la porte est rendue");
        } finally {
            finir(c, null);
        }
        // La police libère depuis la porte.
        c = incarcere(helper, 30);
        try {
            ServerPlayer p = c.detenu().joueur();
            Outcome r = CellService.freeByPolice(c.police().joueur(), p,
                    helper.absolutePos(CelluleGameTests.DOOR));
            helper.assertTrue(r == Outcome.DONE && !CellService.isJailed(p) && !CelluleGameTests.porteVerrouillee(helper),
                    "libéré par la police : " + r);
        } finally {
            finir(c, null);
        }
        helper.succeed();
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void lesMenottesDUnDetenuNeSOuvrentPasAuDelai(GameTestHelper helper) {
        Scene c = incarcere(helper, 30);
        try {
            ServerPlayer p = c.detenu().joueur();
            CelluleGameTests.menotter(helper, c.police(), c.detenu());
            for (int i = 0; i < 29; i++) {
                HORLOGE.addAndGet(MINUTE);
                RestraintService.sample(helper.getLevel().getServer(), HORLOGE.get());
            }
            helper.assertTrue(Restraint.isCuffed(p) && Restraint.read(p).orElseThrow().connectedMillis() == 0L
                    && PoliceRestraints.level(p) != dev.oneforallsurvival.police.RestraintRules.Level.FREE,
                    "en cellule le délai ne court pas : " + Restraint.read(p).map(Restraint::connectedMillis));
            CellService.release(p, CellService.CellRelease.STAFF, null);
            for (int i = 0; i < 30; i++) {
                HORLOGE.addAndGet(MINUTE);
                RestraintService.sample(helper.getLevel().getServer(), HORLOGE.get());
            }
            helper.assertTrue(!Restraint.isCuffed(p), "sorti de cellule, le délai court de nouveau");
        } finally {
            finir(c, null);
        }
        helper.succeed();
    }
}
