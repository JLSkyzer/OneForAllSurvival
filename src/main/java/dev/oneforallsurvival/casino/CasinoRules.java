package dev.oneforallsurvival.casino;

import javax.annotation.Nullable;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.core.BlockPos;
import net.minecraftforge.common.util.FakePlayer;

/** Les droits du casino : l'équipe (niveau 2) et les gérants du casino concerné. Côté client les droits sont inconnus : on laisse faire, le serveur tranche. */
public final class CasinoRules {

    private CasinoRules() {}

    public static boolean staff(Player player) {
        return player.hasPermissions(2);
    }

    /** Ouvrir le coffre de ce casino : l'équipe et ses gérants. */
    public static boolean mayOpen(Player player, @Nullable String casino) {
        if (player instanceof FakePlayer) {
            return false;
        }
        if (!(player instanceof ServerPlayer server)) {
            return true;
        }
        return staff(server) || (casino != null && CasinoAccounts.get(server.server).isManager(casino, server.getUUID()));
    }

    /** Casser (déplacer) le coffre : l'équipe seulement. */
    public static boolean mayMove(Player player) {
        if (player instanceof FakePlayer) {
            return false;
        }
        return !(player instanceof ServerPlayer) || staff(player);
    }

    /** En créatif, casser le coffre exige d'être accroupi. */
    public static boolean creativeNeedsCrouch(Player player) {
        return player.isCreative() && !player.isShiftKeyDown();
    }

    @Nullable
    public static String moveRefusal(Player player) {
        if (creativeNeedsCrouch(player)) {
            return "crouch";
        }
        return mayMove(player) ? null : "break_denied";
    }

    public static float moveProgress(Player player, BlockState state, BlockPos pos) {
        if (moveRefusal(player) != null) {
            return 0.0F;
        }
        return player.getDigSpeed(state, pos) / 5.0F / 30.0F;
    }
}
