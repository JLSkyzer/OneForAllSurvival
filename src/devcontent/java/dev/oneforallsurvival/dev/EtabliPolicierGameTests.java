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
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.ServerOpListEntry;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * L'établi du policier, côté serveur (lot P2, tâche 1), avec le vrai catalogue du serveur d'essai : les recettes de
 * police quittent la table pour lui, il n'ouvre qu'à la police, et les deux autres établis ne reçoivent rien.
 */
@GameTestHolder("oneforallsurvival")
@PrefixGameTestTemplate(false)
public final class EtabliPolicierGameTests {

    private static final String LOT = "police_etabli";
    private static final BlockPos POS = new BlockPos(1, 1, 1);
    private static final Vec3 JOUEUR = new Vec3(2.5, 1.0, 2.5);
    private static final List<String> OBJETS = List.of("handcuffs", "handcuffs_key", "police_baton", "evidence_bag", "fine_book", "cell_door", "lock", "crime_tape",
            "wanted_poster", "swab");

    private EtabliPolicierGameTests() {}

    private static ResourceLocation mod(String nom) {
        return new ResourceLocation("oneforallsurvival", nom);
    }

    private static BenchKind police() {
        return BenchKind.byId("police");
    }

    private static Block etabli(GameTestHelper helper) {
        Block bloc = BuiltInRegistries.BLOCK.get(mod("police_bench"));
        helper.assertTrue(BuiltInRegistries.BLOCK.containsKey(mod("police_bench")), "bloc police_bench absent");
        return bloc;
    }

