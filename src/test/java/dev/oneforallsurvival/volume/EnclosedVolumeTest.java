package dev.oneforallsurvival.volume;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Set;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

class EnclosedVolumeTest {

    /** L'intérieur d'une salle : x, y, z de 0 à la taille moins un. */
    private static Predicate<BlockPos> room(int x, int y, int z) {
        return p -> p.getX() >= 0 && p.getX() < x && p.getY() >= 0 && p.getY() < y && p.getZ() >= 0 && p.getZ() < z;
    }

    @Test
    void aClosedRoomIsItsInside() {
        assertEquals(27, EnclosedVolume.scan(BlockPos.ZERO, 96, room(3, 3, 3)).orElseThrow().size());
    }

    @Test
    void aHoleInTheCeilingEmptiesIt() {
        Predicate<BlockPos> holed = room(3, 3, 3)
                .or(p -> p.getX() == 1 && p.getZ() == 1 && p.getY() >= 3);
        assertTrue(EnclosedVolume.scan(BlockPos.ZERO, 96, holed).isEmpty());
    }

    @Test
    void ninetySixIsAcceptedAndNinetySevenIsNot() {
        assertEquals(96, EnclosedVolume.scan(BlockPos.ZERO, 96, room(96, 1, 1)).orElseThrow().size());
        assertTrue(EnclosedVolume.scan(BlockPos.ZERO, 96, room(97, 1, 1)).isEmpty());
    }

    @Test
    void diagonalsAreNotCrossed() {
        Set<BlockPos> cells = Set.of(BlockPos.ZERO, new BlockPos(1, 1, 0), new BlockPos(1, 0, 1));
        assertEquals(1, EnclosedVolume.scan(BlockPos.ZERO, 96, cells::contains).orElseThrow().size());
    }

    @Test
    void aStartInAWallHasNoVolume() {
        assertTrue(EnclosedVolume.scan(new BlockPos(5, 0, 0), 96, room(3, 3, 3)).isEmpty());
    }
}
