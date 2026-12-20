package dev.oneforallsurvival.phone.vocal;

import dev.oneforallsurvival.phone.photo.PhotoRules;
import io.netty.handler.codec.DecoderException;
import java.util.UUID;
import java.util.function.Supplier;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

/**
 * Serveur vers client : un morceau d'un vocal demandé ({@code missing} faux), ou « introuvable » (inconnu, pas dans un
 * fil de cette carte, fichier perdu : la même réponse, rien ne dit laquelle des raisons). Le résultat d'un envoi arrive,
 * lui, par l'issue de Messages ({@code PhoneMessageStatePacket}).
 */
public record PhoneVoiceNoteStatePacket(UUID voice, boolean missing, int index, int total, byte[] data) {

    public PhoneVoiceNoteStatePacket {
        if (voice == null) {
            throw new IllegalArgumentException("voice");
        }
        if (data == null) {
            data = new byte[0];
        }
        if (data.length > PhotoRules.CHUNK_BYTES) {
            throw new IllegalArgumentException("morceau de " + data.length + " octets");
        }
        index = Math.max(0, index);
        total = Math.max(0, Math.min(total, PhoneVoiceNotePacket.MAX_TOTAL));
    }

    public static PhoneVoiceNoteStatePacket missing(UUID voice) {
        return new PhoneVoiceNoteStatePacket(voice, true, 0, 0, new byte[0]);
    }

    public static PhoneVoiceNoteStatePacket part(UUID voice, int index, int total, byte[] data) {
        return new PhoneVoiceNoteStatePacket(voice, false, index, total, data);
    }

    @Override
    public String toString() {
        return "PhoneVoiceNoteStatePacket[missing=" + missing + ", " + index + "/" + total + ", data=***(" + data.length
                + ")]";
    }

    public void encode(net.minecraft.network.FriendlyByteBuf buf) {
        buf.writeUUID(voice);
        buf.writeBoolean(missing);
        if (!missing) {
            buf.writeVarInt(index);
            buf.writeVarInt(total);
            buf.writeByteArray(data);
        }
    }

    public static PhoneVoiceNoteStatePacket decode(net.minecraft.network.FriendlyByteBuf buf) {
        UUID voice = buf.readUUID();
        if (buf.readBoolean()) {
            return missing(voice);
        }
        int index = buf.readVarInt();
        int total = buf.readVarInt();
        if (index < 0 || total < 1 || total > PhoneVoiceNotePacket.MAX_TOTAL || index >= total) {
            throw new DecoderException("morceau hors bornes : " + index + "/" + total);
        }
        return part(voice, index, total, buf.readByteArray(PhotoRules.CHUNK_BYTES));
    }

    /** Côté client, sur son fil principal. */
    public static void handle(PhoneVoiceNoteStatePacket packet, Supplier<NetworkEvent.Context> context) {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> dev.oneforallsurvival.phone.vocal.client.VoiceClient.accept(packet));
    }
}
