package dev.oneforallsurvival.dev;

import dev.oneforallsurvival.police.PoliceRegistry;
import dev.oneforallsurvival.police.tape.TapeService;
import dev.oneforallsurvival.police.tape.TapeStore;
import dev.oneforallsurvival.role.RoleBook;
import java.util.List;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/** La bande de scène de crime (lot P3, feature 58) : la tendre, la franchir, la lire, la couper, la retirer. */
@GameTestHolder("oneforallsurvival")
@PrefixGameTestTemplate(false)
public final class BandeGameTests {

    private static final String LOT = "police_bande";

    private BandeGameTests() {}

    /** Clic sur la face d'un bloc à ce point précis. */
    private static void attacher(ServerPlayer p, BlockPos pos, Vec3 point, Direction face) {
        p.gameMode.useItemOn(p, p.serverLevel(), p.getMainHandItem(), InteractionHand.MAIN_HAND,
                new BlockHitResult(point, face, pos, false));
    }

    private static void marcher(ServerPlayer p, Vec3 de, Vec3 a) {
        p.setPos(de);
        TapeService.walked(p);
        p.setPos(a);
        TapeService.walked(p);
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void tendreFranchirCouperEtRetirer(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        ServerLevel level = helper.getLevel();
        TapeStore store = TapeStore.get(level);
        int avant = store.all().size();
        try {
            helper.setBlock(new BlockPos(1, 1, 3), Blocks.STONE);
            helper.setBlock(new BlockPos(1, 2, 3), Blocks.STONE);
            helper.setBlock(new BlockPos(5, 2, 3), Blocks.STONE);
            BlockPos gauche = helper.absolutePos(new BlockPos(1, 2, 3));
            BlockPos droite = helper.absolutePos(new BlockPos(5, 2, 3));
            ServerPlayer agent = MenottesGameTests.joueur(s, "Agent", RoleBook.POLICE_ROLE_ID, 2.5, 1.5).joueur();
            ServerPlayer civil = SerrureGameTests.citoyen(s, "Civil", 3.5, 1.5).joueur();
            MenottesGameTests.enMain(civil, new ItemStack(PoliceRegistry.CRIME_TAPE.get(), 2));
            attacher(civil, gauche, Vec3.atCenterOf(gauche).add(0.5, 0, 0), Direction.EAST);
            helper.assertTrue(civil.getMainHandItem().getTag() == null, "un civil ne tend pas de bande");

            MenottesGameTests.enMain(agent, new ItemStack(PoliceRegistry.CRIME_TAPE.get(), 2));
            attacher(agent, gauche, Vec3.atCenterOf(gauche).add(0.5, 0, 0), Direction.EAST);
            attacher(agent, droite, Vec3.atCenterOf(droite).add(-0.5, 0, 0), Direction.WEST);
            List<TapeStore.Tape> toutes = store.all();
            helper.assertTrue(toutes.size() == avant + 1, "une bande tendue");
            helper.assertTrue(agent.getMainHandItem().getCount() == 1, "un rouleau consommé");
            TapeStore.Tape bande = toutes.get(toutes.size() - 1);
            double y = helper.absolutePos(new BlockPos(3, 1, 3)).getY();
            double z = gauche.getZ() + 0.5;
            double x = gauche.getX() + 2.5;
            marcher(civil, new Vec3(x, y, z - 0.3), new Vec3(x, y, z + 0.3));
            marcher(civil, new Vec3(x, y, z + 0.3), new Vec3(x, y, z - 0.3));
            helper.assertTrue(bande.passages().size() == 1, "noté une fois, pas à chaque pas : "
                    + bande.passages().size());
            helper.assertTrue(bande.passages().get(0).name().equals(civil.getGameProfile().getName()) && !bande.passages().get(0).cut(),
                    "le nom du passant");

            civil.setPos(x, y, z - 1.5);
            civil.lookAt(EntityAnchorArgument.Anchor.EYES, new Vec3(x, gauche.getY() + 0.5, z));
            TapeService.act(civil, bande.id(), true);
            TapeStore.Tape coupee = store.byId(bande.id());
            helper.assertTrue(coupee.cut() && coupee.passages().size() == 2 && coupee.passages().get(1).cut(),
                    "coupée par un civil : la trace reste");
            TapeService.act(civil, bande.id(), true);
            helper.assertTrue(store.byId(bande.id()) != null, "un civil ne la retire pas");

            agent.setPos(x, y, z - 1.5);
            agent.lookAt(EntityAnchorArgument.Anchor.EYES, new Vec3(gauche.getX() + 1.1, gauche.getY() + 0.5, z));
            TapeService.act(agent, bande.id(), true);
            helper.assertTrue(store.byId(bande.id()) != null, "debout, l'agent ne la retire pas");
            agent.setShiftKeyDown(true);
            TapeService.act(agent, bande.id(), true);
            agent.setShiftKeyDown(false);
            helper.assertTrue(store.byId(bande.id()) == null, "accroupi, retirée sans trace");
        } finally {
            store.all().stream().skip(avant).forEach(t -> store.remove(t.id()));
            s.ranger();
        }
        helper.succeed();
    }
}
