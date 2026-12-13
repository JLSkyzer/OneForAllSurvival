package dev.oneforallsurvival.dev;

import com.mojang.authlib.GameProfile;
import dev.oneforallsurvival.bench.BenchCatalog;
import dev.oneforallsurvival.bench.BenchKind;
import dev.oneforallsurvival.bench.BenchMenu;
import dev.oneforallsurvival.bench.BenchOrders;
import dev.oneforallsurvival.bench.BenchRecipe;
import dev.oneforallsurvival.bench.CancelPacket;
import dev.oneforallsurvival.bench.OrderPacket;
import dev.oneforallsurvival.bench.OrderResult;
import dev.oneforallsurvival.bench.PlayerWorkshop;
import dev.oneforallsurvival.bench.WorkshopEntry;
import dev.oneforallsurvival.bench.WorkshopSavedData;
import dev.oneforallsurvival.role.RoleBook;
import dev.oneforallsurvival.role.RoleSavedData;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.ServerOpListEntry;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * L'établi de l'agriculteur, côté serveur (lot A, tâche 1), avec le vrai catalogue du serveur d'essai : le matériel de
 * Farmer's Delight quitte la table pour lui, ce qui se mange y reste, et il n'ouvre qu'aux agriculteurs.
 */
@GameTestHolder("oneforallsurvival")
@PrefixGameTestTemplate(false)
public final class EtabliAgriculteurGameTests {

    private static final String LOT = "agri_etabli";
    private static final BlockPos POS = new BlockPos(1, 1, 1);
    private static final Vec3 JOUEUR = new Vec3(2.5, 1.0, 2.5);
    private static final List<String> MATERIEL = List.of("cooking_pot", "stove", "skillet", "cutting_board", "iron_knife",
            "flint_knife", "canvas");
    private static final List<String> A_LA_TABLE = List.of("egg_sandwich", "bacon_sandwich", "chicken_sandwich",
            "pie_crust", "cabbage");

    private EtabliAgriculteurGameTests() {}

    private static ResourceLocation mod(String nom) {
        return new ResourceLocation("oneforallsurvival", nom);
    }

    private static ResourceLocation fd(String nom) {
        return new ResourceLocation("farmersdelight", nom);
    }

    private static BenchKind agri() {
        return BenchKind.byId("farmer");
    }

    private static Block etabli(GameTestHelper helper) {
        helper.assertTrue(BuiltInRegistries.BLOCK.containsKey(mod("farmer_bench")), "bloc farmer_bench absent");
        return BuiltInRegistries.BLOCK.get(mod("farmer_bench"));
    }

    private static List<String> resultats(BenchKind kind) {
        return BenchCatalog.current().recipes(kind).stream()
                .map(r -> BuiltInRegistries.ITEM.getKey(r.result().getItem()).toString()).sorted().toList();
    }

