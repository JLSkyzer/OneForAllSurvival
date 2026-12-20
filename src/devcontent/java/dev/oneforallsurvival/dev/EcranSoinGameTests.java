package dev.oneforallsurvival.dev;

import dev.oneforallsurvival.medical.CarePackets;
import dev.oneforallsurvival.medical.FirstAidBody;
import dev.oneforallsurvival.medical.PartState;
import dev.oneforallsurvival.medical.TreatmentService;
import dev.oneforallsurvival.role.RoleBook;
import ichttt.mods.firstaid.api.enums.EnumPlayerPart;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * Ce que le serveur dit à l'écran de soin (lot M1, tâche 4) : un objet sans soin chiffré ne fait pas choisir de partie
 * (le serveur lance le soin seul) ; les parties grisées sont exactement celles que le serveur refuserait ; un choix
 * refusé ferme l'écran ; la liste des objets que le mod reprend arrive au client dès l'entrée en jeu ; l'objet rendu
 * après usage (seringue vide, flacon) revient au soignant, ou tombe à ses pieds si son sac est plein. Objet d'essai
 * {@code oneforallsurvival:test_effect} : premier secours sans soin, Vitesse 200 tics, rend une bouteille.
 */
@GameTestHolder("oneforallsurvival")
@PrefixGameTestTemplate(false)
public final class EcranSoinGameTests {

    private static final String LOT = "medecin_ecran";
    static final ResourceLocation TEST_EFFECT = new ResourceLocation("oneforallsurvival", "test_effect");
    private static final ResourceLocation TEST_FIRST_AID = SoinsGameTests.TEST_FIRST_AID;
    private static final ResourceLocation TEST_MEDICAL = new ResourceLocation("oneforallsurvival", "test_medical");

    private EcranSoinGameTests() {}

    @AfterBatch(batch = LOT)
    public static void apres(ServerLevel level) {
        SoinsGameTests.apres(level);
    }

    private static int compte(ServerPlayer p, Item item) {
        return p.getInventory().countItem(item);
    }

    private static long cles(JoueurDeTest j, String cle) {
        return j.clesRecues().stream().filter(("message.oneforallsurvival.care." + cle)::equals).count();
    }

    private static int masque(EnumPlayerPart... parts) {
        int m = 0;
        for (EnumPlayerPart p : parts) {
            m |= 1 << p.ordinal();
        }
        return m;
    }

    /** Ouvre le soin sur soi avec une pile neuve de {@code objet} et rend l'ouverture reçue. */
    private static CarePackets.Open ouvrirSurSoi(GameTestHelper helper, JoueurDeTest j, ResourceLocation objet, int n) {
        ServerPlayer p = j.joueur();
        SoinsReservesGameTests.enMain(p, SoinsReservesGameTests.pile(objet, n));
        j.soinsOuvertsRecus();
        SoinsReservesGameTests.utiliser(p);
        List<CarePackets.Open> ouverts = j.soinsOuvertsRecus();
        helper.assertTrue(ouverts.size() == 1 && ouverts.get(0).patient().equals(j.uuid()),
                "soin ouvert sur soi : " + ouverts);
        return ouverts.get(0);
    }

