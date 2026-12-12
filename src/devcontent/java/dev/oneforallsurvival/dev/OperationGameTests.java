package dev.oneforallsurvival.dev;

import dev.oneforallsurvival.hospital.lying.LyingService;
import dev.oneforallsurvival.hospital.power.CabinetBlockEntity;
import dev.oneforallsurvival.hospital.surgery.OperationPackets;
import dev.oneforallsurvival.hospital.surgery.OperationRules;
import dev.oneforallsurvival.hospital.surgery.OperationService;
import dev.oneforallsurvival.hospital.surgery.OperationType;
import dev.oneforallsurvival.hospital.surgery.OperationTypes;
import dev.oneforallsurvival.machine.MachineState;
import dev.oneforallsurvival.medical.BodyWounds;
import dev.oneforallsurvival.medical.DownedService;
import dev.oneforallsurvival.medical.FirstAidBody;
import dev.oneforallsurvival.medical.FractureRules;
import dev.oneforallsurvival.medical.MedicalConfig;
import dev.oneforallsurvival.medical.MedicalRegistry;
import dev.oneforallsurvival.medical.PartState;
import dev.oneforallsurvival.medical.Wound;
import dev.oneforallsurvival.medical.WoundKind;
import dev.oneforallsurvival.medical.record.RecordKind;
import dev.oneforallsurvival.medical.record.RecordLine;
import dev.oneforallsurvival.role.RoleBook;
import ichttt.mods.firstaid.api.enums.EnumPlayerPart;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * L'opération (lot M5, tâche 9) : le patient s'allonge sur la table, le médecin clique la machine d'anesthésie, le
 * patient accepte, le médecin manie les instruments. Les types d'essai n'emploient que l'instrument d'essai, un bâton
 * et un silex, pour que la suite ne dépende pas du pack.
 */
@GameTestHolder("oneforallsurvival")
@PrefixGameTestTemplate(false)
public final class OperationGameTests {

    static final String LOT_PAS = "hopital_operation_pas";
    static final String LOT_FAUX = "hopital_operation_faux";
    static final String LOT_CONSENT = "hopital_operation_consent";
    static final String LOT_TERRE = "hopital_operation_terre";
    static final String LOT_CONVA = "hopital_operation_conva";
    static final String LOT_CITOYEN = "hopital_operation_citoyen";
    static final String LOT_DEUX = "hopital_operation_deux";
    static final String LOT_VIE = "hopital_operation_vie";

    static final BlockPos C = new BlockPos(2, 1, 2);
    static final BlockPos M = new BlockPos(4, 1, 2);
    static final BlockPos T = new BlockPos(4, 1, 4);
    static final Vec3 MEDECIN = new Vec3(2.5, 1, 4.5);
    static final Vec3 AUTRE_MEDECIN = new Vec3(6.5, 1, 4.5);
    static final Vec3 PATIENT = new Vec3(5.5, 1, 5.5);
    static final ResourceLocation ESSAI = new ResourceLocation("oneforallsurvival", "test_instrument");
    static final String KEY = "message.oneforallsurvival.operation.";

    private static List<OperationType> avant;

    private OperationGameTests() {}

    // --- outils ---

    /** Les types d'essai, à la place de ceux des données (remis par {@link #ranger}). */
    static void types() {
        if (avant == null) {
            avant = OperationTypes.all();
        }
        ResourceLocation stick = new ResourceLocation("minecraft", "stick");
        ResourceLocation flint = new ResourceLocation("minecraft", "flint");
        OperationTypes.set(List.of(
                type("internal_bleeding", OperationType.Treats.INTERNAL_BLEEDING, List.of(ESSAI, stick, flint)),
                type("open_fracture", OperationType.Treats.OPEN_FRACTURE, List.of(ESSAI, stick)),
                type("severe_infection", OperationType.Treats.SEVERE_INFECTION, List.of(ESSAI))));
    }

