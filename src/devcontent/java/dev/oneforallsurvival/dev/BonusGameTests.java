package dev.oneforallsurvival.dev;

import dev.oneforallsurvival.hospital.lying.LyingService;
import dev.oneforallsurvival.hospital.power.CabinetBlockEntity;
import java.util.concurrent.atomic.AtomicBoolean;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * Le moniteur et l'unité de tête de lit (lot M6, tâche 3) : alimentés près d'un lit occupé, ils doublent le repos, sans
 * s'ajouter l'un à l'autre ; une coupure retire le bonus sans interrompre le repos ; hors de portée ils ne font rien ; ils
 * ne consomment qu'avec un patient.
 */
@GameTestHolder("oneforallsurvival")
@PrefixGameTestTemplate(false)
public final class BonusGameTests {

    static final String DOUBLE = "hopital_bonus_double";
    static final String DEUX = "hopital_bonus_deux";
    static final String COUPE = "hopital_bonus_coupe";
    static final String LOIN = "hopital_bonus_loin";
    static final String CHARGE = "hopital_bonus_charge";

    private BonusGameTests() {}

    @AfterBatch(batch = DOUBLE)
    public static void a(ServerLevel l) {
        SalleOutils.ranger(l);
    }

    @AfterBatch(batch = DEUX)
    public static void b(ServerLevel l) {
        SalleOutils.ranger(l);
    }

    @AfterBatch(batch = COUPE)
    public static void c(ServerLevel l) {
        SalleOutils.ranger(l);
    }

    @AfterBatch(batch = LOIN)
    public static void d(ServerLevel l) {
        SalleOutils.ranger(l);
    }

    @AfterBatch(batch = CHARGE)
    public static void e(ServerLevel l) {
        SalleOutils.ranger(l);
    }

    /** Un patient blessé, couché, période réglée à 10 s. */
    private static ServerPlayer patient(GameTestHelper helper, SoinsGameTests.Scene s, String nom) {
        SalleOutils.regler("bedHealSeconds", 10);
        JoueurDeTest j = SalleOutils.joueur(helper, s, nom, 3.5, 5.5);
        SalleOutils.blesser(j.joueur(), 1f);
        SalleOutils.coucher(helper, j);
        return j.joueur();
    }

    /** Deux fois plus vite : un point en 100 tics au lieu de 200 ; l'icône et un mot le disent. */
    @GameTest(template = "test/plancher", batch = DOUBLE, timeoutTicks = 400)
    public static void unMoniteurAlimenteDoubleLeRepos(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        SalleOutils.salle(helper, new AtomicBoolean());
        helper.setBlock(SalleOutils.MONITEUR, SalleOutils.moniteur());
        helper.startSequence()
                .thenIdle(45)
                .thenExecute(() -> {
                    ServerPlayer p = patient(helper, s, "bo_double");
                    helper.startSequence()
                            .thenIdle(90)
                            .thenExecute(() -> {
                                SalleOutils.toutesLesParties(helper, p, 1f, "avant 100 tics");
                                helper.assertTrue(SalleOutils.surveille(p), "sous surveillance");
                            })
                            .thenIdle(20)
                            .thenExecute(() -> SalleOutils.toutesLesParties(helper, p, 2f, "après 110 tics"))
                            .thenSucceed();
                });
    }

    /** Moniteur et unité ensemble : toujours deux fois, pas quatre. */
    @GameTest(template = "test/plancher", batch = DEUX, timeoutTicks = 500)
    public static void uneUniteDeTeteDeLitAussiEtPasLesDeux(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        SalleOutils.salle(helper, new AtomicBoolean());
        helper.setBlock(SalleOutils.MONITEUR, SalleOutils.tete());
        helper.startSequence()
                .thenIdle(45)
                .thenExecute(() -> {
                    ServerPlayer p = patient(helper, s, "bo_deux");
                    helper.startSequence()
                            .thenIdle(110)
                            .thenExecute(() -> {
                                SalleOutils.toutesLesParties(helper, p, 2f, "l'unité seule double");
                                helper.setBlock(SalleOutils.LIT.east().north(), SalleOutils.moniteur());
                            })
                            .thenIdle(40)
                            .thenExecute(() -> SalleOutils.toutesLesParties(helper, p, 2f, "150 tics : pas quatre fois"))
                            .thenIdle(60)
                            .thenExecute(() -> SalleOutils.toutesLesParties(helper, p, 3f, "210 tics : deux fois"))
                            .thenSucceed();
                });
    }

