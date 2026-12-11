package dev.oneforallsurvival.dev;

import dev.oneforallsurvival.medical.DownedState;
import dev.oneforallsurvival.medical.MedicalEffects;
import dev.oneforallsurvival.medical.MedicalRegistry;
import dev.oneforallsurvival.police.PoliceRegistry;
import dev.oneforallsurvival.police.cell.CellDoorBlock;
import dev.oneforallsurvival.police.cell.CellRules;
import dev.oneforallsurvival.police.cell.CellRules.Result;
import dev.oneforallsurvival.role.RoleBook;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * La porte de cellule et le volume clos (lot P2, tâche 5). La salle d'essai : une coque de pierre autour de huit cases
 * (x 2 à 3, y 2 à 3, z 2 à 3), la porte dans la paroi ouest.
 */
@GameTestHolder("oneforallsurvival")
@PrefixGameTestTemplate(false)
public final class PorteCelluleGameTests {

    private static final String LOT = "police_porte";
    /** Son explosion déborde sur les essais voisins : seul dans son lot. */
    private static final String LOT_FORCE = "police_porte_force";

    private static final BlockPos FEET = new BlockPos(2, 2, 2);
    private static final BlockPos DOOR = new BlockPos(1, 2, 2);

    private PorteCelluleGameTests() {}

    @AfterBatch(batch = LOT)
    public static void apres(ServerLevel level) {
        SoinsGameTests.apres(level);
    }

    @AfterBatch(batch = LOT_FORCE)
    public static void apresForce(ServerLevel level) {
        SoinsGameTests.apres(level);
    }

    private static BlockState porte(Direction facing, DoubleBlockHalf half) {
        return PoliceRegistry.CELL_DOOR.get().defaultBlockState().setValue(DoorBlock.FACING, facing)
                .setValue(DoorBlock.HALF, half);
    }

    private static void poserPorte(GameTestHelper helper, BlockPos pos, Direction facing) {
        ServerLevel level = helper.getLevel();
        BlockPos abs = helper.absolutePos(pos);
        int flags = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
        level.setBlock(abs, porte(facing, DoubleBlockHalf.LOWER), flags);
        level.setBlock(abs.above(), porte(facing, DoubleBlockHalf.UPPER), flags);
    }

    /** La coque : barreaux au nord, vitres au sud, pierre ailleurs ; la porte à l'ouest. */
    private static void salle(GameTestHelper helper) {
        for (int x = 1; x <= 4; x++) {
            for (int y = 1; y <= 4; y++) {
                for (int z = 1; z <= 4; z++) {
                    boolean dedans = x > 1 && x < 4 && y > 1 && y < 4 && z > 1 && z < 4;
                    Block bloc = dedans ? Blocks.AIR : z == 1 ? Blocks.IRON_BARS : z == 4 ? Blocks.GLASS_PANE
                            : Blocks.STONE;
                    helper.setBlock(new BlockPos(x, y, z), bloc);
                }
            }
        }
        poserPorte(helper, DOOR, Direction.EAST);
    }

    private static Result lire(GameTestHelper helper, BlockPos feet, BlockPos door) {
        return CellRules.scan(helper.getLevel(), helper.absolutePos(feet), helper.absolutePos(door)).result();
    }

    private static BlockState etat(GameTestHelper helper, BlockPos pos) {
        return helper.getLevel().getBlockState(helper.absolutePos(pos));
    }

    private static boolean ouverte(GameTestHelper helper) {
        return etat(helper, DOOR).getValue(DoorBlock.OPEN) && etat(helper, DOOR.above()).getValue(DoorBlock.OPEN);
    }

    private static boolean fermee(GameTestHelper helper) {
        return !etat(helper, DOOR).getValue(DoorBlock.OPEN) && !etat(helper, DOOR.above()).getValue(DoorBlock.OPEN);
    }

    private static boolean verrouillee(GameTestHelper helper) {
        return etat(helper, DOOR).getValue(CellDoorBlock.LOCKED)
                && etat(helper, DOOR.above()).getValue(CellDoorBlock.LOCKED);
    }

