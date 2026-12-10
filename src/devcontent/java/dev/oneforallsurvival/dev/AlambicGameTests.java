package dev.oneforallsurvival.dev;

import dev.oneforallsurvival.role.RoleBook;
import dev.oneforallsurvival.role.RoleSavedData;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.BeforeBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionUtils;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BrewingStandBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.brewing.BrewingRecipeRegistry;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * L'alambic (lot M3, tâche 4) : un support de potions ne distille un soin réservé que pour un médecin. La recette
 * d'essai (une fiole vide et un fruit de chorus éclaté donnent l'objet médical d'essai) tient lieu de celles de Medical
 * Remedies. Le support est ouvert par le vrai clic droit, puis tiqué à la main.
 */
@GameTestHolder("oneforallsurvival")
@PrefixGameTestTemplate(false)
public final class AlambicGameTests {

    private static final String LOT = "alambic";
    private static final BlockPos POS = new BlockPos(1, 1, 1);
    private static final Vec3 JOUEUR = new Vec3(2.5, 1.0, 2.5);
    private static final String REFUS = "message.oneforallsurvival.brewing.doctor_only";

    private static final List<JoueurDeTest> joueurs = new ArrayList<>();
    private static boolean recetteAjoutee;

    private AlambicGameTests() {}

    private static Item soin() {
        return BuiltInRegistries.ITEM.get(new ResourceLocation("oneforallsurvival", "test_medical"));
    }

    @BeforeBatch(batch = LOT)
    public static void recette(ServerLevel level) {
        if (!recetteAjoutee) {
            BrewingRecipeRegistry.addRecipe(Ingredient.of(Items.GLASS_BOTTLE),
                    Ingredient.of(Items.POPPED_CHORUS_FRUIT), new ItemStack(soin()));
            recetteAjoutee = true;
        }
    }

    @AfterBatch(batch = LOT)
    public static void partir(ServerLevel level) {
        for (JoueurDeTest j : joueurs) {
            RoleSavedData.get(level.getServer()).book().assign(j.uuid(), RoleBook.DEFAULT_ROLE_ID);
            j.quitter();
        }
        joueurs.clear();
    }

    private static JoueurDeTest joueur(GameTestHelper helper, String nom, String role) {
        JoueurDeTest j = JoueurDeTest.rejoindre(helper.getLevel(), nom, helper.absoluteVec(JOUEUR));
        joueurs.add(j);
        RoleSavedData.get(helper.getLevel().getServer()).book().assign(j.uuid(), role);
        j.joueur().getInventory().clearContent();
        j.composantsRecus();
        return j;
    }

    private static BrewingStandBlockEntity support(GameTestHelper helper, ItemStack fiole, Item ingredient) {
        helper.setBlock(POS, Blocks.BREWING_STAND);
        BrewingStandBlockEntity support = (BrewingStandBlockEntity) helper.getBlockEntity(POS);
        for (int i = 0; i < 3; i++) {
            support.setItem(i, fiole.copy());
        }
        support.setItem(3, new ItemStack(ingredient, 2));
        support.setItem(4, new ItemStack(Items.BLAZE_POWDER));
        return support;
    }

