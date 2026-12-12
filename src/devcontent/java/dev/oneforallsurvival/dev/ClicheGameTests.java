package dev.oneforallsurvival.dev;

import dev.oneforallsurvival.hospital.HospitalRegistry;
import dev.oneforallsurvival.hospital.power.CabinetBlockEntity;
import dev.oneforallsurvival.hospital.xray.ClicheData;
import dev.oneforallsurvival.hospital.xray.ClicheFrameEntity;
import dev.oneforallsurvival.hospital.xray.ClicheService;
import dev.oneforallsurvival.hospital.xray.XrayRules.Kind;
import dev.oneforallsurvival.hospital.xray.XrayRules.Mark;
import dev.oneforallsurvival.hospital.xray.XrayService;
import dev.oneforallsurvival.machine.MachineState;
import dev.oneforallsurvival.role.RoleBook;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * Le cliché sur le négatoscope (lot M5, tâche 5) : le médecin le pose (cliché en main) et le reprend (main vide), le
 * cadre tombe avec son bloc en quelques ticks, l'image est éteinte sans courant, le négatoscope imprimé ne reçoit rien,
 * le cadre se sauvegarde et se relit, un citoyen peut lire mais ni poser ni reprendre. Chaque essai a son lot (le rayon du
 * coffret dépasse l'espace d'un gabarit). Le négatoscope est celui d'Hospitals quand le pack est là, un bloc d'essai du
 * tag {@code test_stations} sinon.
 */
@GameTestHolder("oneforallsurvival")
@PrefixGameTestTemplate(false)
public final class ClicheGameTests {

    static final String LOT_POSE = "hopital_cliche_pose";
    static final String LOT_REPRISE = "hopital_cliche_reprise";
    static final String LOT_CASSE = "hopital_cliche_casse";
    static final String LOT_COURANT = "hopital_cliche_courant";
    static final String LOT_IMPRIME = "hopital_cliche_imprime";
    static final String LOT_RELECTURE = "hopital_cliche_relecture";
    static final String LOT_CITOYEN = "hopital_cliche_citoyen";
    static final String LOT_VIERGE = "hopital_cliche_vierge";

    private static final BlockPos C = new BlockPos(2, 1, 2);
    /** Le négatoscope vide, contre le mur nord de l'espace (il regarde le sud). */
    private static final BlockPos L = new BlockPos(4, 1, 2);

    private ClicheGameTests() {}

    // --- outils ---

    static void ranger(ServerLevel level) {
        XrayService.reset();
        StationsGameTests.ranger(level);
    }

    @AfterBatch(batch = LOT_POSE)
    public static void apresPose(ServerLevel level) {
        ranger(level);
    }

    @AfterBatch(batch = LOT_REPRISE)
    public static void apresReprise(ServerLevel level) {
        ranger(level);
    }

    @AfterBatch(batch = LOT_CASSE)
    public static void apresCasse(ServerLevel level) {
        ranger(level);
    }

    @AfterBatch(batch = LOT_COURANT)
    public static void apresCourant(ServerLevel level) {
        ranger(level);
    }

    @AfterBatch(batch = LOT_IMPRIME)
    public static void apresImprime(ServerLevel level) {
        ranger(level);
    }

    @AfterBatch(batch = LOT_RELECTURE)
    public static void apresRelecture(ServerLevel level) {
        ranger(level);
    }

    @AfterBatch(batch = LOT_CITOYEN)
    public static void apresCitoyen(ServerLevel level) {
        ranger(level);
    }

    @AfterBatch(batch = LOT_VIERGE)
    public static void apresVierge(ServerLevel level) {
        ranger(level);
    }

    private static Block hospitals(String nom, Block repli) {
        Block vrai = ForgeRegistries.BLOCKS.getValue(new ResourceLocation("hospitals", nom));
        return vrai != null && vrai != Blocks.AIR ? vrai : repli;
    }

    /** Le négatoscope vide d'Hospitals quand le pack est là, un bloc d'essai du tag {@code test_stations} sinon. */
    static Block negatoscope() {
        return hospitals("xray_light_box_blank", Blocks.RAW_COPPER_BLOCK);
    }

    /** Un négatoscope imprimé d'Hospitals (décor) quand le pack est là, un bloc quelconque hors catalogue sinon. */
    static Block negatoscopeImprime() {
        return hospitals("xray_light_box_chest", Blocks.STONE);
    }

