package dev.oneforallsurvival.dev;

import com.mojang.authlib.GameProfile;
import dev.oneforallsurvival.medical.CareGate;
import dev.oneforallsurvival.medical.CareItem;
import dev.oneforallsurvival.medical.CareItems;
import dev.oneforallsurvival.medical.CareLevel;
import dev.oneforallsurvival.medical.MedicalConfig;
import dev.oneforallsurvival.role.RoleBook;
import dev.oneforallsurvival.role.RoleGate;
import dev.oneforallsurvival.role.RoleSavedData;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.ForgeHooks;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * Deux niveaux de soin (lot M1, tâche 2) : un objet de soin médical ne sert qu'au médecin, sur soi comme sur un autre
 * joueur ; les premiers secours et le soin d'un animal restent libres. Les objets d'essai ({@link TestCareItem})
 * consomment un exemplaire à chaque geste : une pile intacte prouve que la réserve a arrêté le geste avant l'objet.
 */
@GameTestHolder("oneforallsurvival")
@PrefixGameTestTemplate(false)
public final class SoinsReservesGameTests {

    private static final String LOT = "medecin_reserve";
    private static final ResourceLocation TEST_MEDICAL = new ResourceLocation("oneforallsurvival", "test_medical");
    private static final ResourceLocation TEST_FIRST_AID = new ResourceLocation("oneforallsurvival", "test_first_aid");

    private static final List<Runnable> A_RENDRE = new ArrayList<>();

    private SoinsReservesGameTests() {}

    @AfterBatch(batch = LOT)
    public static void apres(ServerLevel level) {
        ranger();
    }

    static void ranger() {
        for (int i = A_RENDRE.size() - 1; i >= 0; i--) {
            A_RENDRE.get(i).run();
        }
        A_RENDRE.clear();
    }

    /** Un joueur d'essai au rôle donné, à cette place, rendu citoyen et déconnecté au rangement. */
    static JoueurDeTest joueur(GameTestHelper helper, String nom, String role, Vec3 place) {
        MinecraftServer serveur = helper.getLevel().getServer();
        String suffixe = Long.toString(System.nanoTime(), 36);
        JoueurDeTest j = JoueurDeTest.rejoindre(helper.getLevel(),
                nom + "_" + suffixe.substring(Math.max(0, suffixe.length() - 5)), helper.absoluteVec(place));
        UUID uuid = j.uuid();
        RoleSavedData.get(serveur).book().assign(uuid, role);
        A_RENDRE.add(() -> {
            if (j.connecte()) {
                j.quitter();
            }
            RoleSavedData.get(serveur).book().assign(uuid, RoleBook.DEFAULT_ROLE_ID);
        });
        return j;
    }

    static ItemStack pile(ResourceLocation id, int n) {
        return new ItemStack(ForgeRegistries.ITEMS.getValue(id), n);
    }

    static void enMain(Player p, ItemStack pile) {
        p.setItemInHand(InteractionHand.MAIN_HAND, pile);
    }

    /** Clic droit dans le vide (ou sur ce que le joueur regarde, pour les objets qui visent) : le chemin du paquet. */
    static InteractionResult utiliser(ServerPlayer p) {
        return p.gameMode.useItem(p, p.serverLevel(), p.getMainHandItem(), InteractionHand.MAIN_HAND);
    }

    static void regarder(Player p, Entity cible) {
        p.lookAt(EntityAnchorArgument.Anchor.EYES, cible.getBoundingBox().getCenter());
    }

    private static long compte(List<String> cles) {
        return cles.stream().filter(RoleGate.DOCTOR_ONLY_KEY::equals).count();
    }