    private static OperationType type(String nom, OperationType.Treats mal, List<ResourceLocation> etapes) {
        return new OperationType(new ResourceLocation("oneforallsurvival", nom), mal, etapes, null);
    }

    static void ranger(ServerLevel level) {
        OperationService.reset();
        if (avant != null) {
            OperationTypes.set(avant);
            avant = null;
        }
        StationsGameTests.ranger(level);
    }

    @AfterBatch(batch = LOT_PAS)
    public static void apresPas(ServerLevel level) {
        ranger(level);
    }

    @AfterBatch(batch = LOT_FAUX)
    public static void apresFaux(ServerLevel level) {
        ranger(level);
    }

    @AfterBatch(batch = LOT_CONSENT)
    public static void apresConsent(ServerLevel level) {
        ranger(level);
    }

    @AfterBatch(batch = LOT_TERRE)
    public static void apresTerre(ServerLevel level) {
        ranger(level);
    }

    @AfterBatch(batch = LOT_CONVA)
    public static void apresConva(ServerLevel level) {
        ranger(level);
    }

    @AfterBatch(batch = LOT_CITOYEN)
    public static void apresCitoyen(ServerLevel level) {
        ranger(level);
    }

    @AfterBatch(batch = LOT_DEUX)
    public static void apresDeux(ServerLevel level) {
        ranger(level);
    }

    @AfterBatch(batch = LOT_VIE)
    public static void apresVie(ServerLevel level) {
        ranger(level);
    }

    static Block vraie(String nom, Block essai) {
        Block bloc = ForgeRegistries.BLOCKS.getValue(new ResourceLocation("hospitals", nom));
        return bloc != null && bloc != Blocks.AIR ? bloc : essai;
    }

    static ItemStack instrument() {
        return new ItemStack(ForgeRegistries.ITEMS.getValue(ESSAI));
    }

    /** Le coffret alimenté, la machine d'anesthésie et la table, leurs gestes branchés. */
    static CabinetBlockEntity salle(GameTestHelper helper) {
        OperationService.bindMachine();
        LyingService.bindTable();
        CabinetBlockEntity coffret = StationsGameTests.poserCoffret(helper, C, true);
        helper.setBlock(M, vraie("anaesthetic_machine", Blocks.HONEYCOMB_BLOCK));
        helper.setBlock(T, vraie("operating_table", Blocks.BONE_BLOCK));
        return coffret;
    }

    static void salleEnMarche(GameTestHelper helper, CabinetBlockEntity coffret) {
        helper.assertTrue(coffret.state() == MachineState.RUNNING && StationsGameTests.dansLaSalle(helper, coffret, M),
                "coffret en marche avec la machine : " + coffret.state() + " salle " + coffret.room());
    }

    static JoueurDeTest medecin(SoinsGameTests.Scene s, String nom, Vec3 place) {
        return StationsGameTests.joueur(s, nom, RoleBook.DOCTOR_ROLE_ID, place);
    }

    static JoueurDeTest patient(SoinsGameTests.Scene s, String nom) {
        return BlesseGameTests.joueur(s, nom, PATIENT.x, PATIENT.z);
    }

    static void blesser(ServerPlayer p, EnumPlayerPart part, WoundKind genre, int a, int b) {
        BodyWounds.add(p, new Wound(part, genre, p.server.overworld().getGameTime(), a, b));
        FractureGameTests.rafraichir(p);
    }

    static void hemorragie(ServerPlayer p) {
        blesser(p, EnumPlayerPart.BODY, WoundKind.BLEED_INTERNAL, 0, 0);
    }

    /** Le patient se couche lui-même, main vide. */
    static void allonger(GameTestHelper helper, JoueurDeTest pat) {
        StationsGameTests.clic(helper, pat, T, ItemStack.EMPTY, false);
        helper.assertTrue(LyingService.isLying(pat.joueur()), "le patient est couché sur la table");
    }

    static void cliquerMachine(GameTestHelper helper, JoueurDeTest med) {
        StationsGameTests.clic(helper, med, M, ItemStack.EMPTY, false);
    }

