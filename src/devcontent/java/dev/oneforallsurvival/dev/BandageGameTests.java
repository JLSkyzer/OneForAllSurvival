package dev.oneforallsurvival.dev;

import dev.oneforallsurvival.bench.BenchCatalog;
import dev.oneforallsurvival.medical.CareItem;
import dev.oneforallsurvival.medical.CareItems;
import dev.oneforallsurvival.medical.CareLevel;
import dev.oneforallsurvival.medical.CarePackets;
import dev.oneforallsurvival.medical.FirstAidBody;
import dev.oneforallsurvival.medical.PartState;
import dev.oneforallsurvival.medical.TreatmentService;
import dev.oneforallsurvival.role.RoleBook;
import ichttt.mods.firstaid.api.enums.EnumPlayerPart;
import java.util.List;
import java.util.Optional;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * Le bandage de fortune (lot M1, tâche 5 ; cahier, 38 bis) : fabriqué sur la table par tous (laine, ficelle, papier →
 * 2), premiers secours d'un cœur (2 points de partie), jamais au-delà de la moitié d'une partie, sur soi et sur un autre
 * joueur. Le vrai objet, pas un objet d'essai. Espace fermé : un soin dure 3 s.
 */
@GameTestHolder("oneforallsurvival")
@PrefixGameTestTemplate(false)
public final class BandageGameTests {

    private static final String LOT = "medecin_bandage";
    static final ResourceLocation BANDAGE = new ResourceLocation("oneforallsurvival", "makeshift_bandage");
    private static final float EPS = 1e-4f;

    private BandageGameTests() {}

    @AfterBatch(batch = LOT)
    public static void apres(ServerLevel level) {
        SoinsGameTests.apres(level);
    }

    static Item bandage() {
        Item item = ForgeRegistries.ITEMS.getValue(BANDAGE);
        return item == null || item == Items.AIR ? Items.AIR : item;
    }

    /** Une grille 3 x 3 de table, cases dans l'ordre (null : vide). */
    static CraftingContainer grille(Item... cases) {
        CraftingContainer table = new TransientCraftingContainer(new AbstractContainerMenu(null, -1) {
            @Override
            public ItemStack quickMoveStack(Player joueur, int index) {
                return ItemStack.EMPTY;
            }

            @Override
            public boolean stillValid(Player joueur) {
                return true;
            }
        }, 3, 3);
        for (int i = 0; i < cases.length; i++) {
            table.setItem(i, cases[i] == null ? ItemStack.EMPTY : new ItemStack(cases[i]));
        }
        return table;
    }

    /** Ouvre le soin avec une pile neuve de bandages : sur soi, ou accroupi face au patient par le clic sur lui. */
    private static void ouvrir(GameTestHelper helper, JoueurDeTest soignant, JoueurDeTest patient, int n) {
        ServerPlayer p = soignant.joueur();
        SoinsReservesGameTests.enMain(p, new ItemStack(bandage(), n));
        soignant.soinsOuvertsRecus();
        if (patient != soignant) {
            p.setShiftKeyDown(true);
            SoinsReservesGameTests.regarder(p, patient.joueur());
            p.interactOn(patient.joueur(), InteractionHand.MAIN_HAND);
        } else {
            p.setShiftKeyDown(false);
            SoinsReservesGameTests.utiliser(p);
        }
        List<CarePackets.Open> ouverts = soignant.soinsOuvertsRecus();
        helper.assertTrue(ouverts.size() == 1 && ouverts.get(0).patient().equals(patient.uuid()),
                "soin ouvert sur le patient : " + ouverts);
        helper.assertTrue(ouverts.get(0).useTicks() == 60, "3 s de soin : " + ouverts.get(0).useTicks());
    }

    private static boolean choisir(JoueurDeTest soignant, JoueurDeTest patient, EnumPlayerPart part) {
        return TreatmentService.choose(soignant.joueur(), patient.uuid(), part, InteractionHand.MAIN_HAND, BANDAGE);
    }

    private static float vie(JoueurDeTest j, EnumPlayerPart part) {
        return SoinsGameTests.vie(j, part);
    }

