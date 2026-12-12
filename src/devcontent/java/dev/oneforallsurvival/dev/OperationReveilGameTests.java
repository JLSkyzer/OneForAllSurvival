package dev.oneforallsurvival.dev;

import dev.oneforallsurvival.hospital.lying.LyingService;
import dev.oneforallsurvival.hospital.power.CabinetBlockEntity;
import dev.oneforallsurvival.hospital.surgery.OperationPackets;
import dev.oneforallsurvival.hospital.surgery.OperationService;
import dev.oneforallsurvival.medical.MedicalRegistry;
import dev.oneforallsurvival.medical.StethoscopeService;
import dev.oneforallsurvival.medical.WoundKind;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * Ce qui suspend, arrête et réveille (lot M5, tâche 9) : la coupure de courant, le médecin qui s'en va, le patient qui
 * se déconnecte, la table cassée, la proposition sans réponse. Les délais du serveur sont raccourcis par
 * {@link OperationService#useTimeouts}.
 */
@GameTestHolder("oneforallsurvival")
@PrefixGameTestTemplate(false)
public final class OperationReveilGameTests {

    static final String LOT_COUPURE = "hopital_operation_coupure";
    static final String LOT_LONGUE = "hopital_operation_longue";
    static final String LOT_DEPART = "hopital_operation_depart";
    static final String LOT_RETOUR = "hopital_operation_retour";
    static final String LOT_DECO = "hopital_operation_deco";
    static final String LOT_TABLE = "hopital_operation_table";
    static final String LOT_OFFRE = "hopital_operation_offre";
    static final String LOT_STETHO = "hopital_operation_stetho";

    private static final Vec3 LOIN = new Vec3(2.5, 1, 40.5);

    private OperationReveilGameTests() {}

    @AfterBatch(batch = LOT_COUPURE)
    public static void apresCoupure(ServerLevel level) {
        OperationGameTests.ranger(level);
    }

    @AfterBatch(batch = LOT_LONGUE)
    public static void apresLongue(ServerLevel level) {
        OperationGameTests.ranger(level);
    }

    @AfterBatch(batch = LOT_DEPART)
    public static void apresDepart(ServerLevel level) {
        OperationGameTests.ranger(level);
    }

    @AfterBatch(batch = LOT_RETOUR)
    public static void apresRetour(ServerLevel level) {
        OperationGameTests.ranger(level);
    }

    @AfterBatch(batch = LOT_DECO)
    public static void apresDeco(ServerLevel level) {
        OperationGameTests.ranger(level);
    }

    @AfterBatch(batch = LOT_TABLE)
    public static void apresTable(ServerLevel level) {
        OperationGameTests.ranger(level);
    }

    @AfterBatch(batch = LOT_OFFRE)
    public static void apresOffre(ServerLevel level) {
        OperationGameTests.ranger(level);
    }

    @AfterBatch(batch = LOT_STETHO)
    public static void apresStetho(ServerLevel level) {
        OperationGameTests.ranger(level);
    }

    private static boolean reveille(JoueurDeTest pat) {
        return !LyingService.isAnaesthetised(pat.joueur()) && !LyingService.isLying(pat.joueur())
                && !OperationService.isPatient(pat.uuid());
    }

    private static boolean endormi(JoueurDeTest pat) {
        return LyingService.isAnaesthetised(pat.joueur()) && LyingService.isLying(pat.joueur())
                && OperationService.isPatient(pat.uuid());
    }

    private static void eloigner(GameTestHelper helper, JoueurDeTest j, Vec3 relatif) {
        Vec3 p = helper.absoluteVec(relatif);
        j.joueur().teleportTo(p.x, p.y, p.z);
    }

    @GameTest(template = "test/plancher", batch = LOT_COUPURE, timeoutTicks = 200)
    public static void uneCoupureSuspendEtReprend(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        OperationGameTests.types();
        CabinetBlockEntity coffret = OperationGameTests.salle(helper);
        JoueurDeTest med = OperationGameTests.medecin(s, "Chir", OperationGameTests.MEDECIN);
        JoueurDeTest pat = OperationGameTests.patient(s, "Opere");
        helper.startSequence().thenExecuteAfter(5, () -> {
            OperationGameTests.salleEnMarche(helper, coffret);
            OperationGameTests.hemorragie(pat.joueur());
            OperationGameTests.commencer(helper, med, pat);
            med.fichesOperationRecues();
            coffret.drainEnergy(Integer.MAX_VALUE);
        }).thenExecuteAfter(30, () -> {
            helper.assertTrue(endormi(pat), "une coupure ne réveille pas tout de suite");
            List<OperationPackets.State> fiches = med.fichesOperationRecues();
            helper.assertTrue(!fiches.isEmpty() && fiches.get(fiches.size() - 1).suspended(), "suspendue : " + fiches);
            OperationGameTests.manier(helper, med, OperationGameTests.instrument());
            helper.assertTrue(OperationService.stepsDone(pat.uuid()) == 0, "aucun geste ne compte sans courant");
            for (int i = 0; i < 40; i++) {
                coffret.energy().receiveEnergy(200, false);
            }
        }).thenExecuteAfter(30, () -> {
            List<OperationPackets.State> fiches = med.fichesOperationRecues();
            helper.assertTrue(!fiches.isEmpty() && !fiches.get(fiches.size() - 1).suspended(), "reprise : " + fiches);
            OperationGameTests.manier(helper, med, OperationGameTests.instrument());
            helper.assertTrue(OperationService.stepsDone(pat.uuid()) == 1, "l'opération reprend où elle était");
        }).thenSucceed();
    }

    /** Un fil qui se vide par à-coups ou une source trop faible : un seul message, l'opération reste suspendue. */
    @GameTest(template = "test/plancher", batch = LOT_COUPURE, timeoutTicks = 200)
    public static void uneAlimentationQuiTremblePrevientUneSeuleFois(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        OperationGameTests.types();
        CabinetBlockEntity coffret = OperationGameTests.salle(helper);
        JoueurDeTest med = OperationGameTests.medecin(s, "Chir", OperationGameTests.MEDECIN);
        JoueurDeTest pat = OperationGameTests.patient(s, "Opere");
        int[] tic = {0};
        helper.startSequence().thenExecuteAfter(5, () -> {
            OperationGameTests.salleEnMarche(helper, coffret);
            OperationGameTests.hemorragie(pat.joueur());
            OperationGameTests.commencer(helper, med, pat);
            med.clesRecues();
        }).thenExecuteFor(60, () -> {
            if (tic[0]++ % 6 < 3) {
                coffret.energy().receiveEnergy(200, false);
            } else {
                coffret.drainEnergy(Integer.MAX_VALUE);
            }
        }).thenExecute(() -> {
            List<String> cles = med.clesRecues();
            long suspensions = cles.stream().filter((OperationGameTests.KEY + "suspended")::equals).count();
            long reprises = cles.stream().filter((OperationGameTests.KEY + "resumed")::equals).count();
            helper.assertTrue(suspensions == 1 && reprises == 0,
                    "suspensions " + suspensions + ", reprises " + reprises);
            helper.assertTrue(endormi(pat), "le patient dort toujours");
        }).thenSucceed();
    }

    @GameTest(template = "test/plancher", batch = LOT_LONGUE, timeoutTicks = 300)
    public static void unTropLongSansCourantReveille(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        OperationGameTests.types();
        CabinetBlockEntity coffret = OperationGameTests.salle(helper);
        JoueurDeTest med = OperationGameTests.medecin(s, "Chir", OperationGameTests.MEDECIN);
        JoueurDeTest pat = OperationGameTests.patient(s, "Opere");
        helper.startSequence().thenExecuteAfter(5, () -> {
            OperationGameTests.salleEnMarche(helper, coffret);
            OperationGameTests.hemorragie(pat.joueur());
            OperationService.useTimeouts(10_000, 60);
            OperationGameTests.commencer(helper, med, pat);
            coffret.drainEnergy(Integer.MAX_VALUE);
        }).thenExecuteAfter(40, () -> helper.assertTrue(endormi(pat), "pas avant la limite"))
                .thenExecuteAfter(60, () -> {
                    helper.assertTrue(reveille(pat), "réveillé après la limite sans courant");
                    helper.assertTrue(pat.clesRecues().contains(OperationGameTests.KEY + "abandoned.power"),
                            "il apprend pourquoi");
                    helper.assertTrue(OperationGameTests.aBlessure(pat.joueur(), WoundKind.BLEED_INTERNAL),
                            "rien n'est guéri");
                }).thenSucceed();
    }

    @GameTest(template = "test/plancher", batch = LOT_DEPART, timeoutTicks = 300)
    public static void unMedecinQuiPartReveilleLePatient(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        OperationGameTests.types();
        CabinetBlockEntity coffret = OperationGameTests.salle(helper);
        JoueurDeTest med = OperationGameTests.medecin(s, "Chir", OperationGameTests.MEDECIN);
        JoueurDeTest pat = OperationGameTests.patient(s, "Opere");
        helper.startSequence().thenExecuteAfter(5, () -> {
            OperationGameTests.salleEnMarche(helper, coffret);
            OperationGameTests.hemorragie(pat.joueur());
            OperationService.useTimeouts(60, null);
            OperationGameTests.commencer(helper, med, pat);
            eloigner(helper, med, LOIN);
        }).thenExecuteAfter(40, () -> {
            helper.assertTrue(endormi(pat), "pas avant le délai");
            // Il revient : le compte repart de zéro.
            eloigner(helper, med, OperationGameTests.MEDECIN);
        }).thenExecuteAfter(40, () -> {
            helper.assertTrue(endormi(pat), "le médecin revenu, le patient dort toujours");
            eloigner(helper, med, LOIN);
        }).thenExecuteAfter(80, () -> {
            helper.assertTrue(reveille(pat), "réveillé après le délai d'abandon");
            helper.assertTrue(pat.joueur().hasEffect(MedicalRegistry.CONVALESCENT.get()), "convalescence au réveil");
            helper.assertTrue(!OperationService.isOperating(med.uuid()), "l'opération est abandonnée");
            helper.assertTrue(med.clesRecues().contains(OperationGameTests.KEY + "abandoned.doctor"), "il l'apprend");
        }).thenSucceed();
    }

    @GameTest(template = "test/plancher", batch = LOT_RETOUR, timeoutTicks = 300)
    public static void unPatientQuiSeDeconnecteEstReveilleASonRetour(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        OperationGameTests.types();
        CabinetBlockEntity coffret = OperationGameTests.salle(helper);
        JoueurDeTest med = OperationGameTests.medecin(s, "Chir", OperationGameTests.MEDECIN);
        JoueurDeTest pat = OperationGameTests.patient(s, "Opere");
        String nom = pat.joueur().getGameProfile().getName();
        AtomicReference<JoueurDeTest> retour = new AtomicReference<>();
        helper.startSequence().thenExecuteAfter(5, () -> {
            OperationGameTests.salleEnMarche(helper, coffret);
            OperationGameTests.hemorragie(pat.joueur());
            OperationGameTests.commencer(helper, med, pat);
            med.clesRecues();
            pat.quitter();
        }).thenExecuteAfter(5, () -> {
            helper.assertTrue(!OperationService.isOperating(med.uuid()), "l'opération s'arrête");
            helper.assertTrue(med.clesRecues().contains(OperationGameTests.KEY + "abandoned.patient"), "le médecin l'apprend");
            retour.set(JoueurDeTest.rejoindre(helper.getLevel(), nom, helper.absoluteVec(OperationGameTests.PATIENT)));
        }).thenExecuteAfter(30, () -> {
            JoueurDeTest r = retour.get();
            try {
                helper.assertTrue(reveille(r), "revenu : plus endormi, plus couché");
                helper.assertTrue(r.joueur().getPersistentData().getCompound("PlayerPersisted")
                        .getBoolean(OperationService.SURGERY_KEY) == false, "la marque est retirée");
            } finally {
                r.quitter();
            }
        }).thenSucceed();
    }

    @GameTest(template = "test/plancher", batch = LOT_DECO, timeoutTicks = 200)
    public static void unServeurQuiOublieLOperationReveilleLePatient(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        OperationGameTests.types();
        CabinetBlockEntity coffret = OperationGameTests.salle(helper);
        JoueurDeTest med = OperationGameTests.medecin(s, "Chir", OperationGameTests.MEDECIN);
        JoueurDeTest pat = OperationGameTests.patient(s, "Opere");
        helper.startSequence().thenExecuteAfter(5, () -> {
            OperationGameTests.salleEnMarche(helper, coffret);
            OperationGameTests.hemorragie(pat.joueur());
            OperationGameTests.commencer(helper, med, pat);
            // L'arrêt du serveur : tout ce qui était en mémoire est perdu, le patient garde son effet et sa marque.
            OperationService.reset();
            helper.assertTrue(LyingService.isAnaesthetised(pat.joueur()), "endormi au redémarrage");
        }).thenExecuteAfter(30, () -> helper.assertTrue(!LyingService.isAnaesthetised(pat.joueur())
                && !LyingService.isLying(pat.joueur()), "le garde-fou le réveille")).thenSucceed();
    }

    @GameTest(template = "test/plancher", batch = LOT_TABLE, timeoutTicks = 200)
    public static void casserLaTableReveille(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        OperationGameTests.types();
        CabinetBlockEntity coffret = OperationGameTests.salle(helper);
        JoueurDeTest med = OperationGameTests.medecin(s, "Chir", OperationGameTests.MEDECIN);
        JoueurDeTest pat = OperationGameTests.patient(s, "Opere");
        helper.startSequence().thenExecuteAfter(5, () -> {
            OperationGameTests.salleEnMarche(helper, coffret);
            OperationGameTests.hemorragie(pat.joueur());
            OperationGameTests.commencer(helper, med, pat);
            helper.setBlock(OperationGameTests.T, Blocks.AIR);
        }).thenExecuteAfter(10, () -> {
            helper.assertTrue(reveille(pat), "table cassée : réveillé");
            helper.assertTrue(!OperationService.isOperating(med.uuid()), "opération abandonnée");
        }).thenSucceed();
    }

    @GameTest(template = "test/plancher", batch = LOT_OFFRE, timeoutTicks = 200)
    public static void uneOffreSansReponseExpire(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        OperationGameTests.types();
        CabinetBlockEntity coffret = OperationGameTests.salle(helper);
        JoueurDeTest med = OperationGameTests.medecin(s, "Chir", OperationGameTests.MEDECIN);
        JoueurDeTest pat = OperationGameTests.patient(s, "Opere");
        helper.startSequence().thenExecuteAfter(5, () -> {
            OperationGameTests.salleEnMarche(helper, coffret);
            OperationGameTests.hemorragie(pat.joueur());
            OperationGameTests.allonger(helper, pat);
            OperationService.useTimeouts(20, null);
            OperationGameTests.cliquerMachine(helper, med);
            pat.offresOperationRecues();
            med.clesRecues();
        }).thenExecuteAfter(30, () -> {
            List<OperationPackets.Offer> offres = pat.offresOperationRecues();
            helper.assertTrue(offres.size() == 1 && offres.get(0).seconds() == 0, "la proposition est retirée : " + offres);
            helper.assertTrue(med.clesRecues().contains(OperationGameTests.KEY + "expired"), "le médecin l'apprend");
            pat.envoyer(new OperationPackets.Consent(true));
            helper.assertTrue(!OperationService.isPatient(pat.uuid()) && !LyingService.isAnaesthetised(pat.joueur()),
                    "un oui trop tard ne vaut rien");
        }).thenSucceed();
    }

    @GameTest(template = "test/plancher", batch = LOT_STETHO, timeoutTicks = 200)
    public static void leStethoscopeDitLAnesthesie(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        OperationGameTests.types();
        CabinetBlockEntity coffret = OperationGameTests.salle(helper);
        JoueurDeTest med = OperationGameTests.medecin(s, "Chir", OperationGameTests.MEDECIN);
        JoueurDeTest pat = OperationGameTests.patient(s, "Opere");
        String ligne = "effect.oneforallsurvival.anesthetised";
        helper.startSequence().thenExecuteAfter(5, () -> {
            OperationGameTests.salleEnMarche(helper, coffret);
            OperationGameTests.hemorragie(pat.joueur());
            helper.assertTrue(StethoscopeService.diagnose(pat.joueur()).effects().stream()
                    .noneMatch(e -> e.key().equals(ligne)), "pas d'anesthésie avant");
            OperationGameTests.commencer(helper, med, pat);
            helper.assertTrue(StethoscopeService.diagnose(pat.joueur()).effects().stream()
                    .anyMatch(e -> e.key().equals(ligne)), "le stéthoscope dit « sous anesthésie »");
        }).thenSucceed();
    }
}
