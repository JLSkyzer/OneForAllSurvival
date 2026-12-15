package dev.oneforallsurvival.farm.greenhouse;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.Set;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

class GreenhouseScanTest {

    /** Un monde de cases : murs pleins, vitres, ciel au-dessus de y = 20. */
    private static final class Grid implements GreenhouseScan.World {
        final Set<BlockPos> stone = new HashSet<>();
        final Set<BlockPos> glass = new HashSet<>();

        /** Une boîte creuse de {@code w x h x d} intérieur, de coin (1,1,1) ; sol de pierre, parois et toit de verre. */
        static Grid box(int w, int h, int d) {
            Grid g = new Grid();
            for (int x = 0; x <= w + 1; x++) {
                for (int y = 0; y <= h + 1; y++) {
                    for (int z = 0; z <= d + 1; z++) {
                        boolean edge = x == 0 || x == w + 1 || y == 0 || y == h + 1 || z == 0 || z == d + 1;
                        if (!edge) {
                            continue;
                        }
                        (y == 0 ? g.stone : g.glass).add(new BlockPos(x, y, z));
                    }
                }
            }
            return g;
        }

        @Override
        public boolean wall(BlockPos pos) {
            return stone.contains(pos) || glass.contains(pos);
        }

        @Override
        public boolean glass(BlockPos pos) {
            return glass.contains(pos);
        }

        @Override
        public boolean exposed(BlockPos pos) {
            return !wall(pos) && pos.getY() > 3 + 0 && !roofAbove(pos);
        }

        private boolean roofAbove(BlockPos pos) {
            for (int y = pos.getY() + 1; y < 40; y++) {
                if (wall(new BlockPos(pos.getX(), y, pos.getZ()))) {
                    return true;
                }
            }
            return false;
        }
    }

    private static final BlockPos CONTROLLER = new BlockPos(2, 1, 2);

    private static GreenhouseScan.Result scan(Grid g) {
        g.stone.add(CONTROLLER);
        return GreenhouseScan.scan(CONTROLLER, g, 16, 8);
    }

    @Test
    void aClosedGlassBoxIsComplete() {
        GreenhouseScan.Result r = scan(Grid.box(5, 3, 5));
        assertTrue(r.complete());
        assertEquals(5 * 3 * 5 - 1, r.cells().size()); // le contrôleur occupe une case
    }

    @Test
    void aMissingPaneInAWallIsFoundAtTheHole() {
        Grid g = Grid.box(5, 3, 5);
        BlockPos hole = new BlockPos(0, 2, 3);
        g.glass.remove(hole);
        GreenhouseScan.Result r = scan(g);
        assertEquals(GreenhouseScan.Status.OPEN, r.status());
        assertEquals(hole, r.at());
    }

    @Test
    void aMissingPaneInTheRoofIsFoundAtTheHole() {
        Grid g = Grid.box(5, 3, 5);
        BlockPos hole = new BlockPos(3, 4, 3);
        g.glass.remove(hole);
        GreenhouseScan.Result r = scan(g);
        assertEquals(GreenhouseScan.Status.OPEN, r.status());
        assertEquals(hole, r.at());
    }

    @Test
    void aStoneWallIsAccepted() {
        Grid g = Grid.box(5, 3, 5);
        for (BlockPos p : Set.copyOf(g.glass)) {
            if (p.getX() == 0 && p.getY() >= 1 && p.getY() <= 3) {
                g.glass.remove(p);
                g.stone.add(p);
            }
        }
        assertTrue(scan(g).complete());
    }

    @Test
    void aStoneRoofIsNotGlass() {
        Grid g = Grid.box(5, 3, 5);
        BlockPos roof = new BlockPos(3, 4, 3);
        g.glass.remove(roof);
        g.stone.add(roof);
        GreenhouseScan.Result r = scan(g);
        assertEquals(GreenhouseScan.Status.ROOF_NOT_GLASS, r.status());
        assertEquals(roof, r.at());
    }

    @Test
    void tooWideAndTooTallAreRefused() {
        assertEquals(GreenhouseScan.Status.TOO_BIG, scan(Grid.box(17, 2, 3)).status());
        assertEquals(GreenhouseScan.Status.TOO_BIG, scan(Grid.box(3, 9, 3)).status());
        assertTrue(scan(Grid.box(16, 8, 16)).complete());
    }

    @Test
    void aControllerWalledInHasNoSpace() {
        Grid g = new Grid();
        g.stone.add(CONTROLLER);
        for (net.minecraft.core.Direction d : net.minecraft.core.Direction.values()) {
            g.stone.add(CONTROLLER.relative(d));
        }
        assertEquals(GreenhouseScan.Status.NO_SPACE, GreenhouseScan.scan(CONTROLLER, g, 16, 8).status());
    }

    @Test
    void aSolidPillarOrFurnitureInsideKeepsItComplete() {
        Grid g = Grid.box(5, 3, 5);
        g.stone.add(new BlockPos(4, 1, 4));
        g.stone.add(new BlockPos(4, 2, 4));
        GreenhouseScan.Result r = scan(g);
        assertTrue(r.complete());
        assertTrue(!r.cells().contains(new BlockPos(4, 1, 4)));
    }

    @Test
    void anOpenSkyWithNoThroatIsStillReported() {
        Grid g = Grid.box(5, 3, 5);
        for (BlockPos p : Set.copyOf(g.glass)) {
            if (p.getY() == 4) {
                g.glass.remove(p); // plus de toit du tout
            }
        }
        GreenhouseScan.Result r = scan(g);
        assertEquals(GreenhouseScan.Status.OPEN, r.status());
        assertNotNull(r.at());
    }
}
