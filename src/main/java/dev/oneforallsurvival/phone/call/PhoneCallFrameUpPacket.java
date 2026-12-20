package dev.oneforallsurvival.phone.call;

import io.netty.handler.codec.DecoderException;
import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

/**
 * Client vers serveur : une image de ce que la caméra du joueur voit, pendant un appel vidéo dont il a allumé la caméra
 * <b>et choisi « Caméra : voir le monde »</b> (réglage du téléphone, côté client). Le serveur la relaie à l'autre bout
 * seulement ({@link CallFrames#relay}), sans la garder : jamais écrite sur le disque, jamais journalisée. Borné à la
 * construction : une image de plus de {@value #MAX_BYTES} octets ne s'écrit pas (le client baisse la qualité du JPEG pour
 * tenir sous {@code callWorldFrameMaxBytes}, que le serveur revérifie).
 *
 * @param callId le numéro de l'appel (le serveur le compare à l'appel du joueur)
 * @param width largeur annoncée de l'image (le serveur la relit dans l'en-tête du JPEG)
 * @param height hauteur annoncée
 * @param jpeg l'image
 */
public record PhoneCallFrameUpPacket(int callId, int width, int height, byte[] jpeg) {

    /** La borne du réseau : un paquet client vers serveur porte 32 767 octets au plus (voir {@code PhotoRules.CHUNK_BYTES}). */
    public static final int MAX_BYTES = 24_576;
    public static final int MAX_SIDE = 1_024;

    public PhoneCallFrameUpPacket {
        callId = Math.max(0, callId);
        width = Math.max(0, Math.min(width, MAX_SIDE));
        height = Math.max(0, Math.min(height, MAX_SIDE));
        if (jpeg == null) {
            jpeg = new byte[0];
        }
        if (jpeg.length > MAX_BYTES) {
            throw new IllegalArgumentException("image d'appel de " + jpeg.length + " octets (au plus " + MAX_BYTES + ")");
        }
    }

    /** Aucun octet d'image dans un journal. */
    @Override
    public String toString() {
        return "PhoneCallFrameUpPacket[callId=" + callId + ", " + width + "x" + height + ", jpeg=***(" + jpeg.length + ")]";
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeVarInt(callId);
        buf.writeVarInt(width);
        buf.writeVarInt(height);
        buf.writeByteArray(jpeg);
    }

    public static PhoneCallFrameUpPacket decode(FriendlyByteBuf buf) {
        int callId = buf.readVarInt();
        int width = buf.readVarInt();
        int height = buf.readVarInt();
        if (callId < 0 || width < 0 || width > MAX_SIDE || height < 0 || height > MAX_SIDE) {
            throw new DecoderException("image d'appel : numéros hors bornes");
        }
        return new PhoneCallFrameUpPacket(callId, width, height, buf.readByteArray(MAX_BYTES));
    }

    /** Sur le fil du serveur. */
    public static void handle(PhoneCallFrameUpPacket packet, Supplier<NetworkEvent.Context> context) {
        ServerPlayer sender = context.get().getSender();
        if (sender != null) {
            CallFrames.relay(sender, packet);
        }
    }
}
