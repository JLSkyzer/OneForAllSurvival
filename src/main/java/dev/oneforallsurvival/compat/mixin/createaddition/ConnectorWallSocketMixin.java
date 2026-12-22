package dev.oneforallsurvival.compat.mixin.createaddition;

import dev.oneforallsurvival.hospital.power.PoweredRooms;
import dev.oneforallsurvival.phone.WallFeed;
import dev.oneforallsurvival.phone.WallSocketBlockEntity;
import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.energy.IEnergyStorage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Un connecteur de Crafts &amp; Additions posé sur un mur qui porte une prise murale alimente cette prise
 * ({@link WallFeed}). Bytecode lu sur 1.20.1-1.3.3 : {@code updateExternalEnergyStorage} prend la réserve du seul bloc
 * contre lequel le connecteur est posé ({@code worldPosition.relative(FACING)}), ou rien sans bloc-entité.
 */
@Pseudo
@Mixin(targets = "com.mrh0.createaddition.blocks.connector.base.AbstractConnectorBlockEntity", remap = false)
public abstract class ConnectorWallSocketMixin {

    @Shadow(remap = false)
    protected LazyOptional<IEnergyStorage> external;

    @Shadow(remap = false)
    boolean externalStorageInvalid;

    /** Les réserves de prise déjà écoutées : une seule fois chacune, même quand le choix bascule entre deux prises. */
    @Unique
    private Set<LazyOptional<IEnergyStorage>> oneforallsurvival$listened;

    /** Le connecteur contre un appareil de salle est-il déjà passé en sortie (une seule fois par chargement) ? */
    @Unique
    private boolean oneforallsurvival$woken;

    @Inject(method = "updateExternalEnergyStorage", at = @At("HEAD"), cancellable = true, remap = false)
    private void oneforallsurvival$wallSocket(CallbackInfo callback) {
        BlockEntity self = (BlockEntity) (Object) this;
        Level level = self.getLevel();
        if (level == null || level.isClientSide || !level.isLoaded(self.getBlockPos())) {
            return;
        }
        Direction facing = oneforallsurvival$facing(self.getBlockState());
        if (facing == null) {
            return;
        }
        BlockPos wall = self.getBlockPos().relative(facing);
        WallSocketBlockEntity socket = WallFeed.socketOn(level, wall).orElse(null);
        // Un appareil d'Hospitals (sans bloc-entité, donc sans prise d'énergie) : son coffret reçoit à sa place.
        BlockEntity feeder = socket != null ? socket : PoweredRooms.owner(level, wall)
                .filter(cabinet -> level.getBlockEntity(wall) == null).orElse(null);
        if (feeder == null) {
            // Ni prise ni appareil de salle sur ce mur : le connecteur fait comme d'habitude (et oublie ce qui est parti).
            return;
        }
        externalStorageInvalid = false;
        if (socket == null && !oneforallsurvival$woken) {
            // Posé contre un appareil sans réserve, le connecteur est resté « aucun » : il passe en sortie, une seule fois
            // (remis sur « aucun » ensuite, il le reste jusqu'au prochain chargement), comme pour la prise murale.
            oneforallsurvival$woken = true;
            BlockState state = self.getBlockState();
            BlockState push = oneforallsurvival$with(state, "mode", "push");
            if ("none".equals(oneforallsurvival$value(state, "mode")) && push != state) {
                level.setBlock(self.getBlockPos(), push, 3);
            }
        }
        LazyOptional<IEnergyStorage> energy = feeder.getCapability(ForgeCapabilities.ENERGY, null);
        external = energy;
        if (oneforallsurvival$listened == null) {
            oneforallsurvival$listened = Collections.newSetFromMap(new WeakHashMap<>());
        }
        if (oneforallsurvival$listened.add(energy)) {
            energy.addListener(gone -> externalStorageInvalid = true);
        }
        callback.cancel();
    }

    private static String oneforallsurvival$value(BlockState state, String name) {
        for (Property<?> property : state.getProperties()) {
            if (property.getName().equals(name)) {
                return oneforallsurvival$name(state, property);
            }
        }
        return "";
    }

    private static <T extends Comparable<T>> String oneforallsurvival$name(BlockState state, Property<T> property) {
        return property.getName(state.getValue(property));
    }

    private static BlockState oneforallsurvival$with(BlockState state, String name, String value) {
        for (Property<?> property : state.getProperties()) {
            if (property.getName().equals(name)) {
                return oneforallsurvival$set(state, property, value);
            }
        }
        return state;
    }

    private static <T extends Comparable<T>> BlockState oneforallsurvival$set(BlockState state, Property<T> property,
            String value) {
        return property.getValue(value).map(v -> state.setValue(property, v)).orElse(state);
    }

    private static Direction oneforallsurvival$facing(BlockState state) {
        for (Property<?> property : state.getProperties()) {
            if (property instanceof DirectionProperty direction && "facing".equals(property.getName())) {
                return state.getValue(direction);
            }
        }
        return null;
    }
}
