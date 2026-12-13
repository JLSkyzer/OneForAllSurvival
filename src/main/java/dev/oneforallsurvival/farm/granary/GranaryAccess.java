package dev.oneforallsurvival.farm.granary;

import dev.oneforallsurvival.role.RoleBook;
import dev.oneforallsurvival.role.RoleGate;
import dev.oneforallsurvival.role.RoleSavedData;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.common.util.FakePlayer;

/** Les droits d'un joueur sur un grenier, lus au moment du geste. Un automate (faux joueur) n'a aucun droit. */
public final class GranaryAccess {

    private GranaryAccess() {}

    private static RoleBook book(ServerPlayer player) {
        return RoleSavedData.get(player.server).book();
    }

    public static boolean staff(ServerPlayer player) {
        return !(player instanceof FakePlayer) && player.hasPermissions(2);
    }

    public static boolean canWithdraw(ServerPlayer player, GranaryBlockEntity granary) {
        return !(player instanceof FakePlayer) && GranaryRules.canWithdraw(staff(player),
                book(player).roleOf(player.getUUID()).id(), player.getUUID(), granary.allowedRoles(),
                granary.named().keySet());
    }

    public static boolean canSetRoles(ServerPlayer player) {
        return !(player instanceof FakePlayer) && GranaryRules.canSetRoles(staff(player),
                RoleGate.isFarmer(book(player), player.getUUID()));
    }

    public static boolean canName(ServerPlayer player) {
        return !(player instanceof FakePlayer) && GranaryRules.canName(staff(player),
                RoleGate.isFarmer(book(player), player.getUUID()), RoleGate.isMayor(book(player), player.getUUID()));
    }
}
