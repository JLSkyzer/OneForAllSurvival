package dev.oneforallsurvival.nickname;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

/**
 * Serveur vers client : des surnoms. {@code full} remplace toute la liste (à la connexion) ; sinon ce sont des
 * changements (un texte vide retire le surnom du joueur).
 */
public record NicknameSyncPacket(boolean full, Map<UUID, String> entries) {

    public static void encode(NicknameSyncPacket packet, FriendlyByteBuf buf) {
        buf.writeBoolean(packet.full);
        buf.writeVarInt(packet.entries.size());
        packet.entries.forEach((id, nick) -> {
            buf.writeUUID(id);
            buf.writeUtf(nick, 64);
        });
    }

    public static NicknameSyncPacket decode(FriendlyByteBuf buf) {
        boolean full = buf.readBoolean();
        int count = Math.min(buf.readVarInt(), 4096);
        Map<UUID, String> entries = new HashMap<>();
        for (int i = 0; i < count; i++) {
            UUID id = buf.readUUID();
            entries.put(id, buf.readUtf(64));
        }
        return new NicknameSyncPacket(full, entries);
    }

    public static void handle(NicknameSyncPacket packet, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> dev.oneforallsurvival.nickname.client.NicknameClient.accept(packet)));
        ctx.get().setPacketHandled(true);
    }
}