    /** Les tags et les données sont chargés : niveau, valeurs, plafond par défaut ; un objet ordinaire n'est pas un soin. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void lesDonneesDeSoinSontChargees(GameTestHelper helper) {
        CareItem medical = CareItems.get(pile(TEST_MEDICAL, 1)).orElseThrow();
        helper.assertTrue(medical.level() == CareLevel.MEDICAL, "objet d'essai médical : " + medical);
        helper.assertTrue(medical.heal() == 4f && medical.useTicks() == 20 && medical.ownFlow()
                && medical.capFraction() == 1f && medical.effects().size() == 1, "valeurs lues : " + medical);
        CareItem premier = CareItems.get(pile(TEST_FIRST_AID, 1)).orElseThrow();
        helper.assertTrue(premier.level() == CareLevel.FIRST_AID, "objet d'essai de premiers secours : " + premier);
        helper.assertTrue(premier.capFraction() == MedicalConfig.firstAidCap(), "plafond du réglage : " + premier);
        helper.assertTrue(CareItems.get(new ItemStack(Items.APPLE)).isEmpty(), "une pomme n'est pas un soin");
        helper.assertTrue(CareItems.get(ItemStack.EMPTY).isEmpty(), "main vide : rien");
        // First Aid est obligatoire : ses objets sont classés dans les deux passes.
        CareItem morphine = CareItems.get(pile(new ResourceLocation("firstaid", "morphine"), 1)).orElseThrow();
        helper.assertTrue(morphine.level() == CareLevel.MEDICAL && !morphine.ownFlow(), "morphine de First Aid : " + morphine);
        CareItem bandage = CareItems.get(pile(new ResourceLocation("firstaid", "bandage"), 1)).orElseThrow();
        helper.assertTrue(bandage.level() == CareLevel.FIRST_AID && bandage.heal() == 4f, "bandage de First Aid : " + bandage);
        helper.succeed();
    }

    /** Un citoyen, en survie comme en créatif, ne se pique pas : pile intacte, un refus, dit une fois. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void unCitoyenNePiquePasSurLuiMeme(GameTestHelper helper) {
        try {
            JoueurDeTest citoyen = joueur(helper, "sr_c", RoleBook.DEFAULT_ROLE_ID, new Vec3(1.5, 1, 1.5));
            ServerPlayer p = citoyen.joueur();
            enMain(p, pile(TEST_MEDICAL, 3));
            citoyen.clesRecues();
            InteractionResult r = utiliser(p);
            helper.assertTrue(r == InteractionResult.FAIL, "geste refusé : " + r);
            helper.assertTrue(p.getMainHandItem().getCount() == 3, "pile intacte : " + p.getMainHandItem());
            helper.assertTrue(compte(citoyen.clesRecues()) == 1, "un refus, dit une fois");

            p.setGameMode(GameType.CREATIVE);
            InteractionResult creatif = utiliser(p);
            helper.assertTrue(creatif == InteractionResult.FAIL, "créatif : refusé aussi : " + creatif);
            helper.succeed();
        } finally {
            ranger();
        }
    }

    /**
     * Accroupi et tourné vers un autre joueur, un citoyen ne le pique pas : clic sur le joueur puis usage de l'objet
     * (les deux paquets d'un même clic), et coup porté : pile intacte, un seul message pour le clic.
     */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void unCitoyenNePiquePasUnAutre(GameTestHelper helper) {
        try {
            JoueurDeTest citoyen = joueur(helper, "sr_c", RoleBook.DEFAULT_ROLE_ID, new Vec3(1.5, 1, 1.5));
            JoueurDeTest patient = joueur(helper, "sr_p", RoleBook.DEFAULT_ROLE_ID, new Vec3(3.5, 1, 1.5));
            ServerPlayer p = citoyen.joueur();
            p.setShiftKeyDown(true);
            regarder(p, patient.joueur());
            enMain(p, pile(TEST_MEDICAL, 3));
            citoyen.clesRecues();
            InteractionResult surLui = p.interactOn(patient.joueur(), InteractionHand.MAIN_HAND);
            InteractionResult usage = utiliser(p);
            helper.assertTrue(surLui == InteractionResult.FAIL && usage == InteractionResult.FAIL,
                    "clic refusé : " + surLui + ", " + usage);
            helper.assertTrue(p.getMainHandItem().getCount() == 3, "pile intacte : " + p.getMainHandItem());
            helper.assertTrue(compte(citoyen.clesRecues()) == 1, "un refus pour un clic");
            helper.assertTrue(!ForgeHooks.onPlayerAttackTarget(p, patient.joueur()), "coup de seringue refusé");
            helper.assertTrue(p.getMainHandItem().getCount() == 3, "pile intacte après le coup");
            helper.succeed();
        } finally {
            ranger();
        }
    }

