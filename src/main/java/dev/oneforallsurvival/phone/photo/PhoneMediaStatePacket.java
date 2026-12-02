package dev.oneforallsurvival.phone.photo;

import io.netty.handler.codec.DecoderException;
import java.util.UUID;
import java.util.function.Supplier;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

/**
 * Serveur vers client (lot T4, tâche 3) : ce que le serveur dit des photos d'un porteur. Ni auteur, ni téléphone, ni
 * titulaire : des identifiants de photos, des tailles et des issues. Tout est borné dès la construction.
 *
 * <ul>
 *   <li>{@link Kind#OUTCOME} : l'issue d'un envoi ({@link #upload}, {@link #outcome}, et {@link #photo} si elle est
 *       rangée).
 * </ul>
 */
public record PhoneMediaStatePacket(Kind kind, int upload, PhotoStore.Outcome outcome, UUID photo) {

    private static final UUID NO_PHOTO = new UUID(0L, 0L);

    public enum Kind { OUTCOME }

    public PhoneMediaStatePacket {
        if (kind == null || outcome == null) {
            throw new IllegalArgumentException("kind");
        }
        upload = Math.max(0, upload);
        photo = photo == null ? NO_PHOTO : photo;
    }

    /** L'issue d'un envoi ; {@code photo} est l'identifiant rangé (nul si l'envoi est refusé). */
    public static PhoneMediaStatePacket outcome(int upload, PhotoStore.Outcome outcome, UUID photo) {
        return new PhoneMediaStatePacket(Kind.OUTCOME, upload, outcome, photo);
    }

    /** L'identifiant de photo est celui d'un fichier du serveur : jamais dans un journal. */
    @Override
    public String toString() {
        return "PhoneMediaStatePacket[kind=" + kind + ", upload=" + upload + ", outcome=" + outcome + ", photo=***]";
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeByte(kind.ordinal());
        buf.writeVarInt(upload);
        buf.writeByte(outcome.ordinal());
        buf.writeUUID(photo);
    }

    public static PhoneMediaStatePacket decode(FriendlyByteBuf buf) {
        pick(Kind.values(), buf.readUnsignedByte(), "genre");
        int upload = buf.readVarInt();
        PhotoStore.Outcome outcome = pick(PhotoStore.Outcome.values(), buf.readUnsignedByte(), "issue");
        return outcome(upload, outcome, buf.readUUID());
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
