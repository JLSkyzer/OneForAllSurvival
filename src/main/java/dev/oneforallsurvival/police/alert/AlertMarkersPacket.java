package dev.oneforallsurvival.police.alert;

import dev.oneforallsurvival.phone.social.PacketBounds;
import io.netty.handler.codec.DecoderException;
import java.util.List;
import java.util.Objects;
import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

/**
 * Serveur vers client : les alertes ouvertes que ce joueur doit voir (lot P5, tâche 1). La liste est complète à chaque envoi
 * (une alerte close ou expirée n'y est plus, une liste vide efface tout) ; le client n'affiche que ce qu'il reçoit et efface
 * seul ce qui ne lui arrive plus. Jamais envoyé à un joueur qui n'a pas le rôle ({@link RoleAlerts}). Au plus
 * {@value #MAX_MARKERS} repères, étiquettes de {@value AlertRules#MAX_LABEL} caractères au plus ; les {@code toString}
 * masquent les étiquettes.
 */
public record AlertMarkersPacket(List<Marker> markers) {

    public static final int MAX_MARKERS = 32;
    /** Borne des coordonnées d'un repère (la bordure du monde vanilla en tient dans 30 millions). */
    public static final double MAX_COORD = 3.0e7;
    public static final int MAX_SECONDS = 86_400;

    public AlertMarkersPacket {
        markers = PacketBounds.first(markers, MAX_MARKERS);
    }

    /** Une alerte : son numéro, son type, le nom que ce joueur lit, où, et ce qu'il lui reste à vivre. */
    public record Marker(int id, AlertKind kind, String label, double x, double y, double z, int secondsLeft) {

        public Marker {
            Objects.requireNonNull(kind, "kind");
            label = PacketBounds.cut(label, AlertRules.MAX_LABEL);
            secondsLeft = Math.max(0, Math.min(MAX_SECONDS, secondsLeft));
        }

        @Override
        public String toString() {
            return "Marker[#" + id + " " + kind + ", label=<masqué>]";
        }
    }

    @Override
    public String toString() {
        return "AlertMarkersPacket[markers=" + markers.size() + "]";
    }

    private static double coord(double value) {
        return Double.isFinite(value) ? Math.max(-MAX_COORD, Math.min(MAX_COORD, value)) : 0.0;
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeVarInt(markers.size());
        for (Marker m : markers) {
            buf.writeVarInt(m.id());
            buf.writeVarInt(m.kind().ordinal());
            buf.writeUtf(m.label(), AlertRules.MAX_LABEL);
            buf.writeDouble(coord(m.x()));
            buf.writeDouble(coord(m.y()));
            buf.writeDouble(coord(m.z()));
            buf.writeVarInt(m.secondsLeft());
        }
    }

    public static AlertMarkersPacket decode(FriendlyByteBuf buf) {
        int n = buf.readVarInt();
        if (n < 0 || n > MAX_MARKERS) {
            throw new DecoderException("trop de repères d'alerte : " + n);
        }
        Marker[] out = new Marker[n];
        for (int i = 0; i < n; i++) {
            int id = buf.readVarInt();
            AlertKind kind = AlertKind.byOrdinal(buf.readVarInt());
            String label = buf.readUtf(AlertRules.MAX_LABEL);
            double x = buf.readDouble();
            double y = buf.readDouble();
            double z = buf.readDouble();
            int seconds = buf.readVarInt();
            if (!(Math.abs(x) <= MAX_COORD && Math.abs(y) <= MAX_COORD && Math.abs(z) <= MAX_COORD)
                    || seconds < 0 || seconds > MAX_SECONDS) {
                throw new DecoderException("repère d'alerte hors bornes");
            }
            out[i] = new Marker(id, kind, label, x, y, z, seconds);
        }
        return new AlertMarkersPacket(List.of(out));
    }

    public static void handle(AlertMarkersPacket packet, Supplier<NetworkEvent.Context> context) {
        context.get().setPacketHandled(true);
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> dev.oneforallsurvival.police.alert.client.AlertMarkersClient.receive(packet));
    }
}
