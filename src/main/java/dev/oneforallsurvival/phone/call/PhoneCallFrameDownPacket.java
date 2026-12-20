package dev.oneforallsurvival.phone.call;

import io.netty.handler.codec.DecoderException;
import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;

/**
 * Serveur vers client : l'image que l'autre bout d'un appel vidéo montre de son monde ({@link CallFrames#relay}). Elle
 * remplace l'avatar tant qu'elle est fraîche ; sans image récente, l'avatar de {@link PhoneFaceTimePacket} reste. Rien
 * n'indique d'où elle vient (ni position, ni nom, ni numéro) : le numéro de l'appel suffit à l'écran pour la rattacher.
 *
 * @param callId le numéro de l'appel
 * @param width largeur de l'image (relue dans le JPEG par le serveur)
 * @param height hauteur de l'image
 * @param jpeg l'image, au plus {@value PhoneCallFrameUpPacket#MAX_BYTES} octets
 */
public record PhoneCallFrameDownPacket(int callId, int width, int height, byte[] jpeg) {

    public PhoneCallFrameDownPacket {
        callId = Math.max(0, callId);
        width = Math.max(0, Math.min(width, PhoneCallFrameUpPacket.MAX_SIDE));
        height = Math.max(0, Math.min(height, PhoneCallFrameUpPacket.MAX_SIDE));
        if (jpeg == null) {
            jpeg = new byte[0];
        }
        if (jpeg.length > PhoneCallFrameUpPacket.MAX_BYTES) {
            throw new IllegalArgumentException("image d'appel trop grosse : " + jpeg.length);
        }
    }

    @Override
    public String toString() {
        return "PhoneCallFrameDownPacket[callId=" + callId + ", " + width + "x" + height + ", jpeg=***(" + jpeg.length + ")]";
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeVarInt(callId);
        buf.writeVarInt(width);
        buf.writeVarInt(height);
        buf.writeByteArray(jpeg);
    }

    public static PhoneCallFrameDownPacket decode(FriendlyByteBuf buf) {
        int callId = buf.readVarInt();
        int width = buf.readVarInt();
        int height = buf.readVarInt();
        if (callId < 0 || width < 0 || width > PhoneCallFrameUpPacket.MAX_SIDE || height < 0
                || height > PhoneCallFrameUpPacket.MAX_SIDE) {
            throw new DecoderException("image d'appel : numéros hors bornes");
        }
        return new PhoneCallFrameDownPacket(callId, width, height, buf.readByteArray(PhoneCallFrameUpPacket.MAX_BYTES));
    }

    /** Côté client, sur son fil principal : l'image rejoint la vue de FaceTime. */
    public static void handle(PhoneCallFrameDownPacket packet, Supplier<NetworkEvent.Context> context) {
        net.minecraftforge.fml.DistExecutor.unsafeRunWhenOn(net.minecraftforge.api.distmarker.Dist.CLIENT,
                () -> () -> dev.oneforallsurvival.phone.client.facetime.FaceTimeClient.acceptFrame(packet));
    }
}