    private static boolean surLaTable(ServerLevel level, ResourceLocation objet) {
        for (Recipe<?> r : level.getRecipeManager().getAllRecipesFor(RecipeType.CRAFTING)) {
            if (BuiltInRegistries.ITEM.getKey(r.getResultItem(level.registryAccess()).getItem()).equals(objet)) {
                return true;
            }
        }
        return false;
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void leMaterielDeFarmersDelightEstALEtabli(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        List<String> catalogue = resultats(agri());
        for (String nom : MATERIEL) {
            helper.assertTrue(catalogue.contains(fd(nom).toString()), "pas à l'établi d'agriculteur : " + nom);
            helper.assertTrue(!surLaTable(level, fd(nom)), "encore fabricable sur la table : " + nom);
        }
        helper.assertTrue(catalogue.contains("farmersdelight:netherite_knife"), "couteau en netherite (forge) : " + catalogue);
        helper.succeed();
    }

    /** Rien de ce qui se mange ou se boit ne part à l'établi ; les tags de Farmer's Delight comptent avec la nourriture. */
    @GameTest(template = "test/plancher", batch = LOT)
    public static void ceQuiSeMangeResteALaTable(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        List<TagKey<Item>> familles = List.of("feasts", "pies", "drinks", "meals", "snacks", "sweets").stream()
                .map(n -> TagKey.create(Registries.ITEM, fd(n))).toList();
        List<String> fautifs = new ArrayList<>();
        for (BenchRecipe r : BenchCatalog.current().recipes(agri())) {
            ItemStack fait = r.result();
            if (fait.isEdible() || familles.stream().anyMatch(fait::is)) {
                fautifs.add(r.id().toString());
            }
        }
        helper.assertTrue(fautifs.isEmpty(), "de la nourriture à l'établi : " + fautifs);
        for (String nom : A_LA_TABLE) {
            helper.assertTrue(surLaTable(level, fd(nom)), "perdu pour la table : " + nom);
        }
        helper.succeed();
    }

    private static JoueurDeTest joueur(GameTestHelper helper, String nom, String role) {
        helper.setBlock(POS, etabli(helper));
        JoueurDeTest j = JoueurDeTest.rejoindre(helper.getLevel(), nom, helper.absoluteVec(JOUEUR));
        Vec3 ici = helper.absoluteVec(JOUEUR);
        j.joueur().teleportTo(ici.x, ici.y, ici.z);
        role(helper, j.uuid(), role);
        j.joueur().getInventory().clearContent();
        return j;
    }

    private static void role(GameTestHelper helper, UUID id, String role) {
        RoleSavedData.get(helper.getLevel().getServer()).book().assign(id, role);
    }

    private static PlayerWorkshop atelier(GameTestHelper helper, UUID id, BenchKind kind) {
        return WorkshopSavedData.get(helper.getLevel().getServer()).of(id, kind);
    }

    private static void ranger(GameTestHelper helper, JoueurDeTest j) {
        j.joueur().closeContainer();
        PlayerWorkshop w = atelier(helper, j.uuid(), agri());
        for (WorkshopEntry e : new ArrayList<>(w.queue())) {
            w.cancel(e.id());
        }
        while (!w.stock().isEmpty()) {
            w.takeFromStock(0, 64);
        }
        role(helper, j.uuid(), RoleBook.DEFAULT_ROLE_ID);
        j.quitter();
    }

    private static void cliquer(GameTestHelper helper, ServerPlayer joueur) {
        BlockPos banc = helper.absolutePos(POS);
        helper.getLevel().getBlockState(banc).use(helper.getLevel(), joueur, InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(banc), Direction.UP, banc, false));
    }