    /**
     * Un citoyen pose un premier secours sur un autre joueur et sur lui-même : sans refus, le soin ciblé s'ouvre (tâche
     * 3 : le mod prend le soin sur un joueur ; rien n'est consommé avant la fin du soin). Le clic sur le joueur puis
     * l'usage de l'objet, deux paquets d'un même clic, n'ouvrent qu'un soin.
     */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void unCitoyenPoseUnPansementSurUnAutre(GameTestHelper helper) {
        try {
            JoueurDeTest citoyen = joueur(helper, "sr_c", RoleBook.DEFAULT_ROLE_ID, new Vec3(1.5, 1, 1.5));
            JoueurDeTest patient = joueur(helper, "sr_p", RoleBook.DEFAULT_ROLE_ID, new Vec3(3.5, 1, 1.5));
            ServerPlayer p = citoyen.joueur();
            p.setShiftKeyDown(true);
            regarder(p, patient.joueur());
            enMain(p, pile(TEST_FIRST_AID, 3));
            citoyen.clesRecues();
            citoyen.soinsOuvertsRecus();
            p.interactOn(patient.joueur(), InteractionHand.MAIN_HAND);
            utiliser(p);
            var ouverts = citoyen.soinsOuvertsRecus();
            helper.assertTrue(ouverts.size() == 1 && ouverts.get(0).patient().equals(patient.uuid()),
                    "un soin ouvert sur l'autre : " + ouverts);
            p.setShiftKeyDown(false);
            utiliser(p);
            ouverts = citoyen.soinsOuvertsRecus();
            helper.assertTrue(ouverts.size() == 1 && ouverts.get(0).patient().equals(citoyen.uuid()),
                    "un soin ouvert sur soi : " + ouverts);
            helper.assertTrue(p.getMainHandItem().getCount() == 3, "rien de consommé à l'ouverture : "
                    + p.getMainHandItem());
            helper.assertTrue(compte(citoyen.clesRecues()) == 0, "aucun refus");
            helper.succeed();
        } finally {
            ranger();
        }
    }