    /** Le courant coupé : le bonus s'en va, le repos continue au rythme ordinaire ; le courant revenu, il revient. */
    @GameTest(template = "test/plancher", batch = COUPE, timeoutTicks = 600)
    public static void uneCoupureRetireLeBonusPasLeRepos(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        AtomicBoolean coupe = new AtomicBoolean();
        SalleOutils.salle(helper, coupe);
        helper.setBlock(SalleOutils.MONITEUR, SalleOutils.moniteur());
        helper.startSequence()
                .thenIdle(45)
                .thenExecute(() -> {
                    ServerPlayer p = patient(helper, s, "bo_coupe");
                    helper.startSequence()
                            .thenIdle(10)
                            .thenExecute(() -> coupe.set(true))
                            .thenIdle(30)
                            .thenExecute(() -> {
                                helper.assertTrue(!SalleOutils.surveille(p), "plus de surveillance sans courant");
                                helper.assertTrue(LyingService.isLying(p), "le repos continue");
                            })
                            // 10 tics doubles (20) puis le rythme ordinaire : le point tombe vers 190 tics.
                            .thenIdle(110)
                            .thenExecute(() -> SalleOutils.toutesLesParties(helper, p, 1f, "150 tics : rien encore"))
                            .thenIdle(60)
                            .thenExecute(() -> {
                                SalleOutils.toutesLesParties(helper, p, 2f, "210 tics : le repos a continué");
                                coupe.set(false);
                            })
                            .thenIdle(10)
                            .thenExecute(() -> helper.assertTrue(SalleOutils.surveille(p), "le courant revenu"))
                            .thenSucceed();
                });
    }

    /** À plus de deux blocs du lit : rien. */
    @GameTest(template = "test/plancher", batch = LOIN, timeoutTicks = 500)
    public static void unMoniteurHorsRayonNeFaitRien(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        SalleOutils.salle(helper, new AtomicBoolean());
        helper.setBlock(SalleOutils.HORS_PORTEE, SalleOutils.moniteur());
        helper.startSequence()
                .thenIdle(45)
                .thenExecute(() -> {
                    ServerPlayer p = patient(helper, s, "bo_loin");
                    helper.startSequence()
                            .thenIdle(150)
                            .thenExecute(() -> {
                                SalleOutils.toutesLesParties(helper, p, 1f, "trois blocs : pas de bonus");
                                helper.assertTrue(!SalleOutils.surveille(p), "pas sous surveillance");
                            })
                            .thenSucceed();
                });
    }

    /** Le coffret ne fournit au moniteur que pendant qu'un patient est là. */
    @GameTest(template = "test/plancher", batch = CHARGE, timeoutTicks = 500)
    public static void lesMoniteursNeConsommentQuAvecUnPatient(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        CabinetBlockEntity coffret = StationsGameTests.poserCoffret(helper, SalleOutils.COFFRET, true);
        SalleOutils.brancher();
        helper.setBlock(SalleOutils.LIT, SalleOutils.lit());
        helper.setBlock(SalleOutils.MONITEUR, SalleOutils.moniteur());
        SalleOutils.regler("monitorLoad", 50);
        int[] avant = new int[1];
        int[] vide = new int[1];
        helper.startSequence()
                .thenIdle(45)
                .thenExecute(() -> {
                    coffret.energy().receiveEnergy(1_000_000, false);
                    avant[0] = coffret.energy().getEnergyStored();
                })
                .thenIdle(50)
                .thenExecute(() -> {
                    vide[0] = avant[0] - coffret.energy().getEnergyStored();
                    patient(helper, s, "bo_charge");
                    avant[0] = coffret.energy().getEnergyStored();
                })
                .thenIdle(50)
                .thenExecute(() -> {
                    int occupe = avant[0] - coffret.energy().getEnergyStored();
                    helper.assertTrue(occupe - vide[0] >= 2000, "le patient fait consommer : " + occupe
                            + " contre " + vide[0] + " à vide");
                })
                .thenSucceed();
    }
}
