package dev.oneforallsurvival.phone.vocal;

import dev.oneforallsurvival.phone.message.PhoneMessageActionPacket;
import dev.oneforallsurvival.phone.photo.PhotoRules;
import io.netty.handler.codec.DecoderException;
import java.nio.ByteBuffer;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

/**
 * Client vers serveur : l'envoi d'un message vocal par morceaux, ou la demande d'écoute d'un vocal reçu, depuis l'écran du
 * téléphone ouvert sous le numéro {@link #session}. Même découpage que les photos ({@link PhotoRules#CHUNK_BYTES} octets
 * au plus par morceau). L'envoi se fait à un numéro (donné au {@link Part#BEGIN}) : à {@link Part#END} le serveur juge le
 * fichier ({@link VoiceNoteCodec#check}), le range et envoie le message, tout dans le même geste.
 *
 * @param number {@link Part#BEGIN} : le correspondant (chiffres sans espaces) ; vide sinon
 * @param total {@link Part#BEGIN} : le nombre de morceaux annoncé
 * @param bytes {@link Part#BEGIN} : la taille annoncée du fichier
 * @param data {@link Part#CHUNK} : le morceau ; {@link Part#FETCH} : l'identifiant du vocal (16 octets)
 */
public record PhoneVoiceNotePacket(int session, Part part, int upload, int index, int total, int bytes, String number,
        byte[] data) {

    /** Borne du nombre de morceaux (2 Mo au plus réglable). */
    public static final int MAX_TOTAL = 80;
    public static final int MAX_BYTES = 2_000_000;

    public enum Part { BEGIN, CHUNK, END, CANCEL, FETCH }

    private static final byte[] NONE = new byte[0];

    public PhoneVoiceNotePacket {
        if (part == null) {
            throw new IllegalArgumentException("part");
        }
        session = Math.max(0, session);
        upload = Math.max(0, upload);
        index = Math.max(0, Math.min(index, MAX_TOTAL));
        total = Math.max(0, Math.min(total, MAX_TOTAL));
        bytes = Math.max(0, Math.min(bytes, MAX_BYTES));
        number = number == null ? "" : number.length() > PhoneMessageActionPacket.MAX_NUMBER
                ? number.substring(0, PhoneMessageActionPacket.MAX_NUMBER) : number;
        if (data == null) {
            data = NONE;
        }
        if (data.length > PhotoRules.CHUNK_BYTES) {
            throw new IllegalArgumentException("morceau de " + data.length + " octets");
        }
    }

    public static PhoneVoiceNotePacket begin(int session, int upload, int bytes, String number) {
        return new PhoneVoiceNotePacket(session, Part.BEGIN, upload, 0,
                (bytes + PhotoRules.CHUNK_BYTES - 1) / PhotoRules.CHUNK_BYTES, bytes, number, NONE);
    }

    public static PhoneVoiceNotePacket chunk(int session, int upload, int index, int total, byte[] data) {
        return new PhoneVoiceNotePacket(session, Part.CHUNK, upload, index, total, 0, "", data);
    }

    public static PhoneVoiceNotePacket end(int session, int upload) {
        return new PhoneVoiceNotePacket(session, Part.END, upload, 0, 0, 0, "", NONE);
    }

    public static PhoneVoiceNotePacket cancel(int session, int upload) {
        return new PhoneVoiceNotePacket(session, Part.CANCEL, upload, 0, 0, 0, "", NONE);
    }

    public static PhoneVoiceNotePacket fetch(int session, UUID voice) {
        ByteBuffer id = ByteBuffer.allocate(16);
        id.putLong(voice.getMostSignificantBits()).putLong(voice.getLeastSignificantBits());
        return new PhoneVoiceNotePacket(session, Part.FETCH, 0, 0, 0, 0, "", id.array());
    }

    /** L'identifiant d'un {@link Part#FETCH} ; vide pour un autre geste ou des octets qui n'en sont pas un. */
    public Optional<UUID> voice() {
        if (part != Part.FETCH || data.length != 16) {
            return Optional.empty();
        }
        ByteBuffer id = ByteBuffer.wrap(data);
        return Optional.of(new UUID(id.getLong(), id.getLong()));
    }

    /** Ni numéro, ni octet de voix dans un journal. */
    @Override
    public String toString() {
        return "PhoneVoiceNotePacket[session=" + session + ", part=" + part + ", upload=" + upload + ", index=" + index
                + ", total=" + total + ", bytes=" + bytes + ", number=***, data=***(" + data.length + ")]";
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeVarInt(session);
        buf.writeByte(part.ordinal());
        buf.writeVarInt(upload);
        buf.writeVarInt(index);
        buf.writeVarInt(total);
        buf.writeVarInt(bytes);
        buf.writeUtf(number, PhoneMessageActionPacket.MAX_NUMBER);
        buf.writeByteArray(data);
    }

    public static PhoneVoiceNotePacket decode(FriendlyByteBuf buf) {
        int session = buf.readVarInt();
        int ordinal = buf.readUnsignedByte();
        if (ordinal >= Part.values().length) {
            throw new DecoderException("geste de vocal inconnu : " + ordinal);
        }
        int upload = buf.readVarInt();
        int index = buf.readVarInt();
        int total = buf.readVarInt();
        int bytes = buf.readVarInt();
        if (index < 0 || index > MAX_TOTAL || total < 0 || total > MAX_TOTAL || bytes < 0 || bytes > MAX_BYTES
                || session < 0 || upload < 0) {
            throw new DecoderException("numéros hors bornes");
        }
        String number = buf.readUtf(PhoneMessageActionPacket.MAX_NUMBER);
        byte[] data = buf.readByteArray(PhotoRules.CHUNK_BYTES);
        return new PhoneVoiceNotePacket(session, Part.values()[ordinal], upload, index, total, bytes, number, data);
    }

    /** Sur le fil du serveur. */
    public static void handle(PhoneVoiceNotePacket packet, Supplier<NetworkEvent.Context> context) {
        ServerPlayer sender = context.get().getSender();
        if (sender != null) {
            VoiceNotes.act(sender, packet);
        }
    }
}