    /** Le médecin présente l'objet en cliquant la table. */
    static void manier(GameTestHelper helper, JoueurDeTest med, ItemStack objet) {
        StationsGameTests.clic(helper, med, T, objet, false);
    }

    /** Couché, proposé, accepté : le patient dort et le médecin a sa fiche. */
    static void commencer(GameTestHelper helper, JoueurDeTest med, JoueurDeTest pat) {
        allonger(helper, pat);
        cliquerMachine(helper, med);
        pat.envoyer(new OperationPackets.Consent(true));
        helper.assertTrue(OperationService.isPatient(pat.uuid()) && LyingService.isAnaesthetised(pat.joueur()),
                "l'opération a commencé : " + med.clesRecues() + " / " + pat.clesRecues());
    }

    static float vie(ServerPlayer p) {
        float total = 0;
        for (PartState part : FirstAidBody.parts(p)) {
            total += part.current();
        }
        return total;
    }

    static void auDessusDuPlancher(GameTestHelper helper, ServerPlayer p) {
        float plancher = MedicalConfig.criticalLimbFloor();
        for (PartState part : FirstAidBody.parts(p)) {
            boolean vital = part.part() == EnumPlayerPart.HEAD || part.part() == EnumPlayerPart.BODY;
            float min = vital ? plancher : 0f;
            helper.assertTrue(part.current() >= min - 0.001f, part.part() + " sous son plancher : " + part.current());
        }
        helper.assertTrue(p.isAlive() && !DownedService.isDowned(p), "le patient est vivant et pas à terre");
    }

    static boolean aBlessure(ServerPlayer p, WoundKind genre) {
        return BodyWounds.get(p).stream().anyMatch(w -> w.kind() == genre);
    }

    // --- essais ---

    @GameTest(template = "test/plancher", batch = LOT_PAS)
    public static void leMedecinOperePasAPas(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        types();
        CabinetBlockEntity coffret = salle(helper);
        JoueurDeTest med = medecin(s, "Chir", MEDECIN);
        JoueurDeTest pat = patient(s, "Opere");
        helper.startSequence().thenExecuteAfter(5, () -> {
            salleEnMarche(helper, coffret);
            hemorragie(pat.joueur());
            allonger(helper, pat);
            cliquerMachine(helper, med);
            List<OperationPackets.Offer> offres = pat.offresOperationRecues();
            helper.assertTrue(offres.size() == 1 && offres.get(0).seconds() > 0, "le patient reçoit la proposition : " + offres);
            helper.assertTrue(!LyingService.isAnaesthetised(pat.joueur()), "rien avant sa réponse");
            pat.envoyer(new OperationPackets.Consent(true));
            helper.assertTrue(LyingService.isAnaesthetised(pat.joueur()), "le patient dort");
            List<OperationPackets.State> fiches = med.fichesOperationRecues();
            helper.assertTrue(fiches.size() == 1 && fiches.get(0).active() && fiches.get(0).show()
                    && fiches.get(0).steps().size() == 3 && fiches.get(0).done() == 0, "la fiche du médecin : " + fiches);
            manier(helper, med, instrument());
        }).thenExecuteAfter(2, () -> {
            helper.assertTrue(OperationService.stepsDone(pat.uuid()) == 1, "première étape faite");
            manier(helper, med, new ItemStack(Items.STICK));
            helper.assertTrue(aBlessure(pat.joueur(), WoundKind.BLEED_INTERNAL), "pas guéri avant la dernière étape");
            manier(helper, med, new ItemStack(Items.FLINT));
            helper.assertTrue(!OperationService.isPatient(pat.uuid()), "l'opération est finie");
            helper.assertTrue(!aBlessure(pat.joueur(), WoundKind.BLEED_INTERNAL), "l'hémorragie interne est arrêtée");
            helper.assertTrue(!LyingService.isAnaesthetised(pat.joueur()) && !LyingService.isLying(pat.joueur()),
                    "le patient est réveillé et debout");
            List<OperationPackets.Step> gestes = med.gestesOperationRecus();
            helper.assertTrue(gestes.size() == 3 && gestes.get(2).result() == OperationRules.StepResult.DONE,
                    "trois gestes, le dernier termine : " + gestes);
            List<OperationPackets.State> fiches = med.fichesOperationRecues();
            helper.assertTrue(!fiches.isEmpty() && !fiches.get(fiches.size() - 1).active(), "la fiche se ferme : " + fiches);
            List<RecordLine> lignes = RadiographieGameTests.lignes(pat.joueur(), RecordKind.OPERATION);
            helper.assertTrue(lignes.size() == 1 && med.uuid().equals(lignes.get(0).author()),
                    "le dossier, signé du médecin : " + lignes);
            helper.assertTrue(pat.fichesOperationRecues().isEmpty() && pat.gestesOperationRecus().isEmpty(),
                    "la suite des gestes ne va qu'au médecin (Q1)");
        }).thenSucceed();
    }