    /**
     * Sur la table, pas à l'établi : la recette reste au {@code RecipeManager}, absente du catalogue de l'établi ; laine
     * de toute couleur + papier, en vrac, donnent 3 bandages (plus de ficelle, décision de Killian du 19/12) ; sans
     * papier, rien, et une ficelle n'y sert plus. L'objet est un premier secours (2 points, 60 tics, sans plafond propre
     * : celui du réglage, 50 %, chemin du mod), en piles de 16, avec son infobulle.
     */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void leBandageSeFabriqueSurLaTable(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Item bandage = bandage();
        helper.assertTrue(bandage != Items.AIR, "objet oneforallsurvival:makeshift_bandage absent");
        var manager = level.getRecipeManager();
        helper.assertTrue(manager.byKey(BANDAGE).isPresent(), "la recette doit rester sur la table");
        helper.assertTrue(BenchCatalog.current().byId(BANDAGE).isEmpty(), "la recette ne doit pas être à l'établi");
        helper.assertTrue(BenchCatalog.isTableOnly(BANDAGE), "objet hors du tag table_only");
        for (CraftingContainer table : List.of(grille(Items.WHITE_WOOL, Items.PAPER),
                grille(null, null, null, null, Items.PAPER, null, Items.RED_WOOL, null, null))) {
            List<CraftingRecipe> trouvees = manager.getRecipesFor(RecipeType.CRAFTING, table, level);
            helper.assertTrue(trouvees.size() == 1, "une seule recette : " + trouvees.stream()
                    .map(r -> r.getId().toString()).toList());
            ItemStack fait = trouvees.get(0).assemble(table, level.registryAccess());
            helper.assertTrue(fait.is(bandage) && fait.getCount() == 3, "résultat : " + fait);
        }
        helper.assertTrue(manager.getRecipesFor(RecipeType.CRAFTING, grille(Items.WHITE_WOOL, Items.STRING), level)
                .stream().noneMatch(r -> r.getResultItem(level.registryAccess()).is(bandage)), "sans papier : rien");
        helper.assertTrue(manager.getRecipesFor(RecipeType.CRAFTING, grille(Items.WHITE_WOOL, Items.STRING, Items.PAPER),
                level).stream().noneMatch(r -> r.getResultItem(level.registryAccess()).is(bandage)),
                "la ficelle n'est plus dans la recette");
        ItemStack pile = new ItemStack(bandage, 1);
        helper.assertTrue(bandage.getMaxStackSize(pile) == 16, "piles de 16 : " + bandage.getMaxStackSize(pile));
        Optional<CareItem> soin = CareItems.get(pile);
        helper.assertTrue(soin.isPresent(), "données de soin absentes");
        CareItem c = soin.get();
        helper.assertTrue(c.level() == CareLevel.FIRST_AID && Math.abs(c.heal() - 2f) < EPS && c.useTicks() == 60
                && Math.abs(c.capFraction() - 0.5f) < EPS && c.ownFlow(), "valeurs : " + c);
        List<Component> infobulle = new java.util.ArrayList<>();
        bandage.appendHoverText(pile, level, infobulle, TooltipFlag.NORMAL);
        helper.assertTrue(infobulle.size() == 2, "infobulle de deux lignes : " + infobulle);
        helper.succeed();
    }

