package dev.oneforallsurvival.hospital.station;

import dev.oneforallsurvival.hospital.power.PoweredRooms;
import dev.oneforallsurvival.medical.DownedService;
import dev.oneforallsurvival.role.RoleGate;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;

/**
 * Le droit de se servir d'une station : la même vérification pour un clic droit et pour un paquet du client (le
 * serveur fait foi). Les refus utiles au joueur ont un message ; un joueur à terre et un bloc qui n'est pas une
 * station n'en ont pas (rien à dire à qui ne peut rien faire).
 */
public final class HospitalAccess {

    public static final String NO_POWER_KEY = "message.oneforallsurvival.hospital.no_power";
    public static final String DOCTOR_ONLY_KEY = "message.oneforallsurvival.hospital.doctor_only";

    /** Le verdict, dans l'ordre où il se rend : le premier refus trouvé. */
    public enum Access { OK, NO_ROLE, NO_POWER, NOT_A_STATION, DOWNED }

    private HospitalAccess() {}

    /**
     * Ce joueur peut-il se servir de cette station de ce genre ? Rien n'est envoyé : voir {@link #require}. Le bloc
     * à cette position doit être, d'après les données, une station de ce genre.
     */
    public static Access check(ServerPlayer player, Level level, BlockPos pos, StationKind kind) {
        if (!level.isLoaded(pos) || StationCatalog.kindOf(level.getBlockState(pos)).orElse(null) != kind) {
            return Access.NOT_A_STATION;
        }
        if (DownedService.isDowned(player)) {
            return Access.DOWNED;
        }
        if (kind.doctorOnly() && !RoleGate.canDoDoctorWork(player)) {
            return Access.NO_ROLE;
        }
        if (kind.needsPower() && !PoweredRooms.isPowered(level, pos)) {
            return Access.NO_POWER;
        }
        return Access.OK;
    }

    /** Comme {@link #check}, et dit le refus au joueur, une seule fois (un message par geste). */
    public static Access require(ServerPlayer player, Level level, BlockPos pos, StationKind kind) {
        Access access = check(player, level, pos, kind);
        tell(player, access);
        return access;
    }

    /** Le message du refus, dans le chat ; aucun pour {@code OK}, {@code DOWNED} et {@code NOT_A_STATION}. */
    public static void tell(ServerPlayer player, Access access) {
        switch (access) {
            case NO_POWER -> player.sendSystemMessage(Component.translatable(NO_POWER_KEY));
            case NO_ROLE -> player.sendSystemMessage(Component.translatable(DOCTOR_ONLY_KEY));
            default -> { }
        }
    }
}
