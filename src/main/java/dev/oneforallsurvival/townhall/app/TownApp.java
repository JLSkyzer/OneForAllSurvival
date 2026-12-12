package dev.oneforallsurvival.townhall.app;

import dev.oneforallsurvival.phone.PhoneData;
import dev.oneforallsurvival.phone.PhoneService;
import dev.oneforallsurvival.phone.store.PhoneApps;
import dev.oneforallsurvival.phone.store.StoreApp;
import dev.oneforallsurvival.role.RoleGate;
import java.util.EnumSet;
import java.util.Set;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.common.util.FakePlayer;

/**
 * L'appli « Mairie » du téléphone (lot Maire M4, feature 109). Sur le téléphone du maire, elle est <b>posée
 * d'office</b> : rien n'est écrit dans {@link PhoneApps}, elle se calcule à chaque vue et disparaît donc d'elle-même
 * avec le grade. Ailleurs, elle s'installe par l'App Store comme les autres, et s'y garde. Fil du serveur.
 */
public final class TownApp {

    private TownApp() {}

    /** L'appli d'office : ce joueur est le maire et ce téléphone est le sien. */
    public static boolean auto(ServerPlayer player, UUID phoneId) {
        return !(player instanceof FakePlayer) && RoleGate.isMayor(player)
                && player.getUUID().equals(PhoneData.get(player.server).record(phoneId).owner());
    }

    /** Cette appli est-elle sur ce téléphone, pour ce joueur ? Celle du maire compte sans avoir été installée. */
    public static boolean installed(ServerPlayer player, UUID phoneId, StoreApp app) {
        return PhoneApps.get(player.server).isInstalled(phoneId, app) || app == StoreApp.MAIRIE && auto(player, phoneId);
    }

    /** Les applis de ce téléphone pour ce joueur, dans l'ordre du code. */
    public static Set<StoreApp> installedApps(ServerPlayer player, UUID phoneId) {
        Set<StoreApp> out = EnumSet.noneOf(StoreApp.class);
        out.addAll(PhoneApps.get(player.server).installed(phoneId));
        if (auto(player, phoneId)) {
            out.add(StoreApp.MAIRIE);
        }
        return out;
    }

    /** Le grade de maire a changé : les écrans ouverts de ces joueurs montrent l'appli, ou ne la montrent plus. */
    public static void gradeChanged(MinecraftServer server, UUID... players) {
        for (UUID id : players) {
            ServerPlayer online = online(server, id);
            if (online != null) {
                PhoneService.refresh(online);
            }
        }
    }

    @Nullable
    private static ServerPlayer online(MinecraftServer server, @Nullable UUID id) {
        return id == null ? null : server.getPlayerList().getPlayer(id);
    }
}
