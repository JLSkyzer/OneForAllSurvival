package dev.oneforallsurvival.phone.photo;

import io.netty.handler.codec.DecoderException;
import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

/**
 * Client vers serveur (lot T4, tâche 3) : un geste de photos depuis l'écran du téléphone ouvert sous le numéro
 * {@link #session}, ou le viseur de l'appareil photo. Rien n'est cru : {@link PhotoActions#act} revérifie la session, le
 * téléphone en main, le verrou et la batterie, puis l'assembleur ({@link PhotoUploads}) juge chaque morceau.
 *
 * <p>Un envoi : {@link Part#BEGIN} (taille, nombre de morceaux, selfie ou non), puis {@link Part#CHUNK} dans l'ordre
 * (chacun de {@link PhotoRules#CHUNK_BYTES} octets, le dernier le reste), puis {@link Part#END}. {@link Part#CANCEL}
 * l'abandonne. {@code data} est borné à {@link PhotoRules#CHUNK_BYTES} dès la construction (jamais un envoi que la
 * lecture refuse) ; un client qui veut plus de données fait plus de morceaux.
 *
 * @param upload le numéro de l'envoi, choisi par le client ; le serveur le renvoie tel quel dans sa réponse
 * @param index {@link Part#CHUNK} : le rang du morceau, de 0 à {@code total - 1}
 * @param total {@link Part#BEGIN} : le nombre de morceaux annoncé
 * @param bytes {@link Part#BEGIN} : la taille annoncée de l'image
 */
public record PhoneMediaUploadPacket(int session, Part part, int upload, int index, int total, int bytes,
        boolean selfie, byte[] data) {

    /** Borne du nombre de morceaux d'un paquet : au-dessus de ce que permet la taille maximale réglable. */
    public static final int MAX_TOTAL = 64;
    /** Borne de la taille annoncée : le plafond réglable de {@code photoMaxBytes}. */
    public static final int MAX_BYTES = 1_048_576;

    /** Les gestes : les quatre temps d'un envoi. */
    public enum Part { BEGIN, CHUNK, END, CANCEL }

    public PhoneMediaUploadPacket {
        if (part == null) {
            throw new IllegalArgumentException("part");
        }
        session = Math.max(0, session);
        upload = Math.max(0, upload);
        index = Math.max(0, Math.min(index, MAX_TOTAL));
        total = Math.max(0, Math.min(total, MAX_TOTAL));
        bytes = Math.max(0, Math.min(bytes, MAX_BYTES));
        if (data == null) {
            data = new byte[0];
        }
        if (data.length > PhotoRules.CHUNK_BYTES) {
            throw new IllegalArgumentException("morceau de " + data.length + " octets (au plus "
                    + PhotoRules.CHUNK_BYTES + ")");
        }
    }

    private static final byte[] NONE = new byte[0];

    public static PhoneMediaUploadPacket begin(int session, int upload, int bytes, boolean selfie) {
        return new PhoneMediaUploadPacket(session, Part.BEGIN, upload, 0, PhotoUploads.totalFor(bytes), bytes,
                selfie, NONE);
    }

    public static PhoneMediaUploadPacket chunk(int session, int upload, int index, int total, byte[] data) {
        return new PhoneMediaUploadPacket(session, Part.CHUNK, upload, index, total, 0, false, data);
    }

    public static PhoneMediaUploadPacket end(int session, int upload) {
        return new PhoneMediaUploadPacket(session, Part.END, upload, 0, 0, 0, false, NONE);
    }

    public static PhoneMediaUploadPacket cancel(int session, int upload) {
        return new PhoneMediaUploadPacket(session, Part.CANCEL, upload, 0, 0, 0, false, NONE);
    }

    /** Aucun octet d'image dans un journal : que le numéro de session, le geste et les tailles. */
    @Override
    public String toString() {
        return "PhoneMediaUploadPacket[session=" + session + ", part=" + part + ", upload=" + upload + ", index="
                + index + ", total=" + total + ", bytes=" + bytes + ", selfie=" + selfie + ", data=***("
                + data.length + ")]";
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeVarInt(session);
        buf.writeByte(part.ordinal());
        buf.writeVarInt(upload);
        buf.writeVarInt(index);
        buf.writeVarInt(total);
        buf.writeVarInt(bytes);
        buf.writeBoolean(selfie);
        buf.writeByteArray(data);
    }

    public static PhoneMediaUploadPacket decode(FriendlyByteBuf buf) {
        int session = buf.readVarInt();
        int ordinal = buf.readUnsignedByte();
        if (ordinal >= Part.values().length) {
            throw new DecoderException("geste de photo inconnu : " + ordinal);
        }
        int upload = buf.readVarInt();
        int index = buf.readVarInt();
        int total = buf.readVarInt();
        int bytes = buf.readVarInt();
        if (index < 0 || index > MAX_TOTAL || total < 0 || total > MAX_TOTAL || bytes < 0 || bytes > MAX_BYTES
                || session < 0 || upload < 0) {
            throw new DecoderException("numéros hors bornes");
        }
        boolean selfie = buf.readBoolean();
        // readByteArray refuse un tableau plus long que la borne avant de le lire.
        byte[] data = buf.readByteArray(PhotoRules.CHUNK_BYTES);
        return new PhoneMediaUploadPacket(session, Part.values()[ordinal], upload, index, total, bytes, selfie, data);
    }

    /** Sur le fil du serveur (consommateur du fil principal). */
    public static void handle(PhoneMediaUploadPacket packet, Supplier<NetworkEvent.Context> context) {
        ServerPlayer sender = context.get().getSender();
        if (sender != null) {
            PhotoActions.act(sender, packet);
        }
    }
}
