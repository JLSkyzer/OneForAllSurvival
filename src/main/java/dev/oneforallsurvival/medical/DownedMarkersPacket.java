package dev.oneforallsurvival.medical;

import dev.oneforallsurvival.phone.social.PacketBounds;
import io.netty.handler.codec.DecoderException;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

/**
 * Serveur vers client : les joueurs à terre que ce médecin doit voir (lot M2, tâche 4). La liste est complète à chaque
 * envoi (un blessé relevé, mort, déconnecté ou parti dans un autre monde n'y est plus, une liste vide efface tout) ; le
 * client n'affiche que ce qu'il reçoit, et efface seul ce qui ne lui arrive plus ({@link
 * dev.oneforallsurvival.medical.client.DownedMarkersClient#STALE_TICKS}). Jamais envoyé à un joueur qui n'est pas médecin
 * ({@link DoctorAlerts}). Au plus {@value #MAX_MARKERS} repères, noms de {@value #MAX_NAME} caractères au plus ; les
 * {@code toString} masquent identifiants et noms.
 */
public record DownedMarkersPacket(List<Marker> markers) {

    public static final int MAX_MARKERS = 64;
    public static final int MAX_NAME = 16;
    /** Borne des coordonnées d'un repère (la bordure du monde vanilla en tient dans 30 millions). */
    public static final double MAX_COORD = 3.0e7;
    /** Borne du temps restant affiché (secondes) : cinq minutes de garde-fou, réglable à quelques heures au plus. */
    public static final int MAX_SECONDS = 86_400;

    public DownedMarkersPacket {
        markers = PacketBounds.first(markers, MAX_MARKERS);
    }

    /** Un joueur à terre : qui, le nom que ce médecin lit, où, et le temps qu'il lui reste avant de se relever seul. */
    public record Marker(UUID player, String name, double x, double y, double z, int secondsLeft) {

        public Marker {
            Objects.requireNonNull(player, "player");
            name = PacketBounds.cut(name, MAX_NAME);
            secondsLeft = Math.max(0, Math.min(MAX_SECONDS, secondsLeft));
        }

        @Override
        public String toString() {
            return "Marker[player=<masqué>, name=<masqué>, secondsLeft=" + secondsLeft + "]";
        }
    }

    @Override
    public String toString() {
        return "DownedMarkersPacket[markers=" + markers.size() + "]";
    }

    private static double coord(double value) {
        return Double.isFinite(value) ? Math.max(-MAX_COORD, Math.min(MAX_COORD, value)) : 0.0;
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeVarInt(markers.size());
        for (Marker m : markers) {
            buf.writeUUID(m.player());
            buf.writeUtf(m.name(), MAX_NAME);
            buf.writeDouble(coord(m.x()));
            buf.writeDouble(coord(m.y()));
            buf.writeDouble(coord(m.z()));
            buf.writeVarInt(m.secondsLeft());
        }
    }

    public static DownedMarkersPacket decode(FriendlyByteBuf buf) {
        int n = buf.readVarInt();
        if (n < 0 || n > MAX_MARKERS) {
            throw new DecoderException("trop de repères : " + n);
        }
        Marker[] out = new Marker[n];
        for (int i = 0; i < n; i++) {
            UUID player = buf.readUUID();
            String name = buf.readUtf(MAX_NAME);
            double x = buf.readDouble();
            double y = buf.readDouble();
            double z = buf.readDouble();
            int seconds = buf.readVarInt();
            if (!(Math.abs(x) <= MAX_COORD && Math.abs(y) <= MAX_COORD && Math.abs(z) <= MAX_COORD)
                    || seconds < 0 || seconds > MAX_SECONDS) {
                throw new DecoderException("repère hors bornes");
            }
            out[i] = new Marker(player, name, x, y, z, seconds);
        }
        return new DownedMarkersPacket(List.of(out));
    }

    public static void handle(DownedMarkersPacket packet, Supplier<NetworkEvent.Context> context) {
        context.get().setPacketHandled(true);
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> dev.oneforallsurvival.medical.client.DownedMarkersClient.receive(packet));
    }
}
