package dev.oneforallsurvival.economy.town;

import net.minecraft.core.Direction;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * La forme exacte du bureau du maire (lot maire M2) : les boîtes du modèle {@code block/treasury}, tournées avec le
 * bloc. Deux formes : le <b>contour</b> (meuble et objets posés) et la <b>collision</b> (le meuble seul : on ne se
 * perche ni sur le drapeau ni sur le tampon). Classe à part du bloc pour être essayée sans le jeu.
 */
final class TreasuryShape {

    /** Le meuble, face au nord, en pixels : plateau, caisson à tiroirs, panneau latéral, fond. */
    private static final double[][] FURNITURE = {
            {0, 10, 0, 16, 12, 16},
            {10, 0, 1, 15, 10, 15},
            {1, 0, 1, 3, 10, 15},
            {3, 3, 12, 10, 10, 13}};

    /** Les objets posés : sous-main, registre, base et manche du tampon, mât et toile du drapeau. */
    private static final double[][] OBJECTS = {
            {4, 12, 2, 12, 12.25, 9},
            {10, 12, 9, 15, 13.5, 15},
            {2, 12, 10, 5, 13, 13},
            {3, 13, 11, 4, 15, 12},
            {7, 12, 13, 7.5, 16, 13.5},
            {3.5, 13.5, 13.1, 7, 16, 13.4}};

    private static final VoxelShape[] COLLISION = turned(FURNITURE);
    private static final VoxelShape[] OUTLINE = outline();

    private TreasuryShape() {}

    static VoxelShape outline(Direction facing) {
        return OUTLINE[facing.get2DDataValue()];
    }

    static VoxelShape collision(Direction facing) {
        return COLLISION[facing.get2DDataValue()];
    }

    private static VoxelShape[] outline() {
        VoxelShape[] objects = turned(OBJECTS);
        VoxelShape[] out = new VoxelShape[4];
        for (int i = 0; i < out.length; i++) {
            out[i] = Shapes.or(COLLISION[i], objects[i]).optimize();
        }
        return out;
    }

    /** Les quatre orientations des boîtes écrites face au nord, rangées par {@code get2DDataValue}. */
    private static VoxelShape[] turned(double[][] north) {
        VoxelShape[] shapes = new VoxelShape[4];
        double[][] boxes = north;
        for (Direction direction : new Direction[] {Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST}) {
            VoxelShape shape = Shapes.empty();
            double[][] next = new double[boxes.length][];
            for (int i = 0; i < boxes.length; i++) {
                double[] b = boxes[i];
                shape = Shapes.or(shape, Shapes.box(b[0] / 16.0D, b[1] / 16.0D, b[2] / 16.0D, b[3] / 16.0D,
                        b[4] / 16.0D, b[5] / 16.0D));
                // Un quart de tour dans le sens du blockstate (y + 90) : le nord part à l'est.
                next[i] = new double[] {16 - b[5], b[1], b[0], 16 - b[2], b[4], b[3]};
            }
            shapes[direction.get2DDataValue()] = shape.optimize();
            boxes = next;
        }
        return shapes;
    }
}
