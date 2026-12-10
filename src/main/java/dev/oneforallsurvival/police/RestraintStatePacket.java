package dev.oneforallsurvival.police;

import io.netty.handler.codec.DecoderException;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

/**
 * Serveur vers client (lot P1, tâche 5) : l'état de contrainte du joueur qui le reçoit. Envoyé à la pose, à l'ouverture, à
 * la connexion d'un menotté, au début et à la fin d'une escorte. Le client ne s'en sert que pour afficher (bandeau, sprint coupé, écrans refermés) : le serveur
 * reste seul à juger des gestes. Un joueur libre n'a ni compte ni escorteur. {@code toString} sans UUID.
 *
 * @param cuffed vrai si le joueur est menotté
 * @param connectedMillis temps connecté déjà passé sous menottes, à l'instant de l'envoi
 * @param escortedBy le policier qui l'escorte (vide tant que personne)
 */
public record RestraintStatePacket(boolean cuffed, long connectedMillis, Optional<UUID> escortedBy) {

    /** Borne du compte envoyé : largement au-dessus du plus long délai réglable. */
    public static final long MAX_CONNECTED_MILLIS = 7L * 24 * 60 * 60 * 1000;

    public RestraintStatePacket {
        Objects.requireNonNull(escortedBy, "escortedBy");
        connectedMillis = cuffed ? Math.max(0L, Math.min(MAX_CONNECTED_MILLIS, connectedMillis)) : 0L;
        escortedBy = cuffed ? escortedBy : Optional.empty();
    }

    /** L'état d'un joueur libre. */
    public static RestraintStatePacket free() {
        return new RestraintStatePacket(false, 0L, Optional.empty());
    }

    @Override
    public String toString() {
        return "RestraintStatePacket[cuffed=" + cuffed + ", connectedMillis=" + connectedMillis + ", escorted="
                + escortedBy.isPresent() + "]";
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeBoolean(cuffed);
        buf.writeVarLong(connectedMillis);
        buf.writeBoolean(escortedBy.isPresent());
        escortedBy.ifPresent(buf::writeUUID);
    }

    public static RestraintStatePacket decode(FriendlyByteBuf buf) {
        boolean cuffed = buf.readBoolean();
        long connected = buf.readVarLong();
        if (connected < 0L || connected > MAX_CONNECTED_MILLIS) {
            throw new DecoderException("compte de menottes hors bornes : " + connected);
        }
        Optional<UUID> escortedBy = buf.readBoolean() ? Optional.of(buf.readUUID()) : Optional.empty();
        return new RestraintStatePacket(cuffed, connected, escortedBy);
    }

    public static void handle(RestraintStatePacket packet, Supplier<NetworkEvent.Context> context) {
        context.get().setPacketHandled(true);
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> dev.oneforallsurvival.police.client.RestraintClient.receive(packet));
    }
}
