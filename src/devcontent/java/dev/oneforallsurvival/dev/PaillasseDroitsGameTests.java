package dev.oneforallsurvival.dev;

import com.mojang.authlib.GameProfile;
import dev.oneforallsurvival.bench.BenchCatalog;
import dev.oneforallsurvival.bench.BenchKind;
import dev.oneforallsurvival.bench.BenchMenu;
import dev.oneforallsurvival.bench.BenchOrders;
import dev.oneforallsurvival.bench.BenchRecipe;
import dev.oneforallsurvival.bench.BenchRegistry;
import dev.oneforallsurvival.bench.BenchStockMenu;
import dev.oneforallsurvival.bench.CancelPacket;
import dev.oneforallsurvival.bench.OpenBenchPacket;
import dev.oneforallsurvival.bench.OpenStockPacket;
import dev.oneforallsurvival.bench.OrderPacket;
import dev.oneforallsurvival.bench.OrderResult;
import dev.oneforallsurvival.bench.PlayerWorkshop;
import dev.oneforallsurvival.bench.QueuePacket;
import dev.oneforallsurvival.bench.RecipeListPacket;
import dev.oneforallsurvival.bench.WorkshopEntry;
import dev.oneforallsurvival.bench.WorkshopSavedData;
import dev.oneforallsurvival.role.RoleBook;
import dev.oneforallsurvival.role.RoleGate;
import dev.oneforallsurvival.role.RoleSavedData;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.BeforeBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.players.ServerOpListEntry;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * Qui ouvre la paillasse, et ce qu'un paquet peut y faire (lot M3, tâche 2) : par le vrai clic droit du bloc et les
 * vrais paquets, décodés depuis les octets envoyés.
 */
@GameTestHolder("oneforallsurvival")
@PrefixGameTestTemplate(false)
public final class PaillasseDroitsGameTests {

    private static final String LOT = "paillasse_droits";
    private static final BlockPos POS = new BlockPos(1, 1, 1);
    private static final Vec3 JOUEUR = new Vec3(2.5, 1.0, 2.5);
    private static final ResourceLocation ING = new ResourceLocation("oneforallsurvival", "test_paillasse_ing");
    private static final ResourceLocation MED = new ResourceLocation("oneforallsurvival", "test_paillasse_med");

    private static BenchCatalog avant;

    private PaillasseDroitsGameTests() {}

    @BeforeBatch(batch = LOT)
    public static void installer(ServerLevel level) {
        avant = BenchCatalog.install(BenchCatalog.of(Map.of(
                BenchKind.ENGINEER, List.of(new BenchRecipe(ING, new ItemStack(Items.GOLD_INGOT), List.of(
                        Ingredient.of(Items.IRON_INGOT)), "crafting", 60)),
                BenchKind.DOCTOR, List.of(new BenchRecipe(MED, new ItemStack(Items.PAPER), List.of(
                        Ingredient.of(Items.SUGAR_CANE)), "crafting", 60)))));
    }

    @AfterBatch(batch = LOT)
    public static void rendre(ServerLevel level) {
        if (avant != null) {
            BenchCatalog.install(avant);
            avant = null;
        }
    }

    private static JoueurDeTest joueur(GameTestHelper helper, String nom, String role) {
        helper.setBlock(POS, BenchRegistry.block(BenchKind.DOCTOR));
        JoueurDeTest j = JoueurDeTest.rejoindre(helper.getLevel(), nom, helper.absoluteVec(JOUEUR));
        role(helper, j, role);
        j.joueur().getInventory().clearContent();
        j.joueur().getInventory().items.set(0, new ItemStack(Items.IRON_INGOT, 4));
        j.joueur().getInventory().items.set(1, new ItemStack(Items.SUGAR_CANE, 4));
        return j;
    }

    private static void role(GameTestHelper helper, JoueurDeTest j, String role) {
        RoleSavedData.get(helper.getLevel().getServer()).book().assign(j.uuid(), role);
    }

