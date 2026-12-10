package dev.oneforallsurvival.economy.town;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.Objects;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.junit.jupiter.api.Test;

/** La forme du bureau du maire, comparée à des boîtes écrites ici en clair, dans les quatre orientations. */
class TreasuryShapeTest {

    // Contour : plateau, caisson, panneau, fond, sous-main, registre, base et manche du tampon, mât, toile.
    private static final double[][] NORTH = {
            {0, 10, 0, 16, 12, 16}, {10, 0, 1, 15, 10, 15}, {1, 0, 1, 3, 10, 15}, {3, 3, 12, 10, 10, 13},
            {4, 12, 2, 12, 12.25, 9}, {10, 12, 9, 15, 13.5, 15}, {2, 12, 10, 5, 13, 13}, {3, 13, 11, 4, 15, 12},
            {7, 12, 13, 7.5, 16, 13.5}, {3.5, 13.5, 13.1, 7, 16, 13.4}};
    private static final double[][] EAST = {
            {0, 10, 0, 16, 12, 16}, {1, 0, 10, 15, 10, 15}, {1, 0, 1, 15, 10, 3}, {3, 3, 3, 4, 10, 10},
            {7, 12, 4, 14, 12.25, 12}, {1, 12, 10, 7, 13.5, 15}, {3, 12, 2, 6, 13, 5}, {4, 13, 3, 5, 15, 4},
            {2.5, 12, 7, 3, 16, 7.5}, {2.6, 13.5, 3.5, 2.9, 16, 7}};
    private static final double[][] SOUTH = {
            {0, 10, 0, 16, 12, 16}, {1, 0, 1, 6, 10, 15}, {13, 0, 1, 15, 10, 15}, {6, 3, 3, 13, 10, 4},
            {4, 12, 7, 12, 12.25, 14}, {1, 12, 1, 6, 13.5, 7}, {11, 12, 3, 14, 13, 6}, {12, 13, 4, 13, 15, 5},
            {8.5, 12, 2.5, 9, 16, 3}, {9, 13.5, 2.6, 12.5, 16, 2.9}};
    private static final double[][] WEST = {
            {0, 10, 0, 16, 12, 16}, {1, 0, 1, 15, 10, 6}, {1, 0, 13, 15, 10, 15}, {12, 3, 6, 13, 10, 13},
            {2, 12, 4, 9, 12.25, 12}, {9, 12, 1, 15, 13.5, 6}, {10, 12, 11, 13, 13, 14}, {11, 13, 12, 12, 15, 13},
            {13, 12, 8.5, 13.5, 16, 9}, {13.1, 13.5, 9, 13.4, 16, 12.5}};

    @Test
    void leContourSuitLeBlocDansLesQuatreOrientations() {
        meme(NORTH, TreasuryShape.outline(Direction.NORTH), "nord");
        meme(EAST, TreasuryShape.outline(Direction.EAST), "est");
        meme(SOUTH, TreasuryShape.outline(Direction.SOUTH), "sud");
        meme(WEST, TreasuryShape.outline(Direction.WEST), "ouest");
    }

    @Test
    void laCollisionEstLeMeubleSeul() {
        meme(java.util.Arrays.copyOf(NORTH, 4), TreasuryShape.collision(Direction.NORTH), "nord");
        meme(java.util.Arrays.copyOf(EAST, 4), TreasuryShape.collision(Direction.EAST), "est");
        meme(java.util.Arrays.copyOf(SOUTH, 4), TreasuryShape.collision(Direction.SOUTH), "sud");
        meme(java.util.Arrays.copyOf(WEST, 4), TreasuryShape.collision(Direction.WEST), "ouest");
        assertEquals(1.0D, TreasuryShape.outline(Direction.NORTH).max(Direction.Axis.Y), "le drapeau monte à 16");
        assertEquals(0.75D, TreasuryShape.collision(Direction.NORTH).max(Direction.Axis.Y), "on marche à 12");
    }

    @Test
    void leModeleADesBoitesQueLeContourAToutes() throws IOException {
        try (Reader reader = new InputStreamReader(Objects.requireNonNull(TreasuryShapeTest.class
                .getResourceAsStream("/assets/oneforallsurvival/models/block/treasury.json")), StandardCharsets.UTF_8)) {
            JsonObject model = JsonParser.parseReader(reader).getAsJsonObject();
            VoxelShape drawn = Shapes.empty();
            for (JsonElement element : model.getAsJsonArray("elements")) {
                JsonArray from = element.getAsJsonObject().getAsJsonArray("from");
                JsonArray to = element.getAsJsonObject().getAsJsonArray("to");
                drawn = Shapes.or(drawn, Shapes.box(from.get(0).getAsDouble() / 16, from.get(1).getAsDouble() / 16,
                        from.get(2).getAsDouble() / 16, to.get(0).getAsDouble() / 16, to.get(1).getAsDouble() / 16,
                        to.get(2).getAsDouble() / 16));
            }
            assertFalse(Shapes.joinIsNotEmpty(drawn, TreasuryShape.outline(Direction.NORTH), BooleanOp.NOT_SAME),
                    "le modèle et le contour doivent occuper le même volume");
        }
    }

    private static void meme(double[][] expected, VoxelShape actual, String side) {
        VoxelShape shape = Shapes.empty();
        for (double[] b : expected) {
            shape = Shapes.or(shape, Shapes.box(b[0] / 16, b[1] / 16, b[2] / 16, b[3] / 16, b[4] / 16, b[5] / 16));
        }
        assertFalse(Shapes.joinIsNotEmpty(shape, actual, BooleanOp.NOT_SAME), side + " : " + actual.toAabbs());
    }
}
