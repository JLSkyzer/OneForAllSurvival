package dev.oneforallsurvival.dev;

import dev.oneforallsurvival.machine.ItemBattery;
import dev.oneforallsurvival.medical.DefibrillatorItem;
import dev.oneforallsurvival.medical.DownedService;
import dev.oneforallsurvival.medical.MedicalConfig;
import dev.oneforallsurvival.medical.MedicalRegistry;
import dev.oneforallsurvival.medical.TreatmentService;
import dev.oneforallsurvival.role.RoleBook;
import dev.oneforallsurvival.role.RoleGate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * Le défibrillateur (lot M2, tâche 6 ; cahier, 39) : en une seconde, un médecin relève un joueur à terre, avec un cœur
 * de plus que le plancher des blessés et la convalescence ; un choc coûte 1 000 FE et lance un délai de 10 s ; vide, en
 * délai, sur un joueur debout, ou dans la main d'un citoyen, il ne relève pas et ne dépense rien ; il se recharge
 * accroupi sur une source, comme le poste à souder.
 */
@GameTestHolder("oneforallsurvival")
@PrefixGameTestTemplate(false)
public final class DefibrillateurGameTests {

    private static final String LOT = "medecin_defibrillateur";
    private static final float PLANCHER = 6.8f;
    /** 40 % de la vie + 1 cœur : 4 + 1 cœurs de la barre de vie sur 10, soit 50 % des 34 points de partie. */
    private static final float PLANCHER_PLUS_UN_COEUR = 17.0f;
    private static final int CHARGE_PLEINE = 3000;
    private static final int COUT = 1000;
    private static final int DELAI = 200;

    private DefibrillateurGameTests() {}

    @AfterBatch(batch = LOT)
    public static void apres(ServerLevel level) {
        SoinsGameTests.apres(level);
    }

    // --- Aides -----------------------------------------------------------------------------------------------------

    private static ItemStack defibrillateur(int fe) {
        ItemStack pile = new ItemStack(MedicalRegistry.DEFIBRILLATOR.get());
        ItemBattery.store(pile, fe, MedicalConfig.defibCapacity());
        return pile;
    }

    private static JoueurDeTest medecin(SoinsGameTests.Scene s, String nom, double x, double z, ItemStack pile) {
        JoueurDeTest j = s.joueur(nom, RoleBook.DOCTOR_ROLE_ID, new Vec3(x, 1, z));
        BlesseGameTests.sansProtectionDEntree(j.joueur());
        BlesseGameTests.soigner(j.joueur());
        j.joueur().setItemInHand(InteractionHand.MAIN_HAND, pile);
        return j;
    }

    private static JoueurDeTest aTerre(GameTestHelper helper, SoinsGameTests.Scene s, String nom, double x, double z) {
        JoueurDeTest victime = BlesseGameTests.joueur(s, nom, x, z);
        ServerPlayer agresseur = BlesseGameTests.joueur(s, nom + "_a", 6.5, 6.5).joueur();
        ATerreGameTests.coupMortel(helper, agresseur, victime.joueur());
        ATerreGameTests.estATerre(helper, victime.joueur(), nom);
        return victime;
    }

    /** Le geste : le défibrillateur en main, regardant le patient, clic droit sur lui (le chemin du paquet du client). */
    private static void geste(ServerPlayer soignant, ServerPlayer patient) {
        SoinsReservesGameTests.regarder(soignant, patient);
        soignant.interactOn(patient, InteractionHand.MAIN_HAND);
    }

    private static boolean enCours(JoueurDeTest soignant) {
        return TreatmentService.isReviving(soignant.uuid());
    }

    private static int charge(JoueurDeTest j) {
        return DefibrillatorItem.stored(j.joueur().getMainHandItem());
    }

    private static boolean enDelai(JoueurDeTest j) {
        return j.joueur().getCooldowns().isOnCooldown(MedicalRegistry.DEFIBRILLATOR.get());
    }

    // --- Le choc ---------------------------------------------------------------------------------------------------

