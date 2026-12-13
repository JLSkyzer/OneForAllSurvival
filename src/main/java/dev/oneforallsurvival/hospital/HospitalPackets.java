package dev.oneforallsurvival.hospital;

import dev.oneforallsurvival.bench.BenchNetwork;
import dev.oneforallsurvival.hospital.station.HospitalAccess;
import dev.oneforallsurvival.hospital.station.StationCatalog;
import dev.oneforallsurvival.hospital.station.StationEvents;
import dev.oneforallsurvival.hospital.station.StationKind;
import dev.oneforallsurvival.phone.social.PacketBounds;
import io.netty.handler.codec.DecoderException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;

/**
 * Les paquets de l'hôpital alimenté (lot M5). Le protocole du canal ({@code BenchNetwork.PROTOCOL}) est monté une seule
 * fois pour le lot ; les identifiants suivent {@code BenchNetwork.ID_STATION_CATALOG}. Rien n'est cru du client : une
 * action repasse par {@link HospitalAccess} et par la portée avant d'atteindre le geste de la station.
 */
public final class HospitalPackets {

    /** Action : lancer le traitement de la station (centrifugeuse, purificateur). */
    public static final int ACTION_START = 0;

    private static final int MAX_STATIONS = 128;

    private HospitalPackets() {}

    public static void register() {
        BenchNetwork.CHANNEL.messageBuilder(Catalog.class, BenchNetwork.ID_STATION_CATALOG, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(Catalog::encode).decoder(Catalog::decode).consumerMainThread(Catalog::handle).add();
        BenchNetwork.CHANNEL.messageBuilder(Action.class, BenchNetwork.ID_STATION_ACTION, NetworkDirection.PLAY_TO_SERVER)
                .encoder(Action::encode).decoder(Action::decode).consumerMainThread(Action::handle).add();
        BenchNetwork.CHANNEL.messageBuilder(LyingMark.class, BenchNetwork.ID_LYING_MARK, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(LyingMark::encode).decoder(LyingMark::decode).consumerMainThread(LyingMark::handle).add();
        dev.oneforallsurvival.hospital.surgery.OperationPackets.register();
        dev.oneforallsurvival.hospital.pharmacy.PharmacyDataPacket.register();
    }

    /**
     * Serveur vers client : ce joueur est allongé (cap {@code yaw}, la direction où il regarde, du côté des pieds) ou ne
     * l'est plus. La pose couchée, elle, voyage par les données synchronisées de l'entité ; ce paquet ne sert qu'à
     * dessiner le corps dans l'axe de son bloc ({@link dev.oneforallsurvival.hospital.client.LyingClient}). Envoyé aux
     * clients qui le suivent (lui compris) à l'allongement et au relèvement, et à celui qui commence à le suivre.
     */
    public record LyingMark(UUID player, boolean lying, float yaw) {

        public void encode(FriendlyByteBuf buf) {
            buf.writeUUID(player);
            buf.writeBoolean(lying);
            buf.writeFloat(yaw);
        }

        public static LyingMark decode(FriendlyByteBuf buf) {
            return new LyingMark(buf.readUUID(), buf.readBoolean(), buf.readFloat());
        }

        public static void handle(LyingMark packet, Supplier<NetworkEvent.Context> context) {
            context.get().setPacketHandled(true);
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                    () -> () -> dev.oneforallsurvival.hospital.client.LyingClient.receive(packet));
        }
    }

    /** Serveur vers client : les blocs qui sont des stations, pour que le client écarte les clics d'Hospitals. */
    public record Catalog(List<StationCatalog.Entry> entries) {

        public Catalog {
            entries = PacketBounds.first(entries, MAX_STATIONS);
        }

        public void encode(FriendlyByteBuf buf) {
            buf.writeVarInt(entries.size());
            for (StationCatalog.Entry entry : entries) {
                buf.writeResourceLocation(entry.block());
                buf.writeByte(entry.kind().ordinal());
                buf.writeBoolean(entry.refrigerated());
            }
        }

        public static Catalog decode(FriendlyByteBuf buf) {
            int n = buf.readVarInt();
            if (n < 0 || n > MAX_STATIONS) {
                throw new DecoderException("trop de stations : " + n);
            }
            List<StationCatalog.Entry> out = new ArrayList<>(n);
            for (int i = 0; i < n; i++) {
                out.add(new StationCatalog.Entry(buf.readResourceLocation(),
                        PacketBounds.pick(StationKind.values(), buf.readUnsignedByte(), "genre de station"),
                        buf.readBoolean()));
            }
            return new Catalog(out);
        }

        public static void handle(Catalog packet, Supplier<NetworkEvent.Context> context) {
            context.get().setPacketHandled(true);
            StationCatalog.receive(packet.entries());
        }
    }

    /** Client vers serveur : un geste sur la station à {@code pos} ({@link #ACTION_START}). */
    public record Action(BlockPos pos, int action) {

        public void encode(FriendlyByteBuf buf) {
            buf.writeBlockPos(pos);
            buf.writeByte(action);
        }

        public static Action decode(FriendlyByteBuf buf) {
            return new Action(buf.readBlockPos(), buf.readUnsignedByte());
        }

        public static void handle(Action packet, Supplier<NetworkEvent.Context> context) {
            NetworkEvent.Context ctx = context.get();
            ctx.setPacketHandled(true);
            if (ctx.getSender() != null) {
                handleAction(ctx.getSender(), packet.pos(), packet.action());
            }
        }
    }

    /**
     * Le serveur reçoit un geste de station. Refusé, sans effet, quand : le bloc n'est pas une station, le joueur est
     * trop loin ({@link HospitalConfig#stationReach()}), à terre, sans le rôle ou sans courant, ou quand aucun geste
     * n'est branché pour ce genre. Rend vrai quand le geste a été remis à la station.
     */
    public static boolean handleAction(ServerPlayer player, BlockPos pos, int action) {
        if (!(player.level() instanceof ServerLevel level) || !level.isLoaded(pos)) {
            return false;
        }
        double reach = HospitalConfig.stationReach();
        if (player.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) > reach * reach) {
            return false;
        }
        StationKind kind = StationCatalog.kindOf(level.getBlockState(pos)).orElse(null);
        if (kind == null || HospitalAccess.require(player, level, pos, kind) != HospitalAccess.Access.OK) {
            return false;
        }
        return StationEvents.dispatchAction(player, level, pos, kind, action);
    }
}