    @GameTest(template = "test/plancher", batch = LOT_FAUX)
    public static void unMauvaisInstrumentBlesseSansTuer(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        types();
        CabinetBlockEntity coffret = salle(helper);
        JoueurDeTest med = medecin(s, "Chir", MEDECIN);
        JoueurDeTest pat = patient(s, "Opere");
        helper.startSequence().thenExecuteAfter(5, () -> {
            salleEnMarche(helper, coffret);
            hemorragie(pat.joueur());
            commencer(helper, med, pat);
            float avantGeste = vie(pat.joueur());
            manier(helper, med, new ItemStack(Items.FLINT));
            float perdu = avantGeste - vie(pat.joueur());
            helper.assertTrue(Math.abs(perdu - 1f) < 0.01f, "un mauvais instrument coûte un point : " + perdu);
            helper.assertTrue(OperationService.stepsDone(pat.uuid()) == 0, "l'étape n'avance pas");
            List<OperationPackets.Step> gestes = med.gestesOperationRecus();
            helper.assertTrue(gestes.size() == 1 && gestes.get(0).result() == OperationRules.StepResult.WRONG,
                    "le médecin l'apprend : " + gestes);
            for (int i = 0; i < 200; i++) {
                manier(helper, med, new ItemStack(Items.FLINT));
            }
            pat.joueur().doTick();
            auDessusDuPlancher(helper, pat.joueur());
            helper.assertTrue(OperationService.isPatient(pat.uuid()), "l'opération continue");
            manier(helper, med, instrument());
            helper.assertTrue(OperationService.stepsDone(pat.uuid()) == 1, "le bon instrument fait encore avancer");
        }).thenSucceed();
    }

    @GameTest(template = "test/plancher", batch = LOT_VIE, timeoutTicks = 200)
    public static void lePatientNeMeurtJamais(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        types();
        CabinetBlockEntity coffret = salle(helper);
        JoueurDeTest med = medecin(s, "Chir", MEDECIN);
        JoueurDeTest pat = patient(s, "Opere");
        helper.startSequence().thenExecuteAfter(5, () -> {
            salleEnMarche(helper, coffret);
            hemorragie(pat.joueur());
            commencer(helper, med, pat);
            float plancher = MedicalConfig.criticalLimbFloor();
            for (PartState part : FirstAidBody.parts(pat.joueur())) {
                boolean vital = part.part() == EnumPlayerPart.HEAD || part.part() == EnumPlayerPart.BODY;
                FirstAidBody.set(pat.joueur(), part.part(), vital ? plancher : 0.2f);
            }
            for (int i = 0; i < 40; i++) {
                manier(helper, med, new ItemStack(Items.FLINT));
            }
            pat.joueur().doTick();
            auDessusDuPlancher(helper, pat.joueur());
        }).thenExecuteAfter(100, () -> auDessusDuPlancher(helper, pat.joueur())).thenSucceed();
    }

