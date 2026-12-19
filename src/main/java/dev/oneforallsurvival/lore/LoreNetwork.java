package dev.oneforallsurvival.lore;

import dev.oneforallsurvival.bench.BenchNetwork;
import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.PacketDistributor;

/**
 * Les paquets du lore, sur le canal du mod ({@link BenchNetwork#CHANNEL}). {@code ID_LORE_OPEN} (serveur vers client) :
 * « ouvre ce document ». Le client rouvre l'identifiant dans son propre catalogue : un identifiant inconnu n'ouvre rien.
 */
public final class LoreNetwork {

    /** Taille maximale d'un identifiant de document sur le réseau. */
    static final int MAX_ID = 32;

    private static final org.slf4j.Logger LOG = com.mojang.logging.LogUtils.getLogger();

    private LoreNetwork() {}

    /** Demande d'ouverture d'un document, serveur vers client. */
    public record OpenPacket(String documentId) {

        public void encode(FriendlyByteBuf buf) {
            buf.writeUtf(documentId, MAX_ID);
        }

        public static OpenPacket decode(FriendlyByteBuf buf) {
            return new OpenPacket(buf.readUtf(MAX_ID));
        }

        public void handle(Supplier<NetworkEvent.Context> context) {
            context.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                    () -> () -> dev.oneforallsurvival.lore.client.LoreClient.open(documentId)));
            context.get().setPacketHandled(true);
        }
    }

    /**
     * Ouvre le document {@code documentId} chez {@code player}. Un identifiant que le catalogue ne connaît pas (document
     * retiré du manifeste) n'envoie rien : le joueur lit « document introuvable ».
     */
    public static void openDocument(ServerPlayer player, String documentId) {
        if (LoreCatalog.get().find(documentId).isEmpty()) {
            player.displayClientMessage(Component.translatable("message.oneforallsurvival.lore.unknown_document"), true);
            return;
        }
        LOG.info("[lore] ouverture de {} demandée par {}", documentId, player.getGameProfile().getName());
        BenchNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new OpenPacket(documentId));
    }
}