    private static boolean ouvert(ServerPlayer joueur) {
        return joueur.containerMenu instanceof BenchMenu m && m.kind() == agri();
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void seulUnAgriculteurLOuvre(GameTestHelper helper) {
        etabli(helper);
        for (String role : List.of(RoleBook.DEFAULT_ROLE_ID, RoleBook.ENGINEER_ROLE_ID)) {
            JoueurDeTest refuse = joueur(helper, "EtabliAgriRefus", role);
            try {
                refuse.composantsRecus();
                cliquer(helper, refuse.joueur());
                helper.assertTrue(!(refuse.joueur().containerMenu instanceof BenchMenu), role + " ne devait pas ouvrir");
                String cles = refuse.composantsRecus().toString();
                helper.assertTrue(cles.contains("message.oneforallsurvival.farmer_only"), role + " : refus attendu " + cles);
                OrderResult r = BenchOrders.order(refuse.joueur(), agri(), fd("iron_knife"), 1, helper.absolutePos(POS));
                helper.assertTrue(r == OrderResult.WRONG_ROLE, role + " : commande forgée " + r);
            } finally {
                ranger(helper, refuse);
            }
        }
        JoueurDeTest fermier = joueur(helper, "EtabliAgriFermier", RoleBook.FARMER_ROLE_ID);
        try {
            cliquer(helper, fermier.joueur());
            helper.assertTrue(ouvert(fermier.joueur()), "l'agriculteur ouvre : " + fermier.joueur().containerMenu);
        } finally {
            ranger(helper, fermier);
        }
        JoueurDeTest membre = joueur(helper, "EtabliAgriStaff", RoleBook.DEFAULT_ROLE_ID);
        var ops = helper.getLevel().getServer().getPlayerList().getOps();
        GameProfile profil = membre.joueur().getGameProfile();
        ops.add(new ServerOpListEntry(profil, 4, false));
        try {
            cliquer(helper, membre.joueur());
            helper.assertTrue(ouvert(membre.joueur()), "l'équipe ouvre : " + membre.joueur().containerMenu);
        } finally {
            ops.remove(profil);
            ranger(helper, membre);
        }
        UUID id = UUID.nameUUIDFromBytes("EtabliAgriAutomate".getBytes());
        FakePlayer faux = FakePlayerFactory.get(helper.getLevel(), new GameProfile(id, "[AutomateAgri]"));
        faux.moveTo(helper.absoluteVec(JOUEUR));
        role(helper, id, RoleBook.FARMER_ROLE_ID);
        try {
            cliquer(helper, faux);
            helper.assertTrue(!(faux.containerMenu instanceof BenchMenu), "un automate n'ouvre rien");
            OrderResult r = BenchOrders.order(faux, agri(), fd("iron_knife"), 1, helper.absolutePos(POS));
            helper.assertTrue(r == OrderResult.WRONG_ROLE, "commande d'un automate : " + r);
        } finally {
            role(helper, id, RoleBook.DEFAULT_ROLE_ID);
        }
        helper.succeed();
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void unOrdrePrendEtRendSansToucherLesAutresFiles(GameTestHelper helper) {
        JoueurDeTest j = joueur(helper, "EtabliAgriOrdre", RoleBook.FARMER_ROLE_ID);
        try {
            var inventaire = j.joueur().getInventory();
            inventaire.items.set(0, new ItemStack(Items.IRON_INGOT, 3));
            inventaire.items.set(1, new ItemStack(Items.STICK, 2));
            cliquer(helper, j.joueur());
            helper.assertTrue(ouvert(j.joueur()), "établi ouvert");
            j.envoyer(new OrderPacket(fd("iron_knife"), 1, helper.absolutePos(POS)));
            PlayerWorkshop w = atelier(helper, j.uuid(), agri());
            helper.assertTrue(w.queue().size() == 1, "commande en file : " + w.queue().size());
            helper.assertTrue(atelier(helper, j.uuid(), BenchKind.ENGINEER).queue().isEmpty(), "file de l'ingénieur");
            helper.assertTrue(inventaire.countItem(Items.IRON_INGOT) == 2 && inventaire.countItem(Items.STICK) == 1,
                    "1 fer et 1 bâton pris : " + inventaire.countItem(Items.IRON_INGOT) + " et "
                            + inventaire.countItem(Items.STICK));
            j.envoyer(new CancelPacket(w.queue().get(0).id()));
            helper.assertTrue(w.queue().isEmpty() && inventaire.countItem(Items.IRON_INGOT) == 3
                    && inventaire.countItem(Items.STICK) == 2, "tout rendu");
            helper.succeed();
        } finally {
            ranger(helper, j);
        }
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void lEtabliSeFabriqueSurLaTable(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Block bloc = etabli(helper);
        // Graines, houe en fer, graines ; trois planches ; deux bûches aux pieds.
        CraftingContainer grille = BandageGameTests.grille(Items.WHEAT_SEEDS, Items.IRON_HOE, Items.WHEAT_SEEDS,
                Items.OAK_PLANKS, Items.SPRUCE_PLANKS, Items.OAK_PLANKS, Items.OAK_LOG, null, Items.SPRUCE_LOG);
        List<CraftingRecipe> trouvees = level.getRecipeManager().getRecipesFor(RecipeType.CRAFTING, grille, level);
        helper.assertTrue(trouvees.size() == 1 && trouvees.get(0).getId().equals(mod("farmer_bench")),
                "une seule recette : " + trouvees.stream().map(r -> r.getId().toString()).toList());
        ItemStack fait = trouvees.get(0).assemble(grille, level.registryAccess());
        helper.assertTrue(fait.is(bloc.asItem()) && fait.getCount() == 1, "résultat : " + fait);
        helper.assertTrue(BenchCatalog.current().byId(mod("farmer_bench")).isEmpty(), "jamais à un établi");
        helper.setBlock(POS, bloc);
        List<ItemStack> butin = Block.getDrops(helper.getBlockState(POS), level, helper.absolutePos(POS), null);
        helper.assertTrue(butin.size() == 1 && butin.get(0).is(bloc.asItem()), "butin : " + butin);
        helper.succeed();
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void lesAutresEtablisInchanges(GameTestHelper helper) {
        for (BenchKind autre : List.of(BenchKind.ENGINEER, BenchKind.DOCTOR, BenchKind.POLICE)) {
            List<String> melanges = new ArrayList<>(resultats(autre));
            melanges.removeIf(r -> !r.startsWith("farmersdelight:"));
            helper.assertTrue(melanges.isEmpty(), autre.id() + " a reçu " + melanges);
        }
        var table = helper.getLevel().getRecipeManager();
        for (String nom : List.of("engineer_bench", "doctor_bench", "police_bench")) {
            helper.assertTrue(table.byKey(mod(nom)).isPresent(), "recette de table perdue : " + nom);
        }
        helper.succeed();
    }
}
