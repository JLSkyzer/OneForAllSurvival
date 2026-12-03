package dev.oneforallsurvival.phone.photo;

import io.netty.handler.codec.DecoderException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

/**
 * Serveur vers client (lot T4, tâches 3 et 4) : ce que le serveur dit des photos d'un porteur. Ni auteur, ni téléphone,
 * ni titulaire : des identifiants de photos, des tailles et des issues. Tout est borné dès la construction (jamais un
 * envoi que la lecture refuse).
 *
 * <ul>
 *   <li>{@link Kind#OUTCOME} : l'issue d'un envoi ({@link #upload}, {@link #outcome}, et {@link #photo} si elle est
 *       rangée) ;
 *   <li>{@link Kind#GALLERY} : la galerie du téléphone ouvert ({@link #photos}, la plus récente en tête) ;
 *   <li>{@link Kind#PART} : un morceau d'image ({@link #photo}, {@link #index} sur {@link #total}, {@link #data}) ;
 *   <li>{@link Kind#REMOVED} : cette photo est retirée par l'équipe, à oublier partout ;
 *   <li>{@link Kind#MISSING} : cette image ne se donne pas. Même réponse pour une photo inconnue, retirée, d'un autre ou
 *       qui n'est dans aucune galerie de ce téléphone : rien ne dit si elle existe.
 * </ul>
 *
 * <p>{@link #thumb} (lot T5) : le morceau ou le refus concerne la vignette d'Écho de cette photo, pas l'image entière.
 */
