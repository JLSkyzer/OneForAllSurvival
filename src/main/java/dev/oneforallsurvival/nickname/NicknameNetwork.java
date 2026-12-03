package dev.oneforallsurvival.nickname;

import dev.oneforallsurvival.OneForAllSurvival;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

/**
 * Le canal des surnoms : un seul paquet, serveur vers client. Un canal à part (et non celui de l'établi) pour ne pas
 * toucher au protocole commun du mod ; client et serveur doivent porter la même version.
 */
@Mod.EventBusSubscriber(modid = OneForAllSurvival.MODID, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class NicknameNetwork {

    private static final String PROTOCOL = "1";

    public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(OneForAllSurvival.MODID, "nickname"), () -> PROTOCOL, PROTOCOL::equals, PROTOCOL::equals);

    private NicknameNetwork() {}

    /** Inscrit le paquet ; fait aussi charger la classe (donc le canal) avant toute connexion. */
    @net.minecraftforge.eventbus.api.SubscribeEvent
    public static void onCommonSetup(FMLCommonSetupEvent event) {
        CHANNEL.messageBuilder(NicknameSyncPacket.class, 0, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(NicknameSyncPacket::encode).decoder(NicknameSyncPacket::decode)
                .consumerMainThread(NicknameSyncPacket::handle).add();
    }

    public static void send(ServerPlayer player, NicknameSyncPacket packet) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), packet);
    }

    public static void sendToAll(NicknameSyncPacket packet) {
        CHANNEL.send(PacketDistributor.ALL.noArg(), packet);
    }
}
