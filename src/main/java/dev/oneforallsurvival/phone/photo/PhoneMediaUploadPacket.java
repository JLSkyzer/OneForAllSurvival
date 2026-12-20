package dev.oneforallsurvival.phone.photo;

import io.netty.handler.codec.DecoderException;
import java.nio.ByteBuffer;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

/**
 * Client vers serveur (lot T4, tâches 3 et 4) : un geste de photos depuis l'écran du téléphone ouvert sous le numéro
 * {@link #session}, ou le viseur de l'appareil photo. Rien n'est cru : {@link PhotoActions#act} revérifie la session, le
 * téléphone en main, le verrou et la batterie, puis l'assembleur ({@link PhotoUploads}) juge chaque morceau.
 *
 * <p>Les gestes de la galerie ({@link Part#LIST}, {@link Part#FETCH}, {@link Part#DELETE}, {@link Part#SAVE}) n'ont pas
 * de morceau : {@code FETCH}, {@code DELETE} et {@code SAVE} portent l'identifiant de la photo dans {@code data} (16
 * octets), le serveur le relit ({@link #photo()}) et le juge comme tout le reste.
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
 * @param thumb {@link Part#FETCH} (lot T5) : la vignette d'une photo publiée sur Écho, pas l'image entière
 * @param video {@link Part#BEGIN} : l'envoi est une vidéo ({@link VideoContainer}), jugée aux plafonds des vidéos
 */
public record PhoneMediaUploadPacket(int session, Part part, int upload, int index, int total, int bytes,
        boolean selfie, byte[] data, boolean thumb, boolean video) {

    /** Borne du nombre de morceaux d'un paquet : au-dessus de ce que permet la taille maximale réglable (280). */
    public static final int MAX_TOTAL = 300;
    /** Borne de la taille annoncée : le plus haut plafond réglable de {@code photoMaxBytes} (8 Mio). */
    public static final int MAX_BYTES = 8_388_608;

    /**
     * Les gestes : les quatre temps d'un envoi, puis ceux de la galerie (demander la liste, demander une image, retirer
     * une photo de la galerie, l'y enregistrer).
     */
    public enum Part { BEGIN, CHUNK, END, CANCEL, LIST, FETCH, DELETE, SAVE }

    public PhoneMediaUploadPacket {
        if (part == null) {
            throw new IllegalArgumentException("part");
        }
        session = Math.max(0, session);
        upload = Math.max(0, upload);
        index = Math.max(0, Math.min(index, MAX_TOTAL));
        total = Math.max(0, Math.min(total, MAX_TOTAL));
        bytes = Math.max(0, Math.min(bytes, MAX_BYTES));
        thumb = part == Part.FETCH && thumb;
        video = part == Part.BEGIN && video;
        if (data == null) {
            data = new byte[0];
        }
        if (data.length > PhotoRules.CHUNK_BYTES) {
            throw new IllegalArgumentException("morceau de " + data.length + " octets (au plus "
                    + PhotoRules.CHUNK_BYTES + ")");
        }
    }

    private static final byte[] NONE = new byte[0];

    /** Un geste sans vignette (tout ce qui précède le lot T5). */
    public PhoneMediaUploadPacket(int session, Part part, int upload, int index, int total, int bytes, boolean selfie,
            byte[] data) {
        this(session, part, upload, index, total, bytes, selfie, data, false, false);
    }

    /** Un geste qui n'est pas une vidéo (tout ce qui précède les vidéos). */
    public PhoneMediaUploadPacket(int session, Part part, int upload, int index, int total, int bytes, boolean selfie,
            byte[] data, boolean thumb) {
        this(session, part, upload, index, total, bytes, selfie, data, thumb, false);
    }

    public static PhoneMediaUploadPacket begin(int session, int upload, int bytes, boolean selfie) {
        return begin(session, upload, bytes, selfie, false);
    }

    /** Le début d'un envoi ; {@code video} : une vidéo ({@link VideoContainer}), jugée aux plafonds des vidéos. */
    public static PhoneMediaUploadPacket begin(int session, int upload, int bytes, boolean selfie, boolean video) {
        return new PhoneMediaUploadPacket(session, Part.BEGIN, upload, 0, PhotoUploads.totalFor(bytes), bytes,
                selfie, NONE, false, video);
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

    public static PhoneMediaUploadPacket list(int session) {
        return new PhoneMediaUploadPacket(session, Part.LIST, 0, 0, 0, 0, false, NONE);
    }

    public static PhoneMediaUploadPacket fetch(int session, UUID photo) {
        return forPhoto(session, Part.FETCH, photo);
    }

    /** La vignette d'une photo publiée sur Écho (lot T5). */
    public static PhoneMediaUploadPacket fetchThumb(int session, UUID photo) {
        PhoneMediaUploadPacket whole = fetch(session, photo);
        return new PhoneMediaUploadPacket(whole.session(), Part.FETCH, 0, 0, 0, 0, false, whole.data(), true, false);
    }

    public static PhoneMediaUploadPacket delete(int session, UUID photo) {
        return forPhoto(session, Part.DELETE, photo);
    }

    public static PhoneMediaUploadPacket save(int session, UUID photo) {
        return forPhoto(session, Part.SAVE, photo);
    }

    private static PhoneMediaUploadPacket forPhoto(int session, Part part, UUID photo) {
        ByteBuffer id = ByteBuffer.allocate(16);
        id.putLong(photo.getMostSignificantBits()).putLong(photo.getLeastSignificantBits());
        return new PhoneMediaUploadPacket(session, part, 0, 0, 0, 0, false, id.array());
    }

    /** L'identifiant de photo d'un geste de galerie ; vide pour un autre geste ou des octets qui n'en sont pas un. */
    public Optional<UUID> photo() {
        if ((part != Part.FETCH && part != Part.DELETE && part != Part.SAVE) || data.length != 16) {
            return Optional.empty();
        }
        ByteBuffer id = ByteBuffer.wrap(data);
        return Optional.of(new UUID(id.getLong(), id.getLong()));
    }

    /** Aucun octet d'image dans un journal : que le numéro de session, le geste et les tailles. */
    @Override
    public String toString() {
        return "PhoneMediaUploadPacket[session=" + session + ", part=" + part + ", upload=" + upload + ", index="
                + index + ", total=" + total + ", bytes=" + bytes + ", selfie=" + selfie + ", data=***("
                + data.length + "), vignette=" + thumb + ", video=" + video + "]";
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
        buf.writeBoolean(thumb);
        buf.writeBoolean(video);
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
        boolean thumb = buf.readBoolean();
        return new PhoneMediaUploadPacket(session, Part.values()[ordinal], upload, index, total, bytes, selfie, data,
                thumb, buf.readBoolean());
    }

    /** Sur le fil du serveur (consommateur du fil principal). */
    public static void handle(PhoneMediaUploadPacket packet, Supplier<NetworkEvent.Context> context) {
        ServerPlayer sender = context.get().getSender();
        if (sender != null) {
            PhotoActions.act(sender, packet);
        }
    }
}