    /**
     * En une seconde : plus à terre, la somme des parties au plancher + 1 cœur (plus que le médecin à mains nues, qui
     * laisse 6,8), convalescence pleine.
     */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 200)
    public static void leDefibrillateurReleveAvecPlusDeVie(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        JoueurDeTest medecin = medecin(s, "df_m", 2.5, 3.5, defibrillateur(CHARGE_PLEINE));
        JoueurDeTest patient = aTerre(helper, s, "df_p", 4.5, 3.5);
        helper.startSequence()
                .thenExecute(() -> {
                    geste(medecin.joueur(), patient.joueur());
                    helper.assertTrue(enCours(medecin), "le geste commence");
                    var vue = TreatmentService.running(medecin.uuid());
                    helper.assertTrue(vue.isPresent() && vue.get().total() == MedicalConfig.defibUseTicks(),
                            "geste d'une seconde (20 tics) : " + vue);
                    helper.assertTrue(DownedService.isDowned(patient.joueur()), "toujours à terre au début");
                })
                .thenWaitUntil(() -> helper.assertTrue(!DownedService.isDowned(patient.joueur()), "relevé"))
                .thenExecute(() -> {
                    try {
                        ServerPlayer p = patient.joueur();
                        ATerreGameTests.pasATerre(helper, p, "relevé au défibrillateur");
                        float somme = BlesseGameTests.somme(p);
                        helper.assertTrue(Math.abs(somme - PLANCHER_PLUS_UN_COEUR) < 0.1f,
                                "plancher + 1 cœur (" + PLANCHER_PLUS_UN_COEUR + ") : " + BlesseGameTests.corps(p));
                        helper.assertTrue(somme > PLANCHER + 3f, "plus de vie que le médecin à mains nues : " + somme);
                        var conv = p.getEffect(MedicalRegistry.CONVALESCENT.get());
                        helper.assertTrue(conv != null && conv.getDuration() > 5900 && conv.getDuration() <= 6000,
                                "convalescence pleine (~6000) : " + (conv == null ? "aucune" : conv.getDuration()));
                        helper.assertTrue(!enCours(medecin), "plus de geste en cours");
                    } finally {
                        s.ranger();
                    }
                })
                .thenSucceed();
    }

    /** Un choc coûte 1 000 FE (3 000 → 2 000) et lance le délai de 10 s sur l'objet. */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 200)
    public static void unChocCouteUneCharge(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        JoueurDeTest medecin = medecin(s, "dc_m", 2.5, 3.5, defibrillateur(CHARGE_PLEINE));
        JoueurDeTest patient = aTerre(helper, s, "dc_p", 4.5, 3.5);
        helper.startSequence()
                .thenExecute(() -> {
                    geste(medecin.joueur(), patient.joueur());
                    helper.assertTrue(charge(medecin) == CHARGE_PLEINE, "rien n'est dépensé avant la fin du geste : "
                            + charge(medecin));
                    helper.assertTrue(!enDelai(medecin), "pas de délai avant le choc");
                })
                .thenWaitUntil(() -> helper.assertTrue(!DownedService.isDowned(patient.joueur()), "relevé"))
                .thenExecute(() -> {
                    try {
                        helper.assertTrue(charge(medecin) == CHARGE_PLEINE - COUT, "un choc : 3000 → 2000, vu " + charge(medecin));
                        helper.assertTrue(enDelai(medecin), "le délai court");
                    } finally {
                        s.ranger();
                    }
                })
                .thenSucceed();
    }

    /**
     * Un second choc dans le délai est refusé, sans rien dépenser ; le délai dure 200 tics (encore actif à 199, fini à
     * 200) ; une fois fini, le choc part.
     */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 300)
    public static void unDelaiSuitLeChoc(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        JoueurDeTest medecin = medecin(s, "dd_m", 2.5, 3.5, defibrillateur(CHARGE_PLEINE));
        JoueurDeTest premier = aTerre(helper, s, "dd_p1", 4.5, 3.5);
        JoueurDeTest second = aTerre(helper, s, "dd_p2", 4.5, 2.5);
        helper.startSequence()
                .thenExecute(() -> geste(medecin.joueur(), premier.joueur()))
                .thenWaitUntil(() -> helper.assertTrue(!DownedService.isDowned(premier.joueur()), "premier relevé"))
                .thenExecute(() -> {
                    medecin.clesRecues();
                    geste(medecin.joueur(), second.joueur());
                    helper.assertTrue(!enCours(medecin), "le second choc, en plein délai, ne commence pas");
                    helper.assertTrue(charge(medecin) == CHARGE_PLEINE - COUT, "rien de dépensé : " + charge(medecin));
                    helper.assertTrue(DownedService.isDowned(second.joueur()), "le second reste à terre");
                    helper.assertTrue(medecin.clesRecues().contains("message.oneforallsurvival.care.defib_cooldown"),
                            "le message du délai");
                    for (int i = 0; i < DELAI - 1; i++) {
                        medecin.joueur().getCooldowns().tick();
                    }
                    helper.assertTrue(enDelai(medecin), "encore en délai à 199 tics");
                    medecin.joueur().getCooldowns().tick();
                    helper.assertTrue(!enDelai(medecin), "le délai est fini à 200 tics");
                    geste(medecin.joueur(), second.joueur());
                    helper.assertTrue(enCours(medecin), "le choc part une fois le délai fini");
                })
                .thenWaitUntil(() -> helper.assertTrue(!DownedService.isDowned(second.joueur()), "second relevé"))
                .thenExecute(() -> {
                    try {
                        helper.assertTrue(charge(medecin) == CHARGE_PLEINE - 2 * COUT, "deux chocs : 1000 restants, vu "
                                + charge(medecin));
                    } finally {
                        s.ranger();
                    }
                })
                .thenSucceed();
    }

    /** Sous le coût d'un choc : rien ne part, rien n'est dépensé, aucun délai, le patient reste à terre. */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 200)
    public static void videRienNePart(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        JoueurDeTest medecin = medecin(s, "dv_m", 2.5, 3.5, defibrillateur(COUT - 1));
        JoueurDeTest patient = aTerre(helper, s, "dv_p", 4.5, 3.5);
        helper.startSequence()
                .thenExecute(() -> {
                    medecin.clesRecues();
                    geste(medecin.joueur(), patient.joueur());
                    helper.assertTrue(!enCours(medecin), "aucun geste");
                    helper.assertTrue(medecin.clesRecues().contains("message.oneforallsurvival.care.defib_empty"),
                            "le message « plus de charge »");
                })
                .thenIdle(40)
                .thenExecute(() -> {
                    try {
                        helper.assertTrue(DownedService.isDowned(patient.joueur()), "toujours à terre");
                        helper.assertTrue(charge(medecin) == COUT - 1, "charge intacte : " + charge(medecin));
                        helper.assertTrue(!enDelai(medecin), "aucun délai lancé");
                    } finally {
                        s.ranger();
                    }
                })
                .thenSucceed();
    }

    /** Sur un joueur debout : refusé, rien ne se dépense, aucun délai, le joueur n'a ni convalescence ni état. */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 200)
    public static void surUnJoueurDeboutRienNeSeDepense(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        JoueurDeTest medecin = medecin(s, "ds_m", 2.5, 3.5, defibrillateur(CHARGE_PLEINE));
        JoueurDeTest debout = BlesseGameTests.joueur(s, "ds_p", 4.5, 3.5);
        helper.startSequence()
                .thenExecute(() -> {
                    medecin.clesRecues();
                    geste(medecin.joueur(), debout.joueur());
                    helper.assertTrue(!enCours(medecin), "aucun geste");
                    helper.assertTrue(medecin.clesRecues().contains("message.oneforallsurvival.care.defib_not_downed"),
                            "le message « pas à terre »");
                })
                .thenIdle(40)
                .thenExecute(() -> {
                    try {
                        ServerPlayer p = debout.joueur();
                        helper.assertTrue(charge(medecin) == CHARGE_PLEINE, "charge intacte : " + charge(medecin));
                        helper.assertTrue(!enDelai(medecin), "aucun délai lancé");
                        helper.assertTrue(!p.hasEffect(MedicalRegistry.CONVALESCENT.get()), "aucune convalescence");
                        helper.assertTrue(BlesseGameTests.somme(p) > 30f, "ses parties n'ont pas bougé : "
                                + BlesseGameTests.corps(p));
                    } finally {
                        s.ranger();
                    }
                })
                .thenSucceed();
    }

    /** Un citoyen, défibrillateur en main : « seul un médecin », rien en cours, rien dépensé, toujours à terre. */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 200)
    public static void unCitoyenNePeutPasDefibriller(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        JoueurDeTest citoyen = BlesseGameTests.joueur(s, "dz_c", 2.5, 3.5);
        citoyen.joueur().setItemInHand(InteractionHand.MAIN_HAND, defibrillateur(CHARGE_PLEINE));
        JoueurDeTest patient = aTerre(helper, s, "dz_p", 4.5, 3.5);
        helper.startSequence()
                .thenExecute(() -> {
                    citoyen.clesRecues();
                    citoyen.joueur().setShiftKeyDown(true);
                    geste(citoyen.joueur(), patient.joueur());
                    helper.assertTrue(!enCours(citoyen), "aucun geste");
                    long refus = citoyen.clesRecues().stream().filter(RoleGate.DOCTOR_ONLY_KEY::equals).count();
                    helper.assertTrue(refus == 1, "un message « seul un médecin » (vu " + refus + ")");
                    citoyen.joueur().setShiftKeyDown(false);
                    geste(citoyen.joueur(), patient.joueur());
                    helper.assertTrue(!enCours(citoyen), "debout non plus");
                })
                .thenIdle(40)
                .thenExecute(() -> {
                    try {
                        helper.assertTrue(DownedService.isDowned(patient.joueur()), "toujours à terre");
                        helper.assertTrue(charge(citoyen) == CHARGE_PLEINE, "charge intacte : " + charge(citoyen));
                        helper.assertTrue(!enDelai(citoyen), "aucun délai");
                    } finally {
                        s.ranger();
                    }
                })
                .thenSucceed();
    }

    /** Le soignant bouge de plus d'un demi-bloc pendant la seconde : interrompu, rien de dépensé, toujours à terre. */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 200)
    public static void bougerInterromptLeChoc(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        JoueurDeTest medecin = medecin(s, "db_m", 2.5, 3.5, defibrillateur(CHARGE_PLEINE));
        JoueurDeTest patient = aTerre(helper, s, "db_p", 4.5, 3.5);
        helper.startSequence()
                .thenExecute(() -> {
                    geste(medecin.joueur(), patient.joueur());
                    helper.assertTrue(enCours(medecin), "le geste commence");
                })
                .thenIdle(5)
                .thenExecute(() -> {
                    ServerPlayer p = medecin.joueur();
                    p.setPos(p.getX(), p.getY(), p.getZ() + 0.7);
                })
                .thenIdle(40)
                .thenExecute(() -> {
                    try {
                        helper.assertTrue(!enCours(medecin), "geste arrêté");
                        helper.assertTrue(DownedService.isDowned(patient.joueur()), "toujours à terre");
                        helper.assertTrue(charge(medecin) == CHARGE_PLEINE, "charge intacte : " + charge(medecin));
                        helper.assertTrue(!enDelai(medecin), "aucun délai");
                    } finally {
                        s.ranger();
                    }
                })
                .thenSucceed();
    }

    // --- La recharge -----------------------------------------------------------------------------------------------

    /**
     * Comme le poste à souder : accroupi, un clic sur une source rend sa charge (bornée à la capacité) ; debout ou sur
     * un bloc sans énergie, le clic passe ; la batterie reçoit mais ne se laisse pas vider de l'extérieur.
     */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void seRechargeCommeLePosteASouder(GameTestHelper helper) {
        // La scène d'abord : elle referme l'espace (pierre et air) et effacerait la source posée avant elle.
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        BlockPos sourcePos = new BlockPos(3, 1, 1);
        helper.setBlock(sourcePos, DevBlocks.testSource());
        TestSourceBlockEntity source = (TestSourceBlockEntity) helper.getBlockEntity(sourcePos);
        try {
            helper.assertTrue(source != null && source.stocke() == 3000, "la source devait avoir 3000 FE");
            ServerPlayer p = BlesseGameTests.joueur(s, "dr_j", 2.5, 3.5).joueur();
            ItemStack pile = defibrillateur(500);
            p.setItemInHand(InteractionHand.MAIN_HAND, pile);
            BlockPos abs = helper.absolutePos(sourcePos);
            UseOnContext ctx = new UseOnContext(helper.getLevel(), p, InteractionHand.MAIN_HAND, pile,
                    new BlockHitResult(Vec3.atCenterOf(abs), Direction.UP, abs, false));
            p.setShiftKeyDown(false);
            helper.assertTrue(pile.getItem().onItemUseFirst(pile, ctx) == InteractionResult.PASS,
                    "debout, une source ne se vide pas : le clic passe");
            helper.assertTrue(DefibrillatorItem.stored(pile) == 500 && source.stocke() == 3000, "debout rien ne bouge");
            p.setShiftKeyDown(true);
            InteractionResult r = pile.getItem().onItemUseFirst(pile, ctx);
            helper.assertTrue(r.consumesAction(), "accroupi, le clic droit sur une source agit, vu " + r);
            helper.assertTrue(DefibrillatorItem.stored(pile) == CHARGE_PLEINE, "chargé à la capacité (3000), vu "
                    + DefibrillatorItem.stored(pile));
            helper.assertTrue(source.stocke() == 500, "la source rend 2 500 FE, reste " + source.stocke());
            helper.setBlock(sourcePos, Blocks.STONE);
            helper.assertTrue(pile.getItem().onItemUseFirst(pile, ctx) == InteractionResult.PASS,
                    "un bloc sans énergie : le clic passe");
            var batterie = pile.getCapability(net.minecraftforge.common.capabilities.ForgeCapabilities.ENERGY)
                    .orElseThrow(() -> new IllegalStateException("pas de capability d'énergie"));
            helper.assertTrue(batterie.extractEnergy(1000, false) == 0 && !batterie.canExtract(),
                    "on ne vide pas la batterie de l'extérieur");
            helper.succeed();
        } finally {
            s.ranger();
        }
    }
}
