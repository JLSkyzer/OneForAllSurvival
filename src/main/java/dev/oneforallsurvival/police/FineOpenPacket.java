package dev.oneforallsurvival.police;

import dev.oneforallsurvival.phone.social.PacketBounds;
import io.netty.handler.codec.DecoderException;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

/**
 * Serveur vers client (lot P2, tâche 7) : le carnet s'ouvre sur ce contrevenant, avec les motifs du barème et leurs
 * montants. Le contrevenant est désigné par son identifiant d'entité, jamais par son UUID. Borné à la construction, refusé
 * à la lecture au-delà des bornes.
 */
public record FineOpenPacket(int target, String targetName, List<Motif> motifs, long freeMax) {

    public static final int MAX_NAME = 64;
    public static final int MAX_MOTIFS = 32;
    public static final int MAX_ID = 32;

    /** Un motif du barème et son montant en cuivres. */
    public record Motif(String id, String label, long amount) {

        public Motif {
            id = PacketBounds.cut(id, MAX_ID);
            label = PacketBounds.cut(label, FineRules.LABEL_MAX);
        }
    }

    public FineOpenPacket {
        targetName = PacketBounds.cut(targetName, MAX_NAME);
        motifs = PacketBounds.first(motifs, MAX_MOTIFS);
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeVarInt(target);
        buf.writeUtf(targetName, MAX_NAME);
        buf.writeVarInt(motifs.size());
        for (Motif motif : motifs) {
            buf.writeUtf(motif.id(), MAX_ID);
            buf.writeUtf(motif.label(), FineRules.LABEL_MAX);
            buf.writeVarLong(motif.amount());
        }
        buf.writeVarLong(freeMax);
    }

    public static FineOpenPacket decode(FriendlyByteBuf buf) {
        int target = buf.readVarInt();
        String name = buf.readUtf(MAX_NAME);
        int count = buf.readVarInt();
        if (count < 0 || count > MAX_MOTIFS) {
            throw new DecoderException("motifs hors bornes : " + count);
        }
        List<Motif> motifs = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            motifs.add(new Motif(buf.readUtf(MAX_ID), buf.readUtf(FineRules.LABEL_MAX), buf.readVarLong()));
        }
        return new FineOpenPacket(target, name, motifs, buf.readVarLong());
    }

    public static void handle(FineOpenPacket packet, Supplier<NetworkEvent.Context> context) {
        context.get().setPacketHandled(true);
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> dev.oneforallsurvival.police.client.FineScreen.open(packet));
    }
}