    private static void ouvrir(GameTestHelper helper, JoueurDeTest j) {
        BlockPos pos = helper.absolutePos(POS);
        helper.getLevel().getBlockState(pos).use(helper.getLevel(), j.joueur(), InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false));
        helper.assertTrue(j.joueur().containerMenu != j.joueur().inventoryMenu, "le support ne s'est pas ouvert");
        j.joueur().closeContainer();
    }

    private static void tiquer(GameTestHelper helper, BrewingStandBlockEntity support, int tics) {
        BlockPos pos = helper.absolutePos(POS);
        for (int i = 0; i < tics; i++) {
            BlockState etat = helper.getLevel().getBlockState(pos);
            BrewingStandBlockEntity.serverTick(helper.getLevel(), pos, etat, support);
        }
    }

    private static int combustible(BrewingStandBlockEntity support) {
        return support.saveWithoutMetadata().getByte("Fuel");
    }

    private static boolean sorti(BrewingStandBlockEntity support, Item resultat) {
        return support.getItem(0).is(resultat) && support.getItem(1).is(resultat) && support.getItem(2).is(resultat);
    }

    private static long refus(JoueurDeTest j) {
        return j.composantsRecus().toString().split(REFUS, -1).length - 1;
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void unCitoyenNObtientPasLeSoin(GameTestHelper helper) {
        BrewingStandBlockEntity support = support(helper, new ItemStack(Items.GLASS_BOTTLE), Items.POPPED_CHORUS_FRUIT);
        JoueurDeTest citoyen = joueur(helper, "AlambicCitoyen", RoleBook.DEFAULT_ROLE_ID);
        ouvrir(helper, citoyen);
        tiquer(helper, support, 1000);
        helper.assertTrue(sorti(support, Items.GLASS_BOTTLE), "le soin est sorti : " + support.getItem(0));
        helper.assertTrue(support.getItem(3).getCount() == 2, "ingrédient consommé : " + support.getItem(3));
        helper.assertTrue(combustible(support) == 20, "combustible brûlé, reste " + combustible(support));
        long dits = refus(citoyen);
        helper.assertTrue(dits == 1, "le refus se dit une fois, vu " + dits);
        helper.succeed();
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void unSupportJamaisOuvertNeLeProduitPas(GameTestHelper helper) {
        BrewingStandBlockEntity support = support(helper, new ItemStack(Items.GLASS_BOTTLE), Items.POPPED_CHORUS_FRUIT);
        tiquer(helper, support, 1000);
        helper.assertTrue(sorti(support, Items.GLASS_BOTTLE) && combustible(support) == 20,
                "sorti " + support.getItem(0) + ", combustible " + combustible(support));
        helper.succeed();
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void unMedecinLObtient(GameTestHelper helper) {
        BrewingStandBlockEntity support = support(helper, new ItemStack(Items.GLASS_BOTTLE), Items.POPPED_CHORUS_FRUIT);
        JoueurDeTest medecin = joueur(helper, "AlambicMedecin", RoleBook.DOCTOR_ROLE_ID);
        ouvrir(helper, medecin);
        tiquer(helper, support, 402);
        helper.assertTrue(sorti(support, soin()), "pas de soin : " + support.getItem(0));
        long dits = refus(medecin);
        helper.assertTrue(dits == 0, "aucun refus pour un médecin, vu " + dits);
        helper.succeed();
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void unePotionVanillaResteLibre(GameTestHelper helper) {
        ItemStack eau = PotionUtils.setPotion(new ItemStack(Items.POTION), Potions.WATER);
        BrewingStandBlockEntity support = support(helper, eau, Items.NETHER_WART);
        tiquer(helper, support, 402);
        helper.assertTrue(PotionUtils.getPotion(support.getItem(0)) == Potions.AWKWARD,
                "potion vanilla bloquée : " + support.getItem(0).getTag());
        helper.succeed();
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void lePremierJoueurNEstPasLeDernier(GameTestHelper helper) {
        BrewingStandBlockEntity support = support(helper, new ItemStack(Items.GLASS_BOTTLE), Items.POPPED_CHORUS_FRUIT);
        JoueurDeTest medecin = joueur(helper, "AlambicPremier", RoleBook.DOCTOR_ROLE_ID);
        JoueurDeTest citoyen = joueur(helper, "AlambicDernier", RoleBook.DEFAULT_ROLE_ID);
        ouvrir(helper, medecin);
        ouvrir(helper, citoyen);
        tiquer(helper, support, 500);
        helper.assertTrue(sorti(support, Items.GLASS_BOTTLE), "le soin est sorti : " + support.getItem(0));
        ouvrir(helper, medecin);
        tiquer(helper, support, 402);
        helper.assertTrue(sorti(support, soin()), "le médecin revenu n'obtient rien : " + support.getItem(0));
        helper.succeed();
    }

    /** Le piège relevé en tâche 0 : refusée à la fin, la distillation ne doit pas repartir et brûler le combustible. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void uneDistillationRefuseeALaFinNeRecommencePas(GameTestHelper helper) {
        BrewingStandBlockEntity support = support(helper, new ItemStack(Items.GLASS_BOTTLE), Items.POPPED_CHORUS_FRUIT);
        JoueurDeTest medecin = joueur(helper, "AlambicDepart", RoleBook.DOCTOR_ROLE_ID);
        JoueurDeTest citoyen = joueur(helper, "AlambicPassant", RoleBook.DEFAULT_ROLE_ID);
        ouvrir(helper, medecin);
        tiquer(helper, support, 200);
        helper.assertTrue(combustible(support) == 19, "la distillation du médecin a démarré");
        ouvrir(helper, citoyen);
        tiquer(helper, support, 2000);
        helper.assertTrue(sorti(support, Items.GLASS_BOTTLE), "le soin est sorti : " + support.getItem(0));
        helper.assertTrue(support.getItem(3).getCount() == 2, "ingrédient consommé : " + support.getItem(3));
        helper.assertTrue(combustible(support) == 19, "relancée sans fin, combustible " + combustible(support));
        helper.succeed();
    }
}
