package dev.oneforallsurvival.phone.social;

import dev.oneforallsurvival.bench.BenchNetwork;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.network.PacketDistributor;

/** L'envoi d'un paquet du lot T5 à un joueur : jamais à un joueur simulé ni sans connexion. */
public final class SocialSend {

    private SocialSend() {}

    public static void send(ServerPlayer player, Object packet) {
        if (player == null || player instanceof FakePlayer || player.connection == null) {
            return;
        }
        BenchNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), packet);
    }
}