    /**
     * Un citoyen se bande lui-même par le vrai paquet du client : le torse (6 points, plafond 3) passe de 0,5 à 2,5,
     * soit un cœur ; les autres parties ne bougent pas ; un bandage consommé, à la fin seulement.
     */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 200)
    public static void leBandageRendUnCoeur(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        JoueurDeTest j = s.joueur("bd_s", RoleBook.DEFAULT_ROLE_ID, new Vec3(3.5, 1, 3.5));
        var avant = new java.util.concurrent.atomic.AtomicReference<List<PartState>>();
        helper.startSequence()
                .thenExecute(() -> {
                    FirstAidBody.set(j.joueur(), EnumPlayerPart.BODY, 0.5f);
                    avant.set(SoinsGameTests.autres(j, EnumPlayerPart.BODY));
                    ouvrir(helper, j, j, 4);
                    j.envoyer(new CarePackets.Choose(j.uuid(), EnumPlayerPart.BODY, InteractionHand.MAIN_HAND,
                            BANDAGE));
                })
                .thenWaitUntil(() -> helper.assertTrue(TreatmentService.running(j.uuid()).isPresent(),
                        "le paquet du client lance le soin"))
                .thenExecute(() -> helper.assertTrue(j.joueur().getMainHandItem().getCount() == 4,
                        "rien de consommé au début"))
                .thenWaitUntil(() -> helper.assertTrue(TreatmentService.running(j.uuid()).isEmpty(), "soin fini"))
                .thenExecute(() -> {
                    try {
                        helper.assertTrue(Math.abs(vie(j, EnumPlayerPart.BODY) - 2.5f) < EPS,
                                "torse 0,5 → 2,5 (un cœur) : " + vie(j, EnumPlayerPart.BODY));
                        helper.assertTrue(SoinsGameTests.autres(j, EnumPlayerPart.BODY).equals(avant.get()),
                                "les autres parties n'ont pas bougé");
                        helper.assertTrue(j.joueur().getMainHandItem().getCount() == 3,
                                "un bandage consommé : " + j.joueur().getMainHandItem());
                    } finally {
                        s.ranger();
                    }
                })
                .thenSucceed();
    }

    /**
     * Le plafond de la moitié (bras de 4 : 2 points) : à 49 % (1,96) le bandage monte à 2, pas à 3,96 ; à 50 % (2) et à
     * 100 % (4) il est refusé sans rien consommer ; une partie au-dessus de la moitié ne baisse pas.
     */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 200)
    public static void leBandageSArreteALaMoitie(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        JoueurDeTest j = s.joueur("bd_m", RoleBook.DEFAULT_ROLE_ID, new Vec3(3.5, 1, 3.5));
        helper.startSequence()
                .thenExecute(() -> {
                    ServerPlayer p = j.joueur();
                    FirstAidBody.set(p, EnumPlayerPart.LEFT_ARM, 1.96f);
                    FirstAidBody.set(p, EnumPlayerPart.RIGHT_ARM, 2f);
                    FirstAidBody.set(p, EnumPlayerPart.LEFT_LEG, 3f);
                    FirstAidBody.set(p, EnumPlayerPart.RIGHT_LEG, 4f);
                    ouvrir(helper, j, j, 3);
                    helper.assertTrue(!choisir(j, j, EnumPlayerPart.RIGHT_ARM), "bras à 50 % : refusé");
                    ouvrir(helper, j, j, 3);
                    helper.assertTrue(!choisir(j, j, EnumPlayerPart.LEFT_LEG), "jambe à 75 % : refusé");
                    ouvrir(helper, j, j, 3);
                    helper.assertTrue(!choisir(j, j, EnumPlayerPart.RIGHT_LEG), "jambe à 100 % : refusé");
                    helper.assertTrue(p.getMainHandItem().getCount() == 3, "rien de consommé par les refus");
                    ouvrir(helper, j, j, 3);
                    helper.assertTrue(choisir(j, j, EnumPlayerPart.LEFT_ARM), "bras à 49 % : le soin part");
                })
                .thenWaitUntil(() -> helper.assertTrue(TreatmentService.running(j.uuid()).isEmpty(), "soin fini"))
                .thenExecute(() -> {
                    try {
                        helper.assertTrue(Math.abs(vie(j, EnumPlayerPart.LEFT_ARM) - 2f) < EPS,
                                "bras gauche arrêté à la moitié : " + vie(j, EnumPlayerPart.LEFT_ARM));
                        helper.assertTrue(Math.abs(vie(j, EnumPlayerPart.RIGHT_ARM) - 2f) < EPS
                                && Math.abs(vie(j, EnumPlayerPart.LEFT_LEG) - 3f) < EPS
                                && Math.abs(vie(j, EnumPlayerPart.RIGHT_LEG) - 4f) < EPS, "aucune baisse");
                        helper.assertTrue(j.joueur().getMainHandItem().getCount() == 2,
                                "un seul bandage consommé : " + j.joueur().getMainHandItem());
                    } finally {
                        s.ranger();
                    }
                })
                .thenSucceed();
    }

    /**
     * Un citoyen bande un autre joueur : accroupi + clic droit sur lui, le soin s'ouvre sur ses parties ; le bras gauche
     * du patient passe de 0 à 2 ; le bandage du soignant est consommé, aucun refus ni message de médecin.
     */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 200)
    public static void unCitoyenBandeUnAutreJoueur(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        JoueurDeTest soignant = s.joueur("bd_s", RoleBook.DEFAULT_ROLE_ID, new Vec3(2.5, 1, 3.5));
        JoueurDeTest patient = s.joueur("bd_p", RoleBook.DEFAULT_ROLE_ID, new Vec3(4.5, 1, 3.5));
        helper.startSequence()
                .thenExecute(() -> {
                    FirstAidBody.set(patient.joueur(), EnumPlayerPart.LEFT_ARM, 0f);
                    soignant.clesRecues();
                    ouvrir(helper, soignant, patient, 2);
                    soignant.envoyer(new CarePackets.Choose(patient.uuid(), EnumPlayerPart.LEFT_ARM,
                            InteractionHand.MAIN_HAND, BANDAGE));
                })
                .thenWaitUntil(() -> helper.assertTrue(TreatmentService.running(soignant.uuid()).isPresent(),
                        "le soin part"))
                .thenWaitUntil(() -> helper.assertTrue(TreatmentService.running(soignant.uuid()).isEmpty(),
                        "soin fini"))
                .thenExecute(() -> {
                    try {
                        helper.assertTrue(Math.abs(vie(patient, EnumPlayerPart.LEFT_ARM) - 2f) < EPS,
                                "bras du patient 0 → 2 : " + vie(patient, EnumPlayerPart.LEFT_ARM));
                        helper.assertTrue(soignant.joueur().getMainHandItem().getCount() == 1,
                                "un bandage consommé : " + soignant.joueur().getMainHandItem());
                        helper.assertTrue(soignant.clesRecues().stream().noneMatch(k -> k.contains("doctor_only")),
                                "aucun refus de médecin");
                    } finally {
                        s.ranger();
                    }
                })
                .thenSucceed();
    }
}