    private static PlayerWorkshop atelier(GameTestHelper helper, UUID id, BenchKind kind) {
        return WorkshopSavedData.get(helper.getLevel().getServer()).of(id, kind);
    }

    private static void ranger(GameTestHelper helper, JoueurDeTest j) {
        j.joueur().closeContainer();
        for (BenchKind kind : BenchKind.values()) {
            PlayerWorkshop w = atelier(helper, j.uuid(), kind);
            for (WorkshopEntry e : new ArrayList<>(w.queue())) {
                w.cancel(e.id());
            }
            while (!w.stock().isEmpty()) {
                w.takeFromStock(0, 64);
            }
        }
        role(helper, j, RoleBook.DEFAULT_ROLE_ID);
        j.quitter();
    }

    /** Le vrai clic droit sur la paillasse. */
    private static void cliquer(GameTestHelper helper, net.minecraft.server.level.ServerPlayer joueur) {
        BlockPos banc = helper.absolutePos(POS);
        helper.getLevel().getBlockState(banc).use(helper.getLevel(), joueur, InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(banc), Direction.UP, banc, false));
    }

    private static boolean paillasseOuverte(GameTestHelper helper, net.minecraft.server.level.ServerPlayer joueur) {
        return joueur.containerMenu instanceof BenchMenu m && m.kind() == BenchKind.DOCTOR
                && m.getType() == BenchRegistry.menu(BenchKind.DOCTOR) && m.pos().equals(helper.absolutePos(POS));
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void leMedecinOuvreLaPaillasse(GameTestHelper helper) {
        JoueurDeTest j = joueur(helper, "PaillasseMedecin", RoleBook.DOCTOR_ROLE_ID);
        try {
            // Le catalogue de chaque métier part à la connexion, chacun sous son métier.
            List<RecipeListPacket> listes = j.listesALaConnexion();
            for (BenchKind kind : BenchKind.values()) {
                List<ResourceLocation> recus = listes.stream().filter(f -> f.kind() == kind)
                        .flatMap(f -> f.recipes().stream()).map(BenchRecipe::id).toList();
                helper.assertTrue(recus.equals(switch (kind) {
                    case ENGINEER -> List.of(ING);
                    case DOCTOR -> List.of(MED);
                    case POLICE, FARMER -> List.of();
                }),
                        "catalogue reçu pour " + kind.id() + " : " + recus);
            }
            j.filesRecues();
            cliquer(helper, j.joueur());
            helper.assertTrue(paillasseOuverte(helper, j.joueur()), "menu : " + j.joueur().containerMenu);
            List<QueuePacket> files = j.filesRecues();
            helper.assertTrue(!files.isEmpty() && files.stream().allMatch(f -> f.kind() == BenchKind.DOCTOR),
                    "la file envoyée est celle du médecin : " + files);
            j.envoyer(new OrderPacket(MED, 1, helper.absolutePos(POS)));
            PlayerWorkshop med = atelier(helper, j.uuid(), BenchKind.DOCTOR);
            helper.assertTrue(med.queue().size() == 1, "commande en file : " + med.queue().size());
            helper.assertTrue(atelier(helper, j.uuid(), BenchKind.ENGINEER).queue().isEmpty(), "rien à l'établi");
            files = j.filesRecues();
            helper.assertTrue(!files.isEmpty() && files.get(files.size() - 1).kind() == BenchKind.DOCTOR
                    && files.get(files.size() - 1).rows().size() == 1, "file renvoyée : " + files);
            // La recette de l'autre catalogue, citée depuis la paillasse : rien.
            j.envoyer(new OrderPacket(ING, 1, helper.absolutePos(POS)));
            helper.assertTrue(med.queue().size() == 1 && j.joueur().getInventory().countItem(Items.IRON_INGOT) == 4,
                    "la recette de l'ingénieur est refusée");
            j.envoyer(new CancelPacket(med.queue().get(0).id()));
            helper.assertTrue(med.queue().isEmpty() && j.joueur().getInventory().countItem(Items.SUGAR_CANE) == 4,
                    "annulation depuis la paillasse");
            helper.succeed();
        } finally {
            ranger(helper, j);
        }
    }

    private static void refuse(GameTestHelper helper, String nom, String role) {
        JoueurDeTest j = joueur(helper, nom, role);
        try {
            j.composantsRecus();
            cliquer(helper, j.joueur());
            helper.assertTrue(j.joueur().containerMenu == j.joueur().inventoryMenu, "aucun menu ne devait s'ouvrir, vu "
                    + j.joueur().containerMenu);
            String cles = j.composantsRecus().toString();
            helper.assertTrue(cles.contains("message.oneforallsurvival.bench.refused.wrong_role.doctor"), "message de refus attendu, vu " + cles);
            helper.succeed();
        } finally {
            ranger(helper, j);
        }
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void unCitoyenNeLOuvrePas(GameTestHelper helper) {
        refuse(helper, "PaillasseCitoyen", RoleBook.DEFAULT_ROLE_ID);
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void unIngenieurNeLOuvrePas(GameTestHelper helper) {
        refuse(helper, "PaillasseIngenieur", RoleBook.ENGINEER_ROLE_ID);
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void lEquipeLOuvre(GameTestHelper helper) {
        JoueurDeTest j = joueur(helper, "PaillasseEquipe", RoleBook.DEFAULT_ROLE_ID);
        var ops = helper.getLevel().getServer().getPlayerList().getOps();
        GameProfile profil = j.joueur().getGameProfile();
        ops.add(new ServerOpListEntry(profil, 4, false));
        try {
            // L'équipe a les deux files ; depuis la paillasse, on n'annule que dans celle du médecin.
            OrderResult r = BenchOrders.order(j.joueur(), BenchKind.ENGINEER, ING, 1, helper.absolutePos(POS));
            helper.assertTrue(r == OrderResult.OK, "commande d'ingénieur : " + r);
            UUID entree = atelier(helper, j.uuid(), BenchKind.ENGINEER).queue().get(0).id();
            cliquer(helper, j.joueur());
            helper.assertTrue(paillasseOuverte(helper, j.joueur()), "menu : " + j.joueur().containerMenu);
            j.envoyer(new CancelPacket(entree));
            helper.assertTrue(atelier(helper, j.uuid(), BenchKind.ENGINEER).queue().size() == 1,
                    "la file de l'ingénieur ne s'annule pas depuis la paillasse");
            helper.succeed();
        } finally {
            ops.remove(profil);
            ranger(helper, j);
        }
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void unFakePlayerNeLOuvrePas(GameTestHelper helper) {
        helper.setBlock(POS, BenchRegistry.block(BenchKind.DOCTOR));
        UUID id = UUID.nameUUIDFromBytes("PaillasseAutomate".getBytes());
        FakePlayer faux = FakePlayerFactory.get(helper.getLevel(), new GameProfile(id, "[Automate]"));
        faux.moveTo(helper.absoluteVec(JOUEUR));
        RoleSavedData.get(helper.getLevel().getServer()).book().assign(id, RoleBook.DOCTOR_ROLE_ID);
        try {
            cliquer(helper, faux);
            helper.assertTrue(!(faux.containerMenu instanceof BenchMenu), "un automate n'ouvre rien");
            OrderResult r = BenchOrders.order(faux, BenchKind.DOCTOR, MED, 1, helper.absolutePos(POS));
            helper.assertTrue(r == OrderResult.WRONG_ROLE, "commande d'un automate : " + r);
            helper.succeed();
        } finally {
            RoleSavedData.get(helper.getLevel().getServer()).book().assign(id, RoleBook.DEFAULT_ROLE_ID);
        }
    }

    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 100)
    public static void lOrdreEstRefuseSiLeRoleSePerdMenuOuvert(GameTestHelper helper) {
        JoueurDeTest j = joueur(helper, "PaillasseDemis", RoleBook.DOCTOR_ROLE_ID);
        try {
            cliquer(helper, j.joueur());
            helper.assertTrue(paillasseOuverte(helper, j.joueur()), "menu ouvert");
            BenchMenu menu = (BenchMenu) j.joueur().containerMenu;
            role(helper, j, RoleBook.DEFAULT_ROLE_ID);
            helper.assertTrue(!menu.stillValid(j.joueur()), "sans le rôle, le menu n'est plus valide");
            j.envoyer(new OrderPacket(MED, 1, helper.absolutePos(POS)));
            helper.assertTrue(atelier(helper, j.uuid(), BenchKind.DOCTOR).queue().isEmpty()
                    && j.joueur().getInventory().countItem(Items.SUGAR_CANE) == 4, "rien commandé, rien prélevé");
            // Ce que fait le tick du joueur quand son menu n'est plus valide.
            j.joueur().doTick();
            helper.assertTrue(j.joueur().containerMenu == j.joueur().inventoryMenu, "le menu devait se fermer");
            helper.succeed();
        } finally {
            ranger(helper, j);
        }
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void unStockSeRetireEtRevient(GameTestHelper helper) {
        JoueurDeTest j = joueur(helper, "PaillasseStock", RoleBook.DOCTOR_ROLE_ID);
        try {
            atelier(helper, j.uuid(), BenchKind.DOCTOR).addToStock(new ItemStack(Items.PAPER, 5));
            atelier(helper, j.uuid(), BenchKind.ENGINEER).addToStock(new ItemStack(Items.EMERALD, 7));
            cliquer(helper, j.joueur());
            j.envoyer(new OpenStockPacket(helper.absolutePos(POS)));
            helper.assertTrue(j.joueur().containerMenu instanceof BenchStockMenu s && s.kind() == BenchKind.DOCTOR,
                    "stock de la paillasse : " + j.joueur().containerMenu);
            BenchStockMenu stock = (BenchStockMenu) j.joueur().containerMenu;
            helper.assertTrue(stock.totalStacks() == 1 && stock.getSlot(0).getItem().is(Items.PAPER),
                    "seul le stock du médecin : " + stock.getSlot(0).getItem());
            stock.clicked(0, 0, ClickType.QUICK_MOVE, j.joueur());
            helper.assertTrue(j.joueur().getInventory().countItem(Items.PAPER) == 5
                    && atelier(helper, j.uuid(), BenchKind.DOCTOR).stock().isEmpty(), "le papier est dans l'inventaire");
            helper.assertTrue(atelier(helper, j.uuid(), BenchKind.ENGINEER).stock().size() == 1,
                    "le stock d'ingénieur n'a pas bougé");
            j.envoyer(new OpenBenchPacket(helper.absolutePos(POS)));
            helper.assertTrue(paillasseOuverte(helper, j.joueur()), "retour à la paillasse : " + j.joueur().containerMenu);
            helper.succeed();
        } finally {
            ranger(helper, j);
        }
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void unAutreEtablAlaPlaceFermeLeMenu(GameTestHelper helper) {
        JoueurDeTest j = joueur(helper, "PaillasseEchange", RoleBook.DOCTOR_ROLE_ID);
        try {
            cliquer(helper, j.joueur());
            BenchMenu menu = (BenchMenu) j.joueur().containerMenu;
            helper.setBlock(POS, BenchRegistry.block(BenchKind.ENGINEER));
            helper.assertTrue(!menu.stillValid(j.joueur()), "un établi d'ingénieur à la place : le menu se ferme");
            helper.succeed();
        } finally {
            ranger(helper, j);
        }
    }
}