    /**
     * Un objet sans soin chiffré, sur soi : l'ouverture ne fait choisir aucune partie, le soin part aussitôt (sans
     * paquet de choix), aucune partie ne bouge ; à la fin l'effet est donné, un exemplaire consommé, la bouteille rendue.
     */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 200)
    public static void unObjetSansSoinChiffreSeDonneSansChoix(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        JoueurDeTest j = s.joueur("ec_j", RoleBook.DEFAULT_ROLE_ID, new Vec3(3.5, 1, 3.5));
        AtomicReference<List<PartState>> avant = new AtomicReference<>();
        helper.startSequence()
                .thenExecute(() -> {
                    FirstAidBody.set(j.joueur(), EnumPlayerPart.LEFT_ARM, 1f);
                    avant.set(FirstAidBody.parts(j.joueur()));
                    CarePackets.Open o = ouvrirSurSoi(helper, j, TEST_EFFECT, 3);
                    helper.assertTrue(!o.choosePart() && o.blocked() == 0,
                            "aucune partie à choisir, aucune grisée : " + o);
                    List<CarePackets.Progress> av = j.soinsAvancesRecus();
                    helper.assertTrue(av.size() == 1 && av.get(0).status() == CarePackets.Status.RUNNING
                            && av.get(0).total() == 20, "le soin part seul : " + av);
                    helper.assertTrue(TreatmentService.running(j.uuid()).isPresent(), "soin en cours");
                    helper.assertTrue(!j.joueur().isUsingItem(), "l'objet ne commence pas son usage");
                    helper.assertTrue(j.joueur().getMainHandItem().getCount() == 3, "rien de consommé au début");
                })
                .thenWaitUntil(() -> helper.assertTrue(TreatmentService.running(j.uuid()).isEmpty(), "soin fini"))
                .thenExecute(() -> {
                    try {
                        ServerPlayer p = j.joueur();
                        helper.assertTrue(p.hasEffect(MobEffects.MOVEMENT_SPEED), "Vitesse donnée");
                        helper.assertTrue(FirstAidBody.parts(p).equals(avant.get()),
                                "aucune partie ne bouge : " + FirstAidBody.parts(p));
                        helper.assertTrue(p.getMainHandItem().getCount() == 2, "un exemplaire consommé");
                        helper.assertTrue(compte(p, Items.GLASS_BOTTLE) == 1,
                                "la bouteille est rendue : " + compte(p, Items.GLASS_BOTTLE));
                        helper.assertTrue(cles(j, "done_whole") == 1, "fin sans partie nommée");
                    } finally {
                        s.ranger();
                    }
                })
                .thenSucceed();
    }

    /** Le même objet sur un autre joueur (accroupi, regard) : l'effet va au patient, pas au soignant. */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 200)
    public static void unObjetSansSoinChiffreSurUnAutre(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        JoueurDeTest soignant = s.joueur("ec_s", RoleBook.DEFAULT_ROLE_ID, new Vec3(2.5, 1, 3.5));
        JoueurDeTest patient = s.joueur("ec_p", RoleBook.DEFAULT_ROLE_ID, new Vec3(4.5, 1, 3.5));
        helper.startSequence()
                .thenExecute(() -> {
                    ServerPlayer p = soignant.joueur();
                    SoinsReservesGameTests.enMain(p, SoinsReservesGameTests.pile(TEST_EFFECT, 2));
                    p.setShiftKeyDown(true);
                    SoinsReservesGameTests.regarder(p, patient.joueur());
                    soignant.soinsOuvertsRecus();
                    SoinsReservesGameTests.utiliser(p);
                    List<CarePackets.Open> ouverts = soignant.soinsOuvertsRecus();
                    helper.assertTrue(ouverts.size() == 1 && ouverts.get(0).patient().equals(patient.uuid())
                            && !ouverts.get(0).choosePart(), "ouvert sur l'autre, sans choix : " + ouverts);
                    helper.assertTrue(TreatmentService.running(soignant.uuid()).isPresent(), "le soin part seul");
                })
                .thenWaitUntil(() -> helper.assertTrue(TreatmentService.running(soignant.uuid()).isEmpty(),
                        "soin fini"))
                .thenExecute(() -> {
                    try {
                        helper.assertTrue(patient.joueur().hasEffect(MobEffects.MOVEMENT_SPEED), "Vitesse au patient");
                        helper.assertTrue(!soignant.joueur().hasEffect(MobEffects.MOVEMENT_SPEED),
                                "rien au soignant");
                        helper.assertTrue(compte(soignant.joueur(), Items.GLASS_BOTTLE) == 1,
                                "la bouteille revient au soignant");
                    } finally {
                        s.ranger();
                    }
                })
                .thenSucceed();
    }

    /** Sac plein : l'objet rendu tombe aux pieds du soignant, rien ne se perd. */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 200)
    public static void lObjetRenduTombeSiLeSacEstPlein(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        JoueurDeTest j = s.joueur("ec_plein", RoleBook.DEFAULT_ROLE_ID, new Vec3(3.5, 1, 3.5));
        AABB boite = new AABB(helper.absolutePos(BlockPos.ZERO), helper.absolutePos(new BlockPos(8, 5, 8)));
        helper.startSequence()
                .thenExecute(() -> {
                    ServerPlayer p = j.joueur();
                    Inventory sac = p.getInventory();
                    for (int i = 0; i < sac.items.size(); i++) {
                        sac.items.set(i, new ItemStack(Items.DIRT, 64));
                    }
                    ouvrirSurSoi(helper, j, TEST_EFFECT, 2);
                })
                .thenWaitUntil(() -> helper.assertTrue(TreatmentService.running(j.uuid()).isEmpty(), "soin fini"))
                .thenExecute(() -> {
                    try {
                        helper.assertTrue(compte(j.joueur(), Items.GLASS_BOTTLE) == 0, "sac plein : pas dans le sac");
                        List<ItemEntity> sol = helper.getLevel().getEntitiesOfClass(ItemEntity.class, boite,
                                e -> e.getItem().is(Items.GLASS_BOTTLE));
                        helper.assertTrue(sol.size() == 1 && sol.get(0).getItem().getCount() == 1,
                                "la bouteille tombe aux pieds : " + sol);
                        sol.forEach(ItemEntity::discard);
                    } finally {
                        s.ranger();
                    }
                })
                .thenSucceed();
    }

    /**
     * Les parties grisées de l'ouverture sont exactement celles que le serveur refuse ({@code no_need}) : plafond de 50 %
     * dépassé (bras gauche à 3 sur 4, torse à 4,5 sur 6) et partie pleine (jambe droite) ; les autres partent.
     */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 200)
    public static void lesPartiesGriseesSontCellesQueLeServeurRefuse(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            JoueurDeTest j = s.joueur("ec_gris", RoleBook.DEFAULT_ROLE_ID, new Vec3(3.5, 1, 3.5));
            ServerPlayer p = j.joueur();
            for (EnumPlayerPart part : EnumPlayerPart.VALUES) {
                FirstAidBody.set(p, part, 1f);
            }
            FirstAidBody.set(p, EnumPlayerPart.LEFT_ARM, 3f);
            FirstAidBody.set(p, EnumPlayerPart.BODY, 4.5f);
            FirstAidBody.set(p, EnumPlayerPart.RIGHT_LEG, 4f);
            int attendu = masque(EnumPlayerPart.LEFT_ARM, EnumPlayerPart.BODY, EnumPlayerPart.RIGHT_LEG);
            CarePackets.Open o = ouvrirSurSoi(helper, j, TEST_FIRST_AID, 2);
            helper.assertTrue(o.choosePart(), "un soin chiffré fait choisir une partie");
            helper.assertTrue(o.blocked() == attendu, "grisées : " + Integer.toBinaryString(o.blocked()) + ", attendu "
                    + Integer.toBinaryString(attendu));
            for (EnumPlayerPart part : EnumPlayerPart.VALUES) {
                CarePackets.Open again = ouvrirSurSoi(helper, j, TEST_FIRST_AID, 2);
                j.clesRecues();
                boolean parti = TreatmentService.choose(p, j.uuid(), part, InteractionHand.MAIN_HAND, TEST_FIRST_AID);
                helper.assertTrue(parti == !again.isBlocked(part), part + " : choix " + parti + ", grisée "
                        + again.isBlocked(part));
                if (parti) {
                    j.envoyer(CarePackets.Choose.giveUp(j.uuid(), InteractionHand.MAIN_HAND, TEST_FIRST_AID));
                    helper.assertTrue(TreatmentService.running(j.uuid()).isEmpty(), "renoncé");
                } else {
                    helper.assertTrue(cles(j, "no_need") == 1, part + " : « n'apporterait rien »");
                }
            }
            helper.assertTrue(p.getMainHandItem().getCount() == 2, "rien de consommé");
            helper.succeed();
        } finally {
            s.ranger();
        }
    }

    /** Un choix que le serveur refuse (partie pleine, aucune ouverture) répond « refusé » : l'écran se ferme. */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 200)
    public static void unChoixRefuseFermeLEcran(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            JoueurDeTest j = s.joueur("ec_ref", RoleBook.DEFAULT_ROLE_ID, new Vec3(3.5, 1, 3.5));
            FirstAidBody.set(j.joueur(), EnumPlayerPart.LEFT_ARM, 4f);
            ouvrirSurSoi(helper, j, TEST_FIRST_AID, 2);
            j.soinsAvancesRecus();
            j.envoyer(new CarePackets.Choose(j.uuid(), EnumPlayerPart.LEFT_ARM, InteractionHand.MAIN_HAND,
                    TEST_FIRST_AID));
            List<CarePackets.Progress> av = j.soinsAvancesRecus();
            helper.assertTrue(av.size() == 1 && av.get(0).status() == CarePackets.Status.REFUSED
                    && av.get(0).part() == EnumPlayerPart.LEFT_ARM, "partie pleine : refusé : " + av);
            j.envoyer(new CarePackets.Choose(j.uuid(), EnumPlayerPart.HEAD, InteractionHand.MAIN_HAND,
                    TEST_FIRST_AID));
            av = j.soinsAvancesRecus();
            helper.assertTrue(av.size() == 1 && av.get(0).status() == CarePackets.Status.REFUSED,
                    "plus d'ouverture : refusé : " + av);
            helper.assertTrue(TreatmentService.running(j.uuid()).isEmpty(), "aucun soin");
            helper.succeed();
        } finally {
            s.ranger();
        }
    }

    /**
     * À l'entrée en jeu, le client reçoit les objets que le mod reprend : sur soi, ceux à chemin propre (objets d'essai,
     * pas le pansement de First Aid, qui garde son écran) ; sur un autre, aussi les objets de First Aid qui soignent
     * (pas la morphine de First Aid, sans soin).
     */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void laListeDesObjetsReprisArriveALEntree(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        try {
            JoueurDeTest j = s.joueur("ec_liste", RoleBook.DEFAULT_ROLE_ID, new Vec3(3.5, 1, 3.5));
            List<CarePackets.Takeover> recues = j.reprisesRecues();
            helper.assertTrue(recues.size() == 1, "une liste à l'entrée : " + recues.size());
            CarePackets.Takeover t = recues.get(0);
            ResourceLocation bandage = new ResourceLocation("firstaid", "bandage");
            ResourceLocation morphine = new ResourceLocation("firstaid", "morphine");
            helper.assertTrue(t.self().containsAll(List.of(TEST_FIRST_AID, TEST_MEDICAL, TEST_EFFECT))
                    && !t.self().contains(bandage), "sur soi : " + t.self());
            helper.assertTrue(t.others().containsAll(List.of(TEST_FIRST_AID, TEST_MEDICAL, TEST_EFFECT, bandage))
                    && !t.others().contains(morphine), "sur un autre : " + t.others());
            helper.succeed();
        } finally {
            s.ranger();
        }
    }

    /**
     * Avec le pack : une vraie seringue de Medical Remedies (stimpack, médecin) rend sa seringue vide, comme dans le mod
     * d'origine.
     */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 200)
    public static void uneSeringueRendSaSeringueVide(GameTestHelper helper) {
        if (!ModList.get().isLoaded("marbledsfirstaid")) {
            helper.succeed();
            return;
        }
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        JoueurDeTest j = s.joueur("ec_doc", RoleBook.DOCTOR_ROLE_ID, new Vec3(3.5, 1, 3.5));
        ResourceLocation stimpack = new ResourceLocation("marbledsfirstaid", "stimpack");
        Item seringue = ForgeRegistries.ITEMS.getValue(new ResourceLocation("marbledsfirstaid", "syringe"));
        helper.startSequence()
                .thenExecute(() -> {
                    FirstAidBody.set(j.joueur(), EnumPlayerPart.LEFT_ARM, 1f);
                    CarePackets.Open o = ouvrirSurSoi(helper, j, stimpack, 1);
                    helper.assertTrue(o.choosePart(), "stimpack : soin chiffré, une partie à choisir");
                    helper.assertTrue(TreatmentService.choose(j.joueur(), j.uuid(), EnumPlayerPart.LEFT_ARM,
                            InteractionHand.MAIN_HAND, stimpack), "le soin part");
                })
                .thenWaitUntil(() -> helper.assertTrue(TreatmentService.running(j.uuid()).isEmpty(), "soin fini"))
                .thenExecute(() -> {
                    try {
                        ServerPlayer p = j.joueur();
                        helper.assertTrue(compte(p, ForgeRegistries.ITEMS.getValue(stimpack)) == 0, "stimpack usé");
                        helper.assertTrue(compte(p, seringue) == 1, "seringue vide rendue : " + compte(p, seringue));
                    } finally {
                        s.ranger();
                    }
                })
                .thenSucceed();
    }

    /** Avec le pack : le collyre (premier secours sans soin chiffré) part sans choix et rend son flacon. */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 200)
    public static void leCollyrePartSansChoixEtRendSonFlacon(GameTestHelper helper) {
        if (!ModList.get().isLoaded("marbledsfirstaid")) {
            helper.succeed();
            return;
        }
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        JoueurDeTest j = s.joueur("ec_col", RoleBook.DEFAULT_ROLE_ID, new Vec3(3.5, 1, 3.5));
        ResourceLocation collyre = new ResourceLocation("marbledsfirstaid", "eye_drops");
        Item flacon = ForgeRegistries.ITEMS.getValue(new ResourceLocation("marbledsfirstaid", "medicine_bottle"));
        helper.startSequence()
                .thenExecute(() -> {
                    CarePackets.Open o = ouvrirSurSoi(helper, j, collyre, 1);
                    helper.assertTrue(!o.choosePart(), "collyre : aucune partie à choisir");
                    helper.assertTrue(!j.joueur().isUsingItem(), "Medical Remedies ne commence pas son usage");
                    helper.assertTrue(TreatmentService.running(j.uuid()).isPresent(), "le soin part seul");
                })
                .thenWaitUntil(() -> helper.assertTrue(TreatmentService.running(j.uuid()).isEmpty(), "soin fini"))
                .thenExecute(() -> {
                    try {
                        ServerPlayer p = j.joueur();
                        helper.assertTrue(p.hasEffect(MobEffects.NIGHT_VISION), "Vision nocturne donnée");
                        helper.assertTrue(compte(p, ForgeRegistries.ITEMS.getValue(collyre)) == 0, "collyre usé");
                        helper.assertTrue(compte(p, flacon) == 1, "flacon rendu : " + compte(p, flacon));
                    } finally {
                        s.ranger();
                    }
                })
                .thenSucceed();
    }
}