    /** Clic droit sur la porte, comme le jeu le fait : événements, accroupissement, objet en main. */
    private static void clic(GameTestHelper helper, JoueurDeTest j, boolean accroupi) {
        ServerPlayer p = j.joueur();
        p.setShiftKeyDown(accroupi);
        BlockPos abs = helper.absolutePos(DOOR);
        p.gameMode.useItemOn(p, helper.getLevel(), p.getItemInHand(InteractionHand.MAIN_HAND),
                InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(abs), Direction.WEST, abs, false));
        p.setShiftKeyDown(false);
    }

    private static JoueurDeTest dehors(SoinsGameTests.Scene s, String nom, String role, double z) {
        JoueurDeTest j = s.joueur(nom, role, new Vec3(0.5, 1, z));
        j.joueur().getInventory().clearContent();
        return j;
    }

    private static void vider(GameTestHelper helper, int x1, int y1, int z1, int x2, int y2, int z2) {
        for (BlockPos p : BlockPos.betweenClosed(x1, y1, z1, x2, y2, z2)) {
            helper.getLevel().setBlock(helper.absolutePos(p), Blocks.AIR.defaultBlockState(),
                    Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        }
    }

    /** Une charge de TNT en {@code pos}, les joueurs mis à l'abri le temps du souffle. */
    private static void sauter(GameTestHelper helper, BlockPos pos, JoueurDeTest... abri) {
        Vec3[] places = new Vec3[abri.length];
        for (int i = 0; i < abri.length; i++) {
            places[i] = abri[i].joueur().position();
            abri[i].joueur().teleportTo(places[i].x, places[i].y + 40, places[i].z);
        }
        // Le centre à l'air libre : un bloc plein autour de la charge l'étouffe.
        helper.setBlock(pos, Blocks.AIR);
        Vec3 centre = Vec3.atCenterOf(helper.absolutePos(pos));
        helper.getLevel().explode(null, centre.x, centre.y, centre.z, 4.0f, Level.ExplosionInteraction.TNT);
        for (int i = 0; i < abri.length; i++) {
            abri[i].joueur().teleportTo(places[i].x, places[i].y, places[i].z);
        }
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void barreauxEtVitresFontParoi(GameTestHelper helper) {
        salle(helper);
        var cell = CellRules.scan(helper.getLevel(), helper.absolutePos(FEET), helper.absolutePos(DOOR));
        helper.assertTrue(cell.result() == Result.OK && cell.inside().size() == 8,
                "huit cases entre barreaux et vitres : " + cell.result() + " " + cell.inside().size());
        helper.assertTrue(lire(helper, FEET, DOOR.above()) == Result.OK, "la moitié haute désigne la même porte");
        helper.assertTrue(lire(helper, DOOR, DOOR) == Result.OK, "détenu dans l'embrasure");
        helper.setBlock(FEET, Blocks.WHITE_CARPET);
        helper.assertTrue(lire(helper, FEET, DOOR) == Result.OK, "un tapis sous les pieds");
        helper.setBlock(FEET, Blocks.AIR);

        helper.setBlock(new BlockPos(4, 2, 2), Blocks.AIR);
        Result perce = lire(helper, FEET, DOOR);
        helper.assertTrue(perce == Result.OPEN, "un trou : " + perce);
        helper.setBlock(new BlockPos(4, 2, 2), Blocks.STONE);

        // La porte dans chacune des quatre parois, tournée vers l'intérieur ou vers l'extérieur.
        helper.setBlock(DOOR, Blocks.STONE);
        helper.setBlock(DOOR.above(), Blocks.STONE);
        BlockPos[] places = {new BlockPos(1, 2, 3), new BlockPos(4, 2, 3), new BlockPos(3, 2, 1),
                new BlockPos(3, 2, 4)};
        Direction[] cotes = {Direction.WEST, Direction.EAST, Direction.NORTH, Direction.SOUTH};
        for (int i = 0; i < places.length; i++) {
            BlockState avant = etat(helper, places[i]);
            BlockState avantHaut = etat(helper, places[i].above());
            for (Direction facing : new Direction[] {cotes[i], cotes[i].getOpposite()}) {
                poserPorte(helper, places[i], facing);
                Result r = lire(helper, FEET, places[i]);
                helper.assertTrue(r == Result.OK, "paroi " + cotes[i] + ", porte vers " + facing + " : " + r);
            }
            for (Direction facing : new Direction[] {cotes[i].getClockWise(), cotes[i].getCounterClockWise()}) {
                poserPorte(helper, places[i], facing);
                Result r = lire(helper, FEET, places[i]);
                helper.assertTrue(r == Result.DOOR_NOT_IN_WALL, "porte de travers, paroi " + cotes[i] + " : " + r);
            }
            int flags = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
            helper.getLevel().setBlock(helper.absolutePos(places[i]), avant, flags);
            helper.getLevel().setBlock(helper.absolutePos(places[i].above()), avantHaut, flags);
        }
        vider(helper, 1, 1, 1, 4, 4, 4);

        // Trop grand : 100 cases closes, loin au-dessus des autres essais.
        for (BlockPos p : BlockPos.betweenClosed(0, 19, 0, 6, 24, 6)) {
            boolean dedans = p.getX() > 0 && p.getX() < 6 && p.getY() > 19 && p.getY() < 24 && p.getZ() > 0
                    && p.getZ() < 6;
            helper.setBlock(p.immutable(), dedans ? Blocks.AIR : Blocks.STONE);
        }
        poserPorte(helper, new BlockPos(0, 20, 2), Direction.EAST);
        Result grand = lire(helper, new BlockPos(2, 20, 2), new BlockPos(0, 20, 2));
        vider(helper, 0, 19, 0, 6, 24, 6);
        helper.assertTrue(grand == Result.TOO_BIG, "cent cases : " + grand);
        helper.succeed();
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void uneAutrePorteInvalide(GameTestHelper helper) {
        salle(helper);
        BlockPos paroi = new BlockPos(4, 2, 2);
        for (Block autre : new Block[] {Blocks.OAK_TRAPDOOR, Blocks.OAK_FENCE_GATE}) {
            helper.getLevel().setBlock(helper.absolutePos(paroi), autre.defaultBlockState(),
                    Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
            Result r = lire(helper, FEET, DOOR);
            helper.assertTrue(r == Result.OTHER_OPENING, autre + " : " + r);
        }
        helper.getLevel().setBlock(helper.absolutePos(paroi),
                Blocks.OAK_DOOR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        Result bois = lire(helper, FEET, DOOR);
        helper.assertTrue(bois == Result.OTHER_OPENING, "porte de bois : " + bois);
        poserPorte(helper, paroi, Direction.WEST);
        Result seconde = lire(helper, FEET, DOOR);
        helper.assertTrue(seconde == Result.OTHER_OPENING, "seconde porte de cellule : " + seconde);
        helper.setBlock(paroi, Blocks.STONE);
        helper.setBlock(paroi.above(), Blocks.STONE);

        BlockPos abs = helper.absolutePos(DOOR);
        helper.getLevel().setBlock(abs, etat(helper, DOOR).setValue(DoorBlock.OPEN, true), Block.UPDATE_CLIENTS);
        Result ouverte = lire(helper, FEET, DOOR);
        helper.assertTrue(ouverte == Result.DOOR_OPEN, "porte ouverte : " + ouverte);
        // La vraie porte retirée, sinon elle borde la salle et compte comme une seconde porte.
        helper.setBlock(DOOR, Blocks.STONE);
        helper.setBlock(DOOR.above(), Blocks.STONE);
        poserPorte(helper, new BlockPos(6, 2, 6), Direction.EAST);
        Result ailleurs = lire(helper, FEET, new BlockPos(6, 2, 6));
        helper.assertTrue(ailleurs == Result.DOOR_NOT_IN_WALL, "porte hors de la cellule : " + ailleurs);
        vider(helper, 6, 2, 6, 6, 3, 6);
        vider(helper, 1, 1, 1, 4, 4, 4);
        helper.succeed();
    }

    @GameTest(template = "test/plancher", batch = LOT_FORCE, timeoutTicks = 100)
    public static void laPorteVerrouilleeNeSOuvrePasSansLaPolice(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        JoueurDeTest civil = dehors(s, "pc_cit", RoleBook.DEFAULT_ROLE_ID, 2.5);
        JoueurDeTest police = dehors(s, "pc_pol", RoleBook.POLICE_ROLE_ID, 3.5);
        salle(helper);
        ServerLevel level = helper.getLevel();
        BlockPos abs = helper.absolutePos(DOOR);
        ((CellDoorBlock) PoliceRegistry.CELL_DOOR.get()).setLocked(level, abs, true);
        helper.assertTrue(verrouillee(helper), "verrouillée");

        clic(helper, civil, false);
        clic(helper, civil, true);
        helper.assertTrue(fermee(helper) && verrouillee(helper), "à la main : fermée");

        BlockPos signal = DOOR.west();
        helper.setBlock(signal, Blocks.REDSTONE_BLOCK);
        helper.assertTrue(fermee(helper) && !etat(helper, DOOR).getValue(DoorBlock.POWERED), "redstone voisine");
        // Posée à côté d'un bloc alimenté : fermée aussi.
        BlockPos pose = new BlockPos(0, 2, 6);
        helper.setBlock(pose.below(), Blocks.STONE);
        helper.setBlock(pose, Blocks.AIR);
        helper.setBlock(pose.above(), Blocks.AIR);
        helper.setBlock(pose.west(), Blocks.REDSTONE_BLOCK);
        civil.joueur().setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(PoliceRegistry.CELL_DOOR_ITEM.get()));
        BlockPos sol = helper.absolutePos(pose.below());
        civil.joueur().getMainHandItem().useOn(new UseOnContext(civil.joueur(), InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(sol).add(0, 0.5, 0), Direction.UP, sol, false)));
        civil.joueur().getInventory().clearContent();
        BlockState posee = etat(helper, pose);
        helper.assertTrue(posee.is(PoliceRegistry.CELL_DOOR.get()) && !posee.getValue(DoorBlock.OPEN),
                "posée fermée près de la redstone : " + posee);
        vider(helper, -1, 2, 6, 0, 3, 6);

        helper.assertTrue(!civil.joueur().gameMode.destroyBlock(abs), "un civil ne la casse pas");
        helper.assertTrue(!civil.joueur().gameMode.destroyBlock(abs.above()), "ni par le haut");
        helper.assertTrue(etat(helper, DOOR).is(PoliceRegistry.CELL_DOOR.get()), "toujours là");
        helper.setBlock(DOOR.below(), Blocks.AIR);
        helper.assertTrue(etat(helper, DOOR).is(PoliceRegistry.CELL_DOOR.get())
                && etat(helper, DOOR.above()).is(PoliceRegistry.CELL_DOOR.get()), "tient sans son support");
        // Témoin : la même charge emporte la porte déverrouillée.
        salle(helper);
        sauter(helper, signal, civil, police);
        helper.assertTrue(!etat(helper, DOOR).is(PoliceRegistry.CELL_DOOR.get()), "témoin : la charge emporte la porte");
        salle(helper);
        ((CellDoorBlock) PoliceRegistry.CELL_DOOR.get()).setLocked(level, abs, true);
        sauter(helper, signal, civil, police);
        helper.assertTrue(etat(helper, DOOR).is(PoliceRegistry.CELL_DOOR.get())
                && etat(helper, DOOR.above()).is(PoliceRegistry.CELL_DOOR.get()) && fermee(helper), "explosion");

        // Un piston qui pousse la porte : il ne bouge pas.
        salle(helper);
        ((CellDoorBlock) PoliceRegistry.CELL_DOOR.get()).setLocked(level, abs, true);
        BlockPos piston = DOOR.west();
        helper.setBlock(piston, Blocks.PISTON.defaultBlockState().setValue(PistonBaseBlock.FACING, Direction.EAST));
        helper.setBlock(piston.below(), Blocks.REDSTONE_BLOCK);
        helper.setBlock(piston.north(), Blocks.REDSTONE_BLOCK);
        helper.runAfterDelay(10, () -> {
            try {
                helper.assertTrue(etat(helper, DOOR).is(PoliceRegistry.CELL_DOOR.get()) && fermee(helper)
                        && verrouillee(helper), "piston : " + etat(helper, DOOR));
                helper.assertTrue(!etat(helper, piston).getValue(PistonBaseBlock.EXTENDED), "le piston bute");
                helper.assertTrue(police.joueur().gameMode.destroyBlock(abs), "un policier la casse");
                helper.assertTrue(!etat(helper, DOOR).is(PoliceRegistry.CELL_DOOR.get()), "cassée");
            } finally {
                vider(helper, 0, 1, 1, 4, 4, 4);
                s.ranger();
            }
            helper.succeed();
        });
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void lePolicierVerrouille(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        JoueurDeTest civil = dehors(s, "pv_cit", RoleBook.DEFAULT_ROLE_ID, 2.5);
        JoueurDeTest police = dehors(s, "pv_pol", RoleBook.POLICE_ROLE_ID, 3.5);
        ServerPlayer agent = police.joueur();
        try {
            salle(helper);
            clic(helper, civil, true);
            helper.assertTrue(!etat(helper, DOOR).getValue(CellDoorBlock.LOCKED), "un civil ne verrouille pas");
            clic(helper, civil, false);
            // Quel que soit l'effet du clic accroupi du civil, repartir d'une porte fermée.
            if (!fermee(helper)) {
                clic(helper, civil, false);
            }
            agent.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.STICK));
            clic(helper, police, true);
            helper.assertTrue(!etat(helper, DOOR).getValue(CellDoorBlock.LOCKED), "pas avec un objet en main");
            agent.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);

            clic(helper, police, true);
            helper.assertTrue(verrouillee(helper) && fermee(helper), "verrouillée des deux moitiés");
            clic(helper, civil, false);
            helper.assertTrue(fermee(helper), "le civil bute");
            clic(helper, police, false);
            helper.assertTrue(ouverte(helper) && verrouillee(helper), "le policier l'ouvre, elle reste verrouillée");
            clic(helper, civil, false);
            helper.assertTrue(ouverte(helper), "le civil ne la referme pas");
            clic(helper, police, true);
            helper.assertTrue(!etat(helper, DOOR).getValue(CellDoorBlock.LOCKED)
                    && !etat(helper, DOOR.above()).getValue(CellDoorBlock.LOCKED), "déverrouillée");
            helper.assertTrue(ouverte(helper), "déverrouiller ne la bouge pas");
            clic(helper, police, true);
            helper.assertTrue(verrouillee(helper) && fermee(helper), "verrouiller une porte ouverte la ferme");
            clic(helper, police, true);

            try {
                DownedState.put(agent, new DownedState(6000, helper.getLevel().getGameTime()));
                clic(helper, police, true);
                helper.assertTrue(!etat(helper, DOOR).getValue(CellDoorBlock.LOCKED), "pas à terre");
            } finally {
                DownedState.clear(agent);
                MedicalEffects.remove(agent, MedicalRegistry.DOWNED.get());
                agent.setForcedPose(null);
            }
        } finally {
            vider(helper, 1, 1, 1, 4, 4, 4);
            s.ranger();
        }
        helper.succeed();
    }

    @GameTest(template = "test/plancher", batch = LOT)
    public static void deverrouilleeToutLeMondeLOuvre(GameTestHelper helper) {
        SoinsGameTests.Scene s = new SoinsGameTests.Scene(helper);
        JoueurDeTest civil = dehors(s, "pd_cit", RoleBook.DEFAULT_ROLE_ID, 2.5);
        try {
            salle(helper);
            clic(helper, civil, false);
            helper.assertTrue(ouverte(helper), "ouverte à la main : " + etat(helper, DOOR));
            clic(helper, civil, false);
            helper.assertTrue(fermee(helper), "refermée");
            helper.assertTrue(civil.joueur().gameMode.destroyBlock(helper.absolutePos(DOOR)), "déverrouillée, il la casse");
        } finally {
            vider(helper, 1, 1, 1, 4, 4, 4);
            s.ranger();
        }
        helper.succeed();
    }
}