    private static List<String> resultats(BenchKind kind) {
        return BenchCatalog.current().recipes(kind).stream()
                .map(r -> BuiltInRegistries.ITEM.getKey(r.result().getItem()).toString()).sorted().toList();
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void lesRecettesDePoliceSontALEtabli(GameTestHelper helper) {
        var table = helper.getLevel().getRecipeManager();
        List<String> tous = new java.util.ArrayList<>(OBJETS);
        tous.add("whistle"); // lot P5 : le sifflet se fabrique à l'établi du policier
        tous.add("fairness_tester"); // lot C8 du casino : le contrôleur d'équité se fabrique à l'établi du policier
        tous.add("breathalyzer"); // cahier des substances : éthylotest et test salivaire à l'établi du policier
        tous.add("saliva_test");
        List<String> attendus = tous.stream().map(n -> mod(n).toString()).sorted().toList();
        helper.assertTrue(police().id().equals("police"), "métier police absent");
        helper.assertTrue(resultats(police()).equals(attendus), "catalogue de la police : " + resultats(police()));
        for (String nom : tous) {
            helper.assertTrue(table.byKey(mod(nom)).isEmpty(), "recette encore sur la table : " + nom);
            helper.assertTrue(BenchCatalog.current().kindOf(mod(nom)).orElse(null) == police(), "pas à la police : " + nom);
            helper.assertTrue(!BenchCatalog.isTableOnly(mod(nom)), "encore au tag table_only : " + nom);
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

    private static PlayerWorkshop atelier(GameTestHelper helper, UUID id) {
        return WorkshopSavedData.get(helper.getLevel().getServer()).of(id, police());
    }

    private static void ranger(GameTestHelper helper, JoueurDeTest j) {
        j.joueur().closeContainer();
        PlayerWorkshop w = atelier(helper, j.uuid());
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
        return joueur.containerMenu instanceof BenchMenu m && m.kind() == police();
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void seulUnPolicierLOuvre(GameTestHelper helper) {
        etabli(helper);
        for (String role : List.of(RoleBook.DEFAULT_ROLE_ID, RoleBook.ENGINEER_ROLE_ID)) {
            JoueurDeTest refuse = joueur(helper, "EtabliPolRefus", role);
            try {
                refuse.composantsRecus();
                cliquer(helper, refuse.joueur());
                helper.assertTrue(!(refuse.joueur().containerMenu instanceof BenchMenu), role + " ne devait pas ouvrir");
                String cles = refuse.composantsRecus().toString();
                helper.assertTrue(cles.contains("message.oneforallsurvival.police_only"), role + " : refus attendu " + cles);
            } finally {
                ranger(helper, refuse);
            }
        }
        JoueurDeTest agent = joueur(helper, "EtabliPolAgent", RoleBook.POLICE_ROLE_ID);
        try {
            cliquer(helper, agent.joueur());
            helper.assertTrue(ouvert(agent.joueur()), "le policier ouvre : " + agent.joueur().containerMenu);
        } finally {
            ranger(helper, agent);
        }
        JoueurDeTest membre = joueur(helper, "EtabliPolStaff", RoleBook.DEFAULT_ROLE_ID);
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
        UUID id = UUID.nameUUIDFromBytes("EtabliPolAutomate".getBytes());
        FakePlayer faux = FakePlayerFactory.get(helper.getLevel(), new GameProfile(id, "[AutomatePol]"));
        faux.moveTo(helper.absoluteVec(JOUEUR));
        role(helper, id, RoleBook.POLICE_ROLE_ID);
        try {
            cliquer(helper, faux);
            helper.assertTrue(!(faux.containerMenu instanceof BenchMenu), "un automate n'ouvre rien");
            OrderResult r = BenchOrders.order(faux, police(), mod("handcuffs"), 1, helper.absolutePos(POS));
            helper.assertTrue(r == OrderResult.WRONG_ROLE, "commande d'un automate : " + r);
        } finally {
            role(helper, id, RoleBook.DEFAULT_ROLE_ID);
        }
        helper.succeed();
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void unOrdrePrendEtRend(GameTestHelper helper) {
        JoueurDeTest j = joueur(helper, "EtabliPolOrdre", RoleBook.POLICE_ROLE_ID);
        try {
            var inventaire = j.joueur().getInventory();
            inventaire.items.set(0, new ItemStack(Items.IRON_INGOT, 6));
            inventaire.items.set(1, new ItemStack(Items.CHAIN, 2));
            cliquer(helper, j.joueur());
            helper.assertTrue(ouvert(j.joueur()), "établi ouvert");
            j.envoyer(new OrderPacket(mod("handcuffs"), 1, helper.absolutePos(POS)));
            PlayerWorkshop w = atelier(helper, j.uuid());
            helper.assertTrue(w.queue().size() == 1, "commande en file : " + w.queue().size());
            helper.assertTrue(inventaire.countItem(Items.IRON_INGOT) == 2 && inventaire.countItem(Items.CHAIN) == 1,
                    "4 fers et 1 chaîne pris : " + inventaire.countItem(Items.IRON_INGOT) + " et "
                            + inventaire.countItem(Items.CHAIN));
            j.envoyer(new CancelPacket(w.queue().get(0).id()));
            helper.assertTrue(w.queue().isEmpty() && inventaire.countItem(Items.IRON_INGOT) == 6
                    && inventaire.countItem(Items.CHAIN) == 2, "tout rendu");
            helper.succeed();
        } finally {
            ranger(helper, j);
        }
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void lEtabliSeFabriqueSurLaTable(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Block bloc = etabli(helper);
        // Papier, lanterne, papier ; trois planches ; deux lingots de fer aux pieds.
        CraftingContainer grille = BandageGameTests.grille(Items.PAPER, Items.LANTERN, Items.PAPER, Items.OAK_PLANKS,
                Items.SPRUCE_PLANKS, Items.OAK_PLANKS, Items.IRON_INGOT, null, Items.IRON_INGOT);
        List<CraftingRecipe> trouvees = level.getRecipeManager().getRecipesFor(RecipeType.CRAFTING, grille, level);
        helper.assertTrue(trouvees.size() == 1 && trouvees.get(0).getId().equals(mod("police_bench")),
                "une seule recette : " + trouvees.stream().map(r -> r.getId().toString()).toList());
        ItemStack fait = trouvees.get(0).assemble(grille, level.registryAccess());
        helper.assertTrue(fait.is(bloc.asItem()) && fait.getCount() == 1, "résultat : " + fait);
        helper.assertTrue(BenchCatalog.current().byId(mod("police_bench")).isEmpty(), "jamais à un établi");
        helper.setBlock(POS, bloc);
        List<ItemStack> butin = Block.getDrops(helper.getBlockState(POS), level, helper.absolutePos(POS), null);
        helper.assertTrue(butin.size() == 1 && butin.get(0).is(bloc.asItem()), "butin : " + butin);
        helper.succeed();
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void lesAutresEtablisInchanges(GameTestHelper helper) {
        var table = helper.getLevel().getRecipeManager();
        helper.assertTrue(police().id().equals("police"), "métier police absent");
        for (BenchKind autre : List.of(BenchKind.ENGINEER, BenchKind.DOCTOR)) {
            List<String> melanges = new ArrayList<>(resultats(autre));
            melanges.removeIf(r -> !r.contains("police") && !r.contains("handcuffs") && !r.contains("evidence_bag"));
            helper.assertTrue(melanges.isEmpty(), autre.id() + " a reçu " + melanges);
        }
        for (String nom : List.of("engineer_bench", "doctor_bench")) {
            helper.assertTrue(table.byKey(mod(nom)).isPresent(), "recette de table perdue : " + nom);
        }
        helper.succeed();
    }
}
