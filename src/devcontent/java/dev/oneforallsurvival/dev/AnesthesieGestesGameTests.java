package dev.oneforallsurvival.dev;

import dev.oneforallsurvival.hospital.HospitalRegistry;
import dev.oneforallsurvival.hospital.lying.LyingService;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ServerboundContainerClickPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * L'inventaire sous anesthésie (lot M5, question de la revue) : le patient endormi ne range, ne jette ni ne change de
 * main rien, quels que soient les paquets qu'il envoie, et un écran de conteneur se referme. Allongé mais éveillé, il
 * garde ses gestes d'inventaire (témoin).
 */
@GameTestHolder("oneforallsurvival")
@PrefixGameTestTemplate(false)
public final class AnesthesieGestesGameTests {

    static final String LOT = "hopital_anesthesie_gestes";

    private static final BlockPos TABLE = new BlockPos(3, 1, 3);
    /** La première case de la barre dans le menu d'inventaire. */
    private static final int BARRE_0 = 36;

    private AnesthesieGestesGameTests() {}

    @AfterBatch(batch = LOT)
    public static void apres(ServerLevel level) {
        SoinsGameTests.apres(level);
    }

    private static JoueurDeTest allonge(GameTestHelper helper, SoinsGameTests.Scene s, String nom) {
        LyingService.bindTable();
        helper.setBlock(TABLE, AllongeGameTests.table());
        JoueurDeTest j = BlesseGameTests.joueur(s, nom, 3.5, 5.5);
        StationsGameTests.clic(helper, j, TABLE, ItemStack.EMPTY, false);
        helper.assertTrue(LyingService.isLying(j.joueur()), "allongé : " + nom);
        j.joueur().getInventory().clearContent();
        j.joueur().getInventory().selected = 0;
        return j;
    }

    private static void endormir(ServerPlayer p) {
        p.addEffect(new MobEffectInstance(HospitalRegistry.ANAESTHETISED.get(), 400, 0, false, false, true));
    }

    /** Le clic gauche sur une case, par le vrai paquet du client. */
    private static void cliquerCase(JoueurDeTest j, int slot, int button, ClickType type) {
        var menu = j.joueur().containerMenu;
        j.envoyerVanille(new ServerboundContainerClickPacket(menu.containerId, menu.getStateId(), slot, button, type,
                ItemStack.EMPTY, new Int2ObjectOpenHashMap<>()), ServerboundContainerClickPacket::new);
    }

    private static void touche(JoueurDeTest j, ServerboundPlayerActionPacket.Action action) {
        j.envoyerVanille(new ServerboundPlayerActionPacket(action, BlockPos.ZERO, Direction.DOWN),
                ServerboundPlayerActionPacket::new);
    }

    private static int auSol(GameTestHelper helper) {
        return helper.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(helper.absolutePos(TABLE)).inflate(5))
                .stream().filter(e -> e.getItem().is(Items.DIAMOND)).mapToInt(e -> e.getItem().getCount()).sum();
    }

    /** Endormi, un clic dans l'inventaire ne prend, ne déplace ni ne jette rien ; éveillé, le même clic prend la pile. */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 100)
    public static void endormiOnNeRangeRien(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        JoueurDeTest j = allonge(helper, s, "an_range");
        ServerPlayer p = j.joueur();
        p.getInventory().setItem(0, new ItemStack(Items.DIAMOND, 5));
        cliquerCase(j, BARRE_0, 0, ClickType.PICKUP);
        helper.assertTrue(p.containerMenu.getCarried().is(Items.DIAMOND), "témoin éveillé : la pile est prise "
                + p.containerMenu.getCarried());
        cliquerCase(j, BARRE_0, 0, ClickType.PICKUP);
        helper.assertTrue(p.getInventory().getItem(0).getCount() == 5, "témoin éveillé : la pile est reposée");
        endormir(p);
        cliquerCase(j, BARRE_0, 0, ClickType.PICKUP);
        helper.assertTrue(p.containerMenu.getCarried().isEmpty() && p.getInventory().getItem(0).getCount() == 5,
                "endormi : rien ne se prend, curseur " + p.containerMenu.getCarried());
        cliquerCase(j, BARRE_0, 0, ClickType.QUICK_MOVE);
        helper.assertTrue(p.getInventory().getItem(0).getCount() == 5, "endormi : rien ne se déplace au clic majuscule");
        cliquerCase(j, BARRE_0, 1, ClickType.THROW);
        helper.assertTrue(p.getInventory().getItem(0).getCount() == 5 && auSol(helper) == 0,
                "endormi : rien ne se jette depuis l'écran, au sol " + auSol(helper));
        helper.succeed();
    }

    /** Endormi, la touche de jet et l'échange de mains ne font rien ; éveillé, la touche de jet lâche l'objet. */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 100)
    public static void endormiOnNeJetteRien(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        JoueurDeTest j = allonge(helper, s, "an_jette");
        ServerPlayer p = j.joueur();
        p.getInventory().setItem(0, new ItemStack(Items.DIAMOND, 5));
        touche(j, ServerboundPlayerActionPacket.Action.DROP_ITEM);
        helper.assertTrue(p.getInventory().countItem(Items.DIAMOND) == 4 && auSol(helper) == 1,
                "témoin éveillé : la touche jette un diamant, reste " + p.getInventory().countItem(Items.DIAMOND));
        endormir(p);
        touche(j, ServerboundPlayerActionPacket.Action.DROP_ITEM);
        helper.assertTrue(p.getInventory().countItem(Items.DIAMOND) == 4 && auSol(helper) == 1,
                "endormi : la touche ne jette rien, reste " + p.getInventory().countItem(Items.DIAMOND));
        touche(j, ServerboundPlayerActionPacket.Action.DROP_ALL_ITEMS);
        helper.assertTrue(p.getInventory().countItem(Items.DIAMOND) == 4 && auSol(helper) == 1,
                "endormi : ni la pile entière, reste " + p.getInventory().countItem(Items.DIAMOND));
        touche(j, ServerboundPlayerActionPacket.Action.SWAP_ITEM_WITH_OFFHAND);
        helper.assertTrue(p.getOffhandItem().isEmpty(), "endormi : pas d'échange de mains " + p.getOffhandItem());
        helper.succeed();
    }

    /** Un coffre resté ouvert sur un endormi se referme au tic suivant. */
    @GameTest(template = "test/plancher", batch = LOT, timeoutTicks = 100)
    public static void unCoffreOuvertSeRefermeSurLEndormi(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        JoueurDeTest j = allonge(helper, s, "an_coffre");
        ServerPlayer p = j.joueur();
        p.openMenu(new SimpleMenuProvider((id, inv, joueur) -> ChestMenu.threeRows(id, inv), Component.literal("x")));
        helper.startSequence()
                .thenIdle(3)
                .thenExecute(() -> {
                    helper.assertTrue(p.containerMenu != p.inventoryMenu, "témoin éveillé : le coffre reste ouvert");
                    endormir(p);
                })
                .thenIdle(3)
                .thenExecute(() -> helper.assertTrue(p.containerMenu == p.inventoryMenu,
                        "endormi : le coffre est refermé " + p.containerMenu))
                .thenSucceed();
    }
}