    /** Le coffret et le négatoscope vide posés ; le courant plein sauf demande contraire. */
    static CabinetBlockEntity salle(GameTestHelper helper, boolean alimente) {
        ClicheService.bindLightBox();
        CabinetBlockEntity coffret = StationsGameTests.poserCoffret(helper, C, alimente);
        helper.setBlock(L, RadiographieGameTests.regardant(negatoscope(), Direction.SOUTH));
        return coffret;
    }

    static void salleEnMarche(GameTestHelper helper, CabinetBlockEntity coffret) {
        helper.assertTrue(coffret.state() == MachineState.RUNNING && StationsGameTests.dansLaSalle(helper, coffret, L),
                "coffret en marche avec le négatoscope : " + coffret.state() + " salle " + coffret.room());
    }

    static ClicheData donnees() {
        return new ClicheData("Robin", 3, 1000L, List.of(new Mark("left_leg", Kind.FRACTURE, true),
                new Mark("head", Kind.OPEN_FRACTURE, false)));
    }

    static ItemStack cliche() {
        ItemStack pile = new ItemStack(HospitalRegistry.CLICHE.get());
        donnees().writeTo(pile);
        return pile;
    }

    static Optional<ClicheFrameEntity> cadre(GameTestHelper helper) {
        return ClicheService.frameAt(helper.getLevel(), helper.absolutePos(L));
    }

    static int clichesAuSol(GameTestHelper helper) {
        int total = 0;
        for (ItemEntity e : helper.getLevel().getEntitiesOfClass(ItemEntity.class,
                new AABB(helper.absolutePos(L)).inflate(3))) {
            if (e.getItem().is(HospitalRegistry.CLICHE.get())) {
                total += e.getItem().getCount();
            }
        }
        return total;
    }

    /** Debout devant le négatoscope, le regard vers lui (le nord) : le côté d'un bloc d'essai sans orientation. */
    private static JoueurDeTest devant(JoueurDeTest j) {
        j.joueur().setYRot(180f);
        j.joueur().setYHeadRot(180f);
        return j;
    }

    private static JoueurDeTest medecin(SoinsGameTests.Scene s, String nom) {
        return devant(StationsGameTests.joueur(s, nom, RoleBook.DOCTOR_ROLE_ID, new Vec3(4.5, 1, 4.5)));
    }

    private static JoueurDeTest citoyen(SoinsGameTests.Scene s, String nom) {
        return devant(StationsGameTests.joueur(s, nom, RoleBook.DEFAULT_ROLE_ID, new Vec3(4.5, 1, 4.5)));
    }

    private static void cliquer(GameTestHelper helper, JoueurDeTest j, ItemStack main) {
        StationsGameTests.clic(helper, j, L, main, false);
    }

    private static void attendreCadre(GameTestHelper helper, boolean present) {
        helper.assertTrue(cadre(helper).isPresent() == present, present ? "un cadre doit être posé" : "aucun cadre");
    }

    // --- les essais ---

    /** Le geste : le médecin, cliché en main, le pose sur le négatoscope vide ; il garde ses marques et regarde le sud. */
    @GameTest(template = "test/plancher", batch = LOT_POSE, timeoutTicks = 300)
    public static void onPoseUnClicheSurLeNegatoscopeVide(GameTestHelper helper) {
        SoinsGameTests.Scene scene = new SoinsGameTests.Scene(helper);
        CabinetBlockEntity coffret = salle(helper, true);
        JoueurDeTest med = medecin(scene, "ClPoseMed");
        helper.startSequence()
                .thenWaitUntil(() -> salleEnMarche(helper, coffret))
                .thenExecute(() -> {
                    attendreCadre(helper, false);
                    cliquer(helper, med, cliche());
                    attendreCadre(helper, true);
                    ClicheFrameEntity cadre = cadre(helper).orElseThrow();
                    helper.assertTrue(cadre.data().equals(Optional.of(donnees())),
                            "le cadre porte les marques du cliché : " + cadre.data());
                    helper.assertTrue(cadre.getDirection() == Direction.SOUTH, "il regarde le sud : " + cadre.getDirection());
                    helper.assertTrue(cadre.isPowered(), "alimenté dès la pose");
                    helper.assertTrue(med.joueur().getItemInHand(InteractionHand.MAIN_HAND).isEmpty(),
                            "le cliché a quitté la main du médecin");
                    helper.assertTrue(helper.getLevel().getEntitiesOfClass(ClicheFrameEntity.class,
                            new AABB(helper.absolutePos(L)).inflate(2)).size() == 1, "un seul cadre");
                })
                .thenSucceed();
    }

