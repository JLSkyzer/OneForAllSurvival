package dev.oneforallsurvival.nickname.client;

import dev.oneforallsurvival.OneForAllSurvival;
import dev.oneforallsurvival.nickname.NicknameSyncPacket;
import dev.oneforallsurvival.nickname.NicknameView;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Le côté client des surnoms : la copie reçue, le nom d'affichage rafraîchi. */
@Mod.EventBusSubscriber(modid = OneForAllSurvival.MODID, value = Dist.CLIENT)
public final class NicknameClient {

    private NicknameClient() {}

    /** Un paquet du serveur : met la copie à jour puis fait recalculer le nom d'affichage des joueurs concernés. */
    public static void accept(NicknameSyncPacket packet) {
        NicknameView.apply(packet.full(), packet.entries());
        var level = Minecraft.getInstance().level;
        if (level == null) {
            return;
        }
        for (Player player : level.players()) {
            if (packet.full() || packet.entries().containsKey(player.getUUID())) {
                player.refreshDisplayName();
            }
        }
    }

    @SubscribeEvent
    public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        NicknameView.clear();
    }
}