    @GameTest(template = "test/plancher", batch = LOT_CONSENT)
    public static void lePatientDoitAccepter(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        types();
        CabinetBlockEntity coffret = salle(helper);
        JoueurDeTest med = medecin(s, "Chir", MEDECIN);
        JoueurDeTest pat = patient(s, "Opere");
        helper.startSequence().thenExecuteAfter(5, () -> {
            salleEnMarche(helper, coffret);
            hemorragie(pat.joueur());
            // Un objet en main ne couche personne.
            StationsGameTests.clic(helper, pat, T, new ItemStack(Items.DIRT), false);
            helper.assertTrue(!LyingService.isLying(pat.joueur()), "un objet en main : personne ne se couche");
            // Une réponse sans proposition ne fait rien.
            pat.envoyer(new OperationPackets.Consent(true));
            helper.assertTrue(!LyingService.isAnaesthetised(pat.joueur()), "rien sans proposition");
            allonger(helper, pat);
            pat.envoyer(new OperationPackets.Consent(true));
            helper.assertTrue(!OperationService.isPatient(pat.uuid()), "rien sans proposition, couché");
            cliquerMachine(helper, med);
            helper.assertTrue(OperationService.isOffered(pat.uuid()), "proposition en attente");
            manier(helper, med, instrument());
            helper.assertTrue(!OperationService.isPatient(pat.uuid()), "aucun geste avant la réponse");
            med.clesRecues();
            pat.envoyer(new OperationPackets.Consent(false));
            helper.assertTrue(!OperationService.isPatient(pat.uuid()) && !OperationService.isOffered(pat.uuid())
                    && !LyingService.isAnaesthetised(pat.joueur()), "refus : il ne se passe rien");
            helper.assertTrue(med.clesRecues().contains(KEY + "refused"), "le médecin apprend le refus");
            // Un refus est définitif : un « oui » après lui ne rattrape rien.
            pat.envoyer(new OperationPackets.Consent(true));
            helper.assertTrue(!OperationService.isPatient(pat.uuid()), "le oui tardif ne vaut rien");
            cliquerMachine(helper, med);
            pat.envoyer(new OperationPackets.Consent(true));
            helper.assertTrue(OperationService.isPatient(pat.uuid()), "une nouvelle proposition, acceptée");
        }).thenSucceed();
    }

    @GameTest(template = "test/plancher", batch = LOT_TERRE)
    public static void unPatientATerreEstPlaceDOffice(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        types();
        CabinetBlockEntity coffret = salle(helper);
        JoueurDeTest med = medecin(s, "Chir", MEDECIN);
        JoueurDeTest pat = patient(s, "Blesse");
        helper.startSequence().thenExecuteAfter(5, () -> {
            salleEnMarche(helper, coffret);
            hemorragie(pat.joueur());
            DownedService.knockDown(pat.joueur(), null, helper.getLevel().damageSources().generic());
            helper.assertTrue(DownedService.isDowned(pat.joueur()), "le patient est à terre");
            StationsGameTests.clic(helper, med, T, ItemStack.EMPTY, true);
            helper.assertTrue(!DownedService.isDowned(pat.joueur()) && LyingService.isLying(pat.joueur()),
                    "relevé et couché sur la table : " + med.clesRecues());
            helper.assertTrue(!LyingService.isLying(med.joueur()), "le médecin reste debout");
            med.joueur().setShiftKeyDown(false);
            cliquerMachine(helper, med);
            helper.assertTrue(LyingService.isAnaesthetised(pat.joueur()) && OperationService.isPatient(pat.uuid()),
                    "endormi sans qu'on lui demande : " + med.clesRecues());
            helper.assertTrue(pat.offresOperationRecues().isEmpty(), "aucune proposition envoyée");
        }).thenSucceed();
    }