    /** La reprise : main vide, le cliché revient intact dans l'inventaire du médecin, le cadre part sans rien laisser au sol. */
    @GameTest(template = "test/plancher", batch = LOT_REPRISE, timeoutTicks = 300)
    public static void onLeReprendreMainVide(GameTestHelper helper) {
        SoinsGameTests.Scene scene = new SoinsGameTests.Scene(helper);
        CabinetBlockEntity coffret = salle(helper, true);
        JoueurDeTest med = medecin(scene, "ClRepMed");
        helper.startSequence()
                .thenWaitUntil(() -> salleEnMarche(helper, coffret))
                .thenExecute(() -> {
                    cliquer(helper, med, cliche());
                    attendreCadre(helper, true);
                    cliquer(helper, med, ItemStack.EMPTY);
                    attendreCadre(helper, false);
                    ItemStack repris = RadiographieGameTests.cliche(med.joueur());
                    helper.assertTrue(ClicheData.of(repris).equals(Optional.of(donnees())),
                            "le cliché repris a ses marques : " + repris.getTag());
                    helper.assertTrue(RadiographieGameTests.cliches(med.joueur()) == 1, "un seul cliché");
                    helper.assertTrue(clichesAuSol(helper) == 0, "rien au sol");
                })
                .thenExecuteAfter(10, () -> {
                    helper.assertTrue(RadiographieGameTests.cliches(med.joueur()) == 1, "toujours un seul cliché");
                    helper.assertTrue(clichesAuSol(helper) == 0, "toujours rien au sol");
                    attendreCadre(helper, false);
                })
                .thenSucceed();
    }

    /** Le bloc cassé rend le cliché au sol dans les ticks qui suivent (contrôle toutes les 5 ticks, pas toutes les 100). */
    @GameTest(template = "test/plancher", batch = LOT_CASSE, timeoutTicks = 300)
    public static void casserLeBlocRendLeCliche(GameTestHelper helper) {
        SoinsGameTests.Scene scene = new SoinsGameTests.Scene(helper);
        CabinetBlockEntity coffret = salle(helper, true);
        JoueurDeTest med = medecin(scene, "ClCasMed");
        helper.startSequence()
                .thenWaitUntil(() -> salleEnMarche(helper, coffret))
                .thenExecute(() -> {
                    cliquer(helper, med, cliche());
                    attendreCadre(helper, true);
                    helper.assertTrue(clichesAuSol(helper) == 0, "rien au sol tant que le bloc tient");
                })
                .thenExecuteAfter(30, () -> {
                    attendreCadre(helper, true);
                    helper.setBlock(L, Blocks.AIR);
                })
                .thenExecuteAfter(ClicheFrameEntity.CHECK_TICKS + 2, () -> {
                    attendreCadre(helper, false);
                    helper.assertTrue(clichesAuSol(helper) == 1, "le cliché est tombé : " + clichesAuSol(helper));
                    ItemStack tombe = helper.getLevel().getEntitiesOfClass(ItemEntity.class,
                            new AABB(helper.absolutePos(L)).inflate(3)).stream().map(ItemEntity::getItem)
                            .filter(p -> p.is(HospitalRegistry.CLICHE.get())).findFirst().orElse(ItemStack.EMPTY);
                    helper.assertTrue(ClicheData.of(tombe).equals(Optional.of(donnees())), "il garde ses marques");
                })
                .thenSucceed();
    }

