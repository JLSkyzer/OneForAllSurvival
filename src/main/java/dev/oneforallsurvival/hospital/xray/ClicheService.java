package dev.oneforallsurvival.hospital.xray;

import net.minecraft.sounds.SoundSource;
import net.minecraft.sounds.SoundEvents;
import dev.oneforallsurvival.hospital.HospitalRegistry;
import dev.oneforallsurvival.hospital.station.HospitalAccess;
import dev.oneforallsurvival.hospital.station.StationCatalog;
import dev.oneforallsurvival.hospital.station.StationEvents;
import dev.oneforallsurvival.hospital.station.StationKind;
import dev.oneforallsurvival.medical.DownedService;
import dev.oneforallsurvival.role.RoleGate;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.common.util.FakePlayer;

/**
 * Poser et reprendre un cliché sur un négatoscope (lot M5, tâche 5). Seul le négatoscope <b>vide</b> d'Hospitals
 * ({@link StationKind#LIGHT_BOX}) reçoit un cliché ; les cinq négatoscopes imprimés restent du décor (C8). Le geste est
 * réservé au médecin : clic droit cliché en main pour le poser, main vide pour le reprendre. <b>Le regarder est libre</b> :
 * l'image est dessinée sur le bloc, tout le monde la voit, et un cliché en main s'ouvre en grand par un clic droit dans le
 * vide (côté client), sans qu'aucun droit n'y soit attaché. Le serveur revérifie tout : bloc, rôle, état du joueur.
 */
public final class ClicheService {

    public static final String KEY = "message.oneforallsurvival.cliche.";

    /** Le verdict d'une pose ou d'une reprise. */
    public enum Result { DONE, NO_ROLE, NOT_A_LIGHT_BOX, OCCUPIED, EMPTY, NO_CLICHE, DOWNED }

    private ClicheService() {}

    /** Branche le geste du négatoscope vide. Idempotent. */
    public static void bindLightBox() {
        StationEvents.register(StationKind.LIGHT_BOX, new LightBoxHandler());
    }

    private static final class LightBoxHandler implements StationEvents.Handler {
        @Override
        public void use(ServerPlayer player, ServerLevel level, BlockPos pos, StationKind kind) {
            if (player.isShiftKeyDown()) {
                return;
            }
            ItemStack hand = player.getItemInHand(InteractionHand.MAIN_HAND);
            Result result;
            if (frameAt(level, pos).isPresent()) {
                // Cadre occupé : la main vide le reprend, un objet en main n'a aucun sens ici.
                if (!hand.isEmpty()) {
                    return;
                }
                result = take(player, level, pos);
            } else if (hand.is(HospitalRegistry.CLICHE.get())) {
                result = place(player, level, pos);
            } else {
                return;
            }
            switch (result) {
                case NO_ROLE -> HospitalAccess.tell(player, HospitalAccess.Access.NO_ROLE);
                case NO_CLICHE -> player.sendSystemMessage(Component.translatable(KEY + "blank"));
                default -> { }
            }
        }
    }

    /** Le cadre accroché à ce négatoscope, s'il y en a un. */
    public static Optional<ClicheFrameEntity> frameAt(ServerLevel level, BlockPos pos) {
        List<ClicheFrameEntity> frames = level.getEntitiesOfClass(ClicheFrameEntity.class, new AABB(pos).inflate(0.1),
                frame -> frame.getPos().equals(pos) && !frame.isRemoved());
        return frames.stream().findFirst();
    }

    /** Pose le cliché de la main principale sur le négatoscope vide : le médecin seulement, un cliché portant une image. */
    public static Result place(ServerPlayer player, ServerLevel level, BlockPos pos) {
        Result refused = refuse(player, level, pos);
        if (refused != null) {
            return refused;
        }
        ItemStack hand = player.getItemInHand(InteractionHand.MAIN_HAND);
        if (!hand.is(HospitalRegistry.CLICHE.get()) || ClicheData.of(hand).isEmpty()) {
            return Result.NO_CLICHE;
        }
        if (frameAt(level, pos).isPresent()) {
            return Result.OCCUPIED;
        }
        ClicheFrameEntity frame = new ClicheFrameEntity(level, pos, facing(level.getBlockState(pos), player), hand);
        frame.refreshPower();
        if (!level.addFreshEntity(frame)) {
            return Result.OCCUPIED;
        }
        if (!player.getAbilities().instabuild) {
            hand.shrink(1);
        }
        level.playSound(null, pos, SoundEvents.ITEM_FRAME_ADD_ITEM, SoundSource.BLOCKS, 1.0f, 1.0f);
        return Result.DONE;
    }

    /** Reprend le cliché du négatoscope, main vide : le médecin seulement ; il rejoint son inventaire, sinon tombe à ses pieds. */
    public static Result take(ServerPlayer player, ServerLevel level, BlockPos pos) {
        Result refused = refuse(player, level, pos);
        if (refused != null) {
            return refused;
        }
        Optional<ClicheFrameEntity> frame = frameAt(level, pos);
        if (frame.isEmpty()) {
            return Result.EMPTY;
        }
        ItemStack plate = frame.get().removeForTaking();
        level.playSound(null, pos, SoundEvents.ITEM_FRAME_REMOVE_ITEM, SoundSource.BLOCKS, 1.0f, 1.0f);
        if (!plate.isEmpty() && !player.getInventory().add(plate)) {
            player.drop(plate, false);
        }
        return Result.DONE;
    }

    /** Le refus commun : bloc, joueur à terre, faux joueur, rôle. Rien si tout va. */
    private static Result refuse(ServerPlayer player, ServerLevel level, BlockPos pos) {
        if (!level.isLoaded(pos) || StationCatalog.kindOf(level.getBlockState(pos)).orElse(null) != StationKind.LIGHT_BOX) {
            return Result.NOT_A_LIGHT_BOX;
        }
        if (player instanceof FakePlayer || !RoleGate.canDoDoctorWork(player)) {
            return Result.NO_ROLE;
        }
        if (DownedService.isDowned(player)) {
            return Result.DOWNED;
        }
        return null;
    }

    /** Le côté où regarde le négatoscope : sa propriété {@code facing}, sinon le côté d'où le joueur le regarde. */
    static Direction facing(BlockState state, ServerPlayer player) {
        for (Property<?> property : state.getProperties()) {
            if (property instanceof DirectionProperty d && d.getName().equals("facing")) {
                Direction value = state.getValue(d);
                if (value.getAxis().isHorizontal()) {
                    return value;
                }
            }
        }
        return player.getDirection().getOpposite();
    }
}