    @GameTest(template = "test/plancher", batch = LOT_CONVA)
    public static void lOperationDonneLaConvalescence(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        types();
        CabinetBlockEntity coffret = salle(helper);
        JoueurDeTest med = medecin(s, "Chir", MEDECIN);
        JoueurDeTest pat = patient(s, "Opere");
        helper.startSequence().thenExecuteAfter(5, () -> {
            salleEnMarche(helper, coffret);
            FractureGameTests.poser(pat.joueur(), EnumPlayerPart.LEFT_LEG, FractureRules.OPEN);
            helper.assertTrue(!pat.joueur().hasEffect(MedicalRegistry.CONVALESCENT.get()), "pas de convalescence avant");
            commencer(helper, med, pat);
            manier(helper, med, instrument());
            manier(helper, med, new ItemStack(Items.STICK));
            helper.assertTrue(!OperationService.isPatient(pat.uuid()), "opération finie");
            helper.assertTrue(pat.joueur().hasEffect(MedicalRegistry.CONVALESCENT.get()), "convalescence");
            List<Wound> fractures = BodyWounds.get(pat.joueur()).stream().filter(w -> w.kind() == WoundKind.FRACTURE)
                    .toList();
            helper.assertTrue(fractures.size() == 1 && (fractures.get(0).a() & FractureRules.OPEN) == 0,
                    "la fracture est refermée, pas consolidée : " + fractures);
        }).thenSucceed();
    }

    @GameTest(template = "test/plancher", batch = LOT_CITOYEN)
    public static void unCitoyenNePeutPasOperer(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        types();
        CabinetBlockEntity coffret = salle(helper);
        JoueurDeTest citoyen = StationsGameTests.joueur(s, "Passant", RoleBook.DEFAULT_ROLE_ID, MEDECIN);
        JoueurDeTest pat = patient(s, "Opere");
        helper.startSequence().thenExecuteAfter(5, () -> {
            salleEnMarche(helper, coffret);
            hemorragie(pat.joueur());
            allonger(helper, pat);
            citoyen.clesRecues();
            cliquerMachine(helper, citoyen);
            helper.assertTrue(citoyen.clesRecues().contains("message.oneforallsurvival.hospital.doctor_only"),
                    "réservé au médecin");
            OperationType type = OperationTypes.all().get(0);
            helper.assertTrue(OperationService.offer(citoyen.joueur(), pat.joueur(), type)
                    == OperationService.Result.NO_ROLE, "refusé même par l'appel direct");
            helper.assertTrue(pat.offresOperationRecues().isEmpty() && !OperationService.isOffered(pat.uuid()),
                    "aucune proposition");
        }).thenSucceed();
    }

    @GameTest(template = "test/plancher", batch = LOT_DEUX)
    public static void deuxMedecinsSurLaMemeTable(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        types();
        CabinetBlockEntity coffret = salle(helper);
        JoueurDeTest premier = medecin(s, "Un", MEDECIN);
        JoueurDeTest second = medecin(s, "Deux", AUTRE_MEDECIN);
        JoueurDeTest pat = patient(s, "Opere");
        helper.startSequence().thenExecuteAfter(5, () -> {
            salleEnMarche(helper, coffret);
            hemorragie(pat.joueur());
            allonger(helper, pat);
            cliquerMachine(helper, premier);
            second.clesRecues();
            cliquerMachine(helper, second);
            helper.assertTrue(second.clesRecues().contains(KEY + "busy"), "le second est refusé pendant la proposition");
            pat.envoyer(new OperationPackets.Consent(true));
            helper.assertTrue(OperationService.isOperating(premier.uuid()), "le premier opère");
            cliquerMachine(helper, second);
            helper.assertTrue(second.clesRecues().contains(KEY + "busy"), "le second est refusé pendant l'opération");
            manier(helper, second, instrument());
            helper.assertTrue(OperationService.stepsDone(pat.uuid()) == 0 && !OperationService.isOperating(second.uuid()),
                    "les instruments du second ne comptent pas");
        }).thenSucceed();
    }
}