public record PhoneMediaStatePacket(Kind kind, int upload, PhotoStore.Outcome outcome, UUID photo, int index,
        int total, List<PhotoRef> photos, byte[] data, boolean thumb) {

    private static final UUID NO_PHOTO = new UUID(0L, 0L);
    private static final byte[] NONE = new byte[0];

    /** Photos d'une galerie au plus dans un paquet : le plafond réglable de {@code galleryMax}. */
    public static final int MAX_PHOTOS = PhoneGallery.MAX_PER_PHONE;

    public enum Kind { OUTCOME, GALLERY, PART, REMOVED, MISSING }

    public PhoneMediaStatePacket {
        if (kind == null || outcome == null) {
            throw new IllegalArgumentException("kind");
        }
        upload = Math.max(0, upload);
        photo = photo == null ? NO_PHOTO : photo;
        total = Math.max(0, Math.min(total, PhoneMediaUploadPacket.MAX_TOTAL));
        index = Math.max(0, Math.min(index, PhoneMediaUploadPacket.MAX_TOTAL));
        photos = photos == null ? List.of() : List.copyOf(photos.subList(0, Math.min(photos.size(), MAX_PHOTOS)));
        thumb = (kind == Kind.PART || kind == Kind.MISSING) && thumb;
        if (data == null) {
            data = NONE;
        }
        if (data.length > PhotoRules.CHUNK_BYTES) {
            throw new IllegalArgumentException("morceau de " + data.length + " octets (au plus "
                    + PhotoRules.CHUNK_BYTES + ")");
        }
    }

    /** Un état sans vignette (tout ce qui précède le lot T5). */
    public PhoneMediaStatePacket(Kind kind, int upload, PhotoStore.Outcome outcome, UUID photo, int index, int total,
            List<PhotoRef> photos, byte[] data) {
        this(kind, upload, outcome, photo, index, total, photos, data, false);
    }

    /** L'issue d'un envoi ; {@code photo} est l'identifiant rangé (nul si l'envoi est refusé). */
    public static PhoneMediaStatePacket outcome(int upload, PhotoStore.Outcome outcome, UUID photo) {
        return new PhoneMediaStatePacket(Kind.OUTCOME, upload, outcome, photo, 0, 0, List.of(), NONE);
    }

    public static PhoneMediaStatePacket gallery(List<PhotoRef> photos) {
        return new PhoneMediaStatePacket(Kind.GALLERY, 0, PhotoStore.Outcome.STORED, null, 0, 0, photos, NONE);
    }

    public static PhoneMediaStatePacket part(UUID photo, int index, int total, byte[] data) {
        return new PhoneMediaStatePacket(Kind.PART, 0, PhotoStore.Outcome.STORED, photo, index, total, List.of(), data);
    }

    /** Un morceau de la vignette de cette photo. */
    public static PhoneMediaStatePacket thumbPart(UUID photo, int index, int total, byte[] data) {
        return new PhoneMediaStatePacket(Kind.PART, 0, PhotoStore.Outcome.STORED, photo, index, total, List.of(), data,
                true);
    }

    /** La vignette de cette photo ne se donne pas. */
    public static PhoneMediaStatePacket thumbMissing(UUID photo) {
        return new PhoneMediaStatePacket(Kind.MISSING, 0, PhotoStore.Outcome.STORED, photo, 0, 0, List.of(), NONE,
                true);
    }

    public static PhoneMediaStatePacket removed(UUID photo) {
        return new PhoneMediaStatePacket(Kind.REMOVED, 0, PhotoStore.Outcome.STORED, photo, 0, 0, List.of(), NONE);
    }

    public static PhoneMediaStatePacket missing(UUID photo) {
        return new PhoneMediaStatePacket(Kind.MISSING, 0, PhotoStore.Outcome.STORED, photo, 0, 0, List.of(), NONE);
    }

    /** Ni identifiant de photo ni octet d'image : que le genre, l'issue et des tailles. */
    @Override
    public String toString() {
        return "PhoneMediaStatePacket[kind=" + kind + ", upload=" + upload + ", outcome=" + outcome + ", photo=***, "
                + (index + 1) + "/" + total + ", photos=" + photos.size() + ", data=***(" + data.length + "), vignette=" + thumb + "]";
    }

    // ---------------------------------------------------------------------------------------------
    // Réseau
    // ---------------------------------------------------------------------------------------------

    public void encode(FriendlyByteBuf buf) {
        buf.writeByte(kind.ordinal());
        switch (kind) {
            case OUTCOME -> {
                buf.writeVarInt(upload);
                buf.writeByte(outcome.ordinal());
                buf.writeUUID(photo);
            }
            case GALLERY -> {
                buf.writeVarInt(photos.size());
                for (PhotoRef ref : photos) {
                    buf.writeUUID(ref.id());
                    buf.writeLong(ref.atMillis());
                    buf.writeBoolean(ref.selfie());
                }
            }
            case PART -> {
                buf.writeUUID(photo);
                buf.writeVarInt(index);
                buf.writeVarInt(total);
                buf.writeByteArray(data);
                buf.writeBoolean(thumb);
            }
            case REMOVED -> buf.writeUUID(photo);
            case MISSING -> {
                buf.writeUUID(photo);
                buf.writeBoolean(thumb);
            }
        }
    }

    public static PhoneMediaStatePacket decode(FriendlyByteBuf buf) {
        Kind kind = pick(Kind.values(), buf.readUnsignedByte(), "genre");
        switch (kind) {
            case OUTCOME -> {
                int upload = buf.readVarInt();
                PhotoStore.Outcome outcome = pick(PhotoStore.Outcome.values(), buf.readUnsignedByte(), "issue");
                return outcome(upload, outcome, buf.readUUID());
            }
            case GALLERY -> {
                int n = buf.readVarInt();
                if (n < 0 || n > MAX_PHOTOS) {
                    throw new DecoderException("photos : " + n + " (au plus " + MAX_PHOTOS + ")");
                }
                List<PhotoRef> photos = new ArrayList<>(n);
                for (int i = 0; i < n; i++) {
                    photos.add(new PhotoRef(buf.readUUID(), buf.readLong(), buf.readBoolean()));
                }
                return gallery(photos);
            }
            case PART -> {
                UUID photo = buf.readUUID();
                int index = buf.readVarInt();
                int total = buf.readVarInt();
                if (total <= 0 || total > PhoneMediaUploadPacket.MAX_TOTAL || index < 0 || index >= total) {
                    throw new DecoderException("morceau " + index + " sur " + total);
                }
                byte[] data = buf.readByteArray(PhotoRules.CHUNK_BYTES);
                return buf.readBoolean() ? thumbPart(photo, index, total, data) : part(photo, index, total, data);
            }
            case REMOVED -> {
                return removed(buf.readUUID());
            }
            default -> {
                UUID photo = buf.readUUID();
                return buf.readBoolean() ? thumbMissing(photo) : missing(photo);
            }
        }
    }

    private static <E> E pick(E[] values, int ordinal, String what) {
        if (ordinal < 0 || ordinal >= values.length) {
            throw new DecoderException(what + " inconnu : " + ordinal);
        }
        return values[ordinal];
    }

    /** Côté client, sur son fil principal. */
    public static void handle(PhoneMediaStatePacket packet, Supplier<NetworkEvent.Context> context) {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> dev.oneforallsurvival.phone.client.PhoneClient.acceptMedia(packet));
    }
}