    /** Le médecin se pique, pique un autre joueur et peut le prélever : le soin s'ouvre à chaque fois, sans message. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void leMedecinPique(GameTestHelper helper) {
        try {
            JoueurDeTest medecin = joueur(helper, "sr_m", RoleBook.DOCTOR_ROLE_ID, new Vec3(1.5, 1, 1.5));
            JoueurDeTest patient = joueur(helper, "sr_p", RoleBook.DEFAULT_ROLE_ID, new Vec3(3.5, 1, 1.5));
            ServerPlayer p = medecin.joueur();
            helper.assertTrue(!p.hasPermissions(2), "le médecin d'essai n'est pas de l'équipe");
            enMain(p, pile(TEST_MEDICAL, 3));
            medecin.clesRecues();
            medecin.soinsOuvertsRecus();
            InteractionResult surSoi = utiliser(p);
            helper.assertTrue(surSoi == InteractionResult.CONSUME && medecin.soinsOuvertsRecus().size() == 1,
                    "piqûre sur soi : soin ouvert (" + surSoi + ")");
            p.setShiftKeyDown(true);
            regarder(p, patient.joueur());
            p.interactOn(patient.joueur(), InteractionHand.MAIN_HAND);
            var ouverts = medecin.soinsOuvertsRecus();
            helper.assertTrue(ouverts.size() == 1 && ouverts.get(0).patient().equals(patient.uuid()),
                    "piqûre sur l'autre : soin ouvert " + ouverts);
            helper.assertTrue(p.getMainHandItem().getCount() == 3, "rien de consommé : " + p.getMainHandItem());
            helper.assertTrue(ForgeHooks.onPlayerAttackTarget(p, patient.joueur()), "le médecin peut prélever");
            helper.assertTrue(compte(medecin.clesRecues()) == 0, "aucun refus");
            helper.assertTrue(CareGate.mayUse(p, CareItems.get(pile(TEST_MEDICAL, 1)).orElseThrow()), "mayUse : oui");
            helper.succeed();
        } finally {
            ranger();
        }
    }

    /** Un faux joueur (déployeur) au nom du médecin ne pique ni lui-même ni un joueur, et ne pose pas de premier secours. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void unDeployeurNePiquePas(GameTestHelper helper) {
        try {
            JoueurDeTest medecin = joueur(helper, "sr_m", RoleBook.DOCTOR_ROLE_ID, new Vec3(1.5, 1, 1.5));
            JoueurDeTest patient = joueur(helper, "sr_p", RoleBook.DEFAULT_ROLE_ID, new Vec3(3.5, 1, 1.5));
            FakePlayer faux = FakePlayerFactory.get(helper.getLevel(), new GameProfile(medecin.uuid(), "[Deployeur]"));
            faux.setPos(helper.absoluteVec(new Vec3(1.5, 1, 2.5)));
            ItemStack avant = faux.getMainHandItem();
            A_RENDRE.add(() -> faux.setItemInHand(InteractionHand.MAIN_HAND, avant));
            enMain(faux, pile(TEST_MEDICAL, 3));
            utiliser(faux);
            helper.assertTrue(faux.getMainHandItem().getCount() == 3, "déployeur sur soi : refusé");
            faux.interactOn(patient.joueur(), InteractionHand.MAIN_HAND);
            helper.assertTrue(faux.getMainHandItem().getCount() == 3, "déployeur sur un joueur : refusé");
            helper.assertTrue(!ForgeHooks.onPlayerAttackTarget(faux, patient.joueur()), "déployeur qui frappe : refusé");
            helper.assertTrue(!CareGate.mayUse(faux, CareItems.get(pile(TEST_FIRST_AID, 1)).orElseThrow()),
                    "même un premier secours : jamais un faux joueur");
            helper.succeed();
        } finally {
            ranger();
        }
    }

    /**
     * Soigner un animal reste libre : un citoyen pique une vache (clic sur elle, ou accroupi en la regardant, règle de
     * visée de Medical Remedies) sans refus ; debout, le même clic vise le citoyen lui-même et reste refusé.
     */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void soignerUnAnimalResteLibre(GameTestHelper helper) {
        try {
            JoueurDeTest citoyen = joueur(helper, "sr_c", RoleBook.DEFAULT_ROLE_ID, new Vec3(1.5, 1, 1.5));
            Cow vache = helper.spawn(EntityType.COW, new Vec3(4.5, 1, 1.5));
            vache.setNoAi(true);
            ServerPlayer p = citoyen.joueur();
            regarder(p, vache);
            enMain(p, pile(TEST_MEDICAL, 4));
            citoyen.clesRecues();
            p.interactOn(vache, InteractionHand.MAIN_HAND);
            helper.assertTrue(p.getMainHandItem().getCount() == 3, "clic sur la vache : " + p.getMainHandItem());
            helper.assertTrue(ForgeHooks.onPlayerAttackTarget(p, vache), "prélever une vache : libre");
            p.setShiftKeyDown(true);
            utiliser(p);
            helper.assertTrue(p.getMainHandItem().getCount() == 2, "accroupi, vache regardée : " + p.getMainHandItem());
            helper.assertTrue(compte(citoyen.clesRecues()) == 0, "aucun refus pour la vache");
            p.setShiftKeyDown(false);
            InteractionResult debout = utiliser(p);
            helper.assertTrue(debout == InteractionResult.FAIL && p.getMainHandItem().getCount() == 2,
                    "debout, le clic vise le citoyen : refusé (" + debout + ")");
            helper.succeed();
        } finally {
            ranger();
        }
    }
}
