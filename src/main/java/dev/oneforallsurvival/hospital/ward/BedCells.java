package dev.oneforallsurvival.hospital.ward;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.Property;

/**
 * Les deux cases d'un lit d'hôpital : son bloc (les pieds du côté de son {@code facing}) et la tête, que le modèle
 * d'Hospitals prolonge d'une case à l'opposé. Un bloc sans orientation (bloc d'essai) n'en a qu'une.
 */
public final class BedCells {

    private BedCells() {}

    public static List<BlockPos> of(BlockState state, BlockPos bed) {
        for (Property<?> property : state.getProperties()) {
            if (property instanceof DirectionProperty direction && "facing".equals(property.getName())) {
                Direction facing = state.getValue(direction);
                if (facing.getAxis().isHorizontal()) {
                    return List.of(bed.immutable(), bed.relative(facing.getOpposite()));
                }
            }
        }
        return List.of(bed.immutable());
    }
}