    /** Sans courant l'image est éteinte ; le courant qui vient l'allume ; sans coffret elle s'éteint de nouveau. */
    @GameTest(template = "test/plancher", batch = LOT_COURANT, timeoutTicks = 500)
    public static void sansCourantLeClicheEstSombre(GameTestHelper helper) {
        SoinsGameTests.Scene scene = new SoinsGameTests.Scene(helper);
        CabinetBlockEntity coffret = salle(helper, false);
        JoueurDeTest med = medecin(scene, "ClCouMed");
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(coffret.state() == MachineState.NO_POWER
                        && StationsGameTests.dansLaSalle(helper, coffret, L), "coffret sans courant avec le négatoscope"))
                .thenExecute(() -> {
                    cliquer(helper, med, cliche());
                    attendreCadre(helper, true);
                    helper.assertTrue(!cadre(helper).orElseThrow().isPowered(), "sans courant : éteint");
                    for (int i = 0; i < 40; i++) {
                        coffret.energy().receiveEnergy(200, false);
                    }
                })
                .thenWaitUntil(() -> helper.assertTrue(cadre(helper).orElseThrow().isPowered(),
                        "le courant revient : le cadre s'allume"))
                .thenExecute(() -> helper.setBlock(C, Blocks.AIR))
                .thenWaitUntil(() -> helper.assertTrue(!cadre(helper).orElseThrow().isPowered(),
                        "le coffret disparaît : le cadre s'éteint"))
                .thenSucceed();
    }

    /** Un négatoscope imprimé (décor) ne reçoit rien (C8) ; le service le refuse aussi. */
    @GameTest(template = "test/plancher", batch = LOT_IMPRIME, timeoutTicks = 200)
    public static void unNegatoscopeImprimeNeLeRecoitPas(GameTestHelper helper) {
        SoinsGameTests.Scene scene = new SoinsGameTests.Scene(helper);
        CabinetBlockEntity coffret = salle(helper, true);
        BlockPos imprime = new BlockPos(6, 1, 2);
        helper.setBlock(imprime, RadiographieGameTests.regardant(negatoscopeImprime(), Direction.SOUTH));
        JoueurDeTest med = medecin(scene, "ClImpMed");
        helper.startSequence()
                .thenWaitUntil(() -> salleEnMarche(helper, coffret))
                .thenExecute(() -> {
                    StationsGameTests.clic(helper, med, imprime, cliche(), false);
                    helper.assertTrue(helper.getLevel().getEntitiesOfClass(ClicheFrameEntity.class,
                            new AABB(helper.absolutePos(imprime)).inflate(2)).isEmpty(), "aucun cadre sur le décor");
                    helper.assertTrue(ClicheService.place(med.joueur(), helper.getLevel(), helper.absolutePos(imprime))
                            == ClicheService.Result.NOT_A_LIGHT_BOX, "le service le refuse");
                    helper.assertTrue(ClicheService.frameAt(helper.getLevel(), helper.absolutePos(imprime)).isEmpty(),
                            "toujours aucun cadre");
                    // Témoin : le négatoscope vide, lui, le reçoit.
                    med.joueur().setItemInHand(InteractionHand.MAIN_HAND, cliche());
                    helper.assertTrue(ClicheService.place(med.joueur(), helper.getLevel(), helper.absolutePos(L))
                            == ClicheService.Result.DONE, "le négatoscope vide le reçoit (témoin)");
                })
                .thenSucceed();
    }

    /** F4 : le cadre se sauvegarde et se relit, tient plus de 100 ticks, et ses données partent aux clients qui le suivent. */
    @GameTest(template = "test/plancher", batch = LOT_RELECTURE, timeoutTicks = 500)
    public static void leClicheSurvitAuRechargement(GameTestHelper helper) {
        SoinsGameTests.Scene scene = new SoinsGameTests.Scene(helper);
        CabinetBlockEntity coffret = salle(helper, true);
        JoueurDeTest med = medecin(scene, "ClRelMed");
        helper.startSequence()
                .thenWaitUntil(() -> salleEnMarche(helper, coffret))
                .thenExecute(() -> {
                    cliquer(helper, med, cliche());
                    attendreCadre(helper, true);
                    ClicheFrameEntity cadre = cadre(helper).orElseThrow();
                    CompoundTag nbt = new CompoundTag();
                    cadre.save(nbt);
                    Entity relue = EntityType.create(nbt, helper.getLevel()).orElse(null);
                    helper.assertTrue(relue instanceof ClicheFrameEntity f
                            && f.getPos().equals(cadre.getPos()) && f.getDirection() == Direction.SOUTH
                            && f.data().equals(Optional.of(donnees())), "relu à l'identique : " + nbt);
                    boolean partent = cadre.getEntityData().getNonDefaultValues() != null
                            && cadre.getEntityData().getNonDefaultValues().stream()
                            .anyMatch(v -> v.value() instanceof ItemStack p && ClicheData.of(p).isPresent());
                    helper.assertTrue(partent, "l'image fait partie des données envoyées aux clients");
                    helper.assertTrue(cadre.getAddEntityPacket() != null, "paquet d'ajout");
                })
                .thenExecuteAfter(120, () -> {
                    attendreCadre(helper, true);
                    helper.assertTrue(cadre(helper).orElseThrow().survives(), "tient toujours");
                    helper.assertTrue(clichesAuSol(helper) == 0, "rien n'est tombé");
                })
                .thenSucceed();
    }

    /** Lecture libre : un citoyen lit son cliché en main, mais ne le pose pas et ne le reprend pas. */
    @GameTest(template = "test/plancher", batch = LOT_CITOYEN, timeoutTicks = 300)
    public static void unCitoyenPeutLeLireMaisPasLePoserOuLePrendre(GameTestHelper helper) {
        SoinsGameTests.Scene scene = new SoinsGameTests.Scene(helper);
        CabinetBlockEntity coffret = salle(helper, true);
        JoueurDeTest cit = citoyen(scene, "ClCit");
        JoueurDeTest med = medecin(scene, "ClCitMed");
        helper.startSequence()
                .thenWaitUntil(() -> salleEnMarche(helper, coffret))
                .thenExecute(() -> {
                    cit.clesRecues();
                    cliquer(helper, cit, cliche());
                    attendreCadre(helper, false);
                    helper.assertTrue(cit.clesRecues().contains("message.oneforallsurvival.hospital.doctor_only"),
                            "un citoyen ne pose pas : message « médecin seulement »");
                    helper.assertTrue(ClicheData.of(cit.joueur().getItemInHand(InteractionHand.MAIN_HAND)).isPresent(),
                            "il garde son cliché");
                    helper.assertTrue(ClicheService.place(cit.joueur(), helper.getLevel(), helper.absolutePos(L))
                            == ClicheService.Result.NO_ROLE, "le service le refuse aussi");
                    // Lire son cliché en main : libre, rien n'est refusé.
                    cit.clesRecues();
                    var lecture = cit.joueur().getItemInHand(InteractionHand.MAIN_HAND).use(helper.getLevel(), cit.joueur(),
                            InteractionHand.MAIN_HAND);
                    helper.assertTrue(lecture.getResult().consumesAction(), "le clic droit dans le vide lit le cliché");
                    helper.assertTrue(cit.clesRecues().isEmpty(), "aucun refus pour la lecture : " + cit.clesRecues());
                    // Le médecin le pose ; le citoyen voit les mêmes marques et ne le reprend pas.
                    cliquer(helper, med, cliche());
                    attendreCadre(helper, true);
                    helper.assertTrue(cadre(helper).orElseThrow().data().equals(Optional.of(donnees())),
                            "tout le monde lit les mêmes marques");
                    cit.clesRecues();
                    cliquer(helper, cit, ItemStack.EMPTY);
                    attendreCadre(helper, true);
                    helper.assertTrue(cit.clesRecues().contains("message.oneforallsurvival.hospital.doctor_only"),
                            "un citoyen ne reprend pas : message");
                    helper.assertTrue(RadiographieGameTests.cliches(cit.joueur()) == 0, "rien dans ses mains");
                    helper.assertTrue(ClicheService.take(cit.joueur(), helper.getLevel(), helper.absolutePos(L))
                            == ClicheService.Result.NO_ROLE, "le service refuse la reprise");
                    attendreCadre(helper, true);
                })
                .thenSucceed();
    }

    /** Un cliché sans image n'est pas posé : le médecin en est averti et le garde. */
    @GameTest(template = "test/plancher", batch = LOT_VIERGE, timeoutTicks = 200)
    public static void unClicheViergeNEstPasPose(GameTestHelper helper) {
        SoinsGameTests.Scene scene = new SoinsGameTests.Scene(helper);
        CabinetBlockEntity coffret = salle(helper, true);
        JoueurDeTest med = medecin(scene, "ClVieMed");
        helper.startSequence()
                .thenWaitUntil(() -> salleEnMarche(helper, coffret))
                .thenExecute(() -> {
                    med.clesRecues();
                    cliquer(helper, med, new ItemStack(HospitalRegistry.CLICHE.get()));
                    attendreCadre(helper, false);
                    helper.assertTrue(med.clesRecues().contains("message.oneforallsurvival.cliche.blank"),
                            "message « cliché vierge »");
                    helper.assertTrue(med.joueur().getItemInHand(InteractionHand.MAIN_HAND).is(HospitalRegistry.CLICHE.get()),
                            "il garde le cliché");
                    // Un autre objet en main ne pose rien et ne dit rien.
                    cliquer(helper, med, new ItemStack(net.minecraft.world.item.Items.STICK));
                    attendreCadre(helper, false);
                    helper.assertTrue(med.clesRecues().isEmpty(), "silence pour un autre objet");
                })
                .thenSucceed();
    }
}
