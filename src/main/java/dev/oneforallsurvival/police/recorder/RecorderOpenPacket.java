package dev.oneforallsurvival.police.recorder;

import dev.oneforallsurvival.phone.social.PacketBounds;
import dev.oneforallsurvival.police.alert.AlertRules;
import dev.oneforallsurvival.police.recorder.RecorderLog.Kind;
import dev.oneforallsurvival.police.recorder.RecorderRules.Zone;
import io.netty.handler.codec.DecoderException;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

/**
 * Serveur vers client : l'écran de lecture d'un enregistreur de passage (lot P5, tâche 6). Les lignes arrivent la plus
 * récente d'abord, avec des heures déjà écrites par le serveur ; un masqué n'a aucun nom. {@code toString} ne montre aucun
 * nom. Au plus {@value #MAX_LINES} lignes.
 */
public record RecorderOpenPacket(BlockPos pos, String ownerName, int state, Zone zone, Zone max, boolean canConfigure,
        List<Line> lines) {

    public static final int MAX_LINES = 2000;
    public static final int MAX_STATE = 3;
    public static final int MAX_SIZE = 64;
    private static final int MAX_TIME = 24;

    public RecorderOpenPacket {
        lines = PacketBounds.first(lines, MAX_LINES);
        ownerName = PacketBounds.cut(ownerName, AlertRules.MAX_LABEL);
    }

    /** Une ligne : entrée ({@code from} seul) ou trou (de {@code from} à {@code to}). */
    public record Line(Kind kind, String from, String to, String name, boolean masked) {

        public Line {
            from = PacketBounds.cut(from, MAX_TIME);
            to = PacketBounds.cut(to, MAX_TIME);
            name = PacketBounds.cut(name, AlertRules.MAX_LABEL);
        }

        @Override
        public String toString() {
            return "Line[" + kind + "]";
        }
    }

    @Override
    public String toString() {
        return "RecorderOpenPacket[lines=" + lines.size() + "]";
    }

    private static void writeZone(FriendlyByteBuf buf, Zone zone) {
        buf.writeVarInt(zone.x());
        buf.writeVarInt(zone.y());
        buf.writeVarInt(zone.z());
    }

    private static Zone readZone(FriendlyByteBuf buf) {
        Zone zone = new Zone(buf.readVarInt(), buf.readVarInt(), buf.readVarInt());
        if (zone.x() < 1 || zone.y() < 1 || zone.z() < 1 || zone.x() > MAX_SIZE || zone.y() > MAX_SIZE
                || zone.z() > MAX_SIZE) {
            throw new DecoderException("zone hors bornes");
        }
        return zone;
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeBlockPos(pos);
        buf.writeUtf(ownerName, AlertRules.MAX_LABEL);
        buf.writeVarInt(state);
        writeZone(buf, zone);
        writeZone(buf, max);
        buf.writeBoolean(canConfigure);
        buf.writeVarInt(lines.size());
        for (Line line : lines) {
            buf.writeVarInt(line.kind().ordinal());
            buf.writeUtf(line.from(), MAX_TIME);
            buf.writeUtf(line.to(), MAX_TIME);
            buf.writeUtf(line.name(), AlertRules.MAX_LABEL);
            buf.writeBoolean(line.masked());
        }
    }

    public static RecorderOpenPacket decode(FriendlyByteBuf buf) {
        BlockPos pos = buf.readBlockPos();
        String owner = buf.readUtf(AlertRules.MAX_LABEL);
        int state = buf.readVarInt();
        if (state < 0 || state > MAX_STATE) {
            throw new DecoderException("état d'enregistreur inconnu : " + state);
        }
        Zone zone = readZone(buf);
        Zone max = readZone(buf);
        boolean canConfigure = buf.readBoolean();
        int n = buf.readVarInt();
        if (n < 0 || n > MAX_LINES) {
            throw new DecoderException("trop de lignes : " + n);
        }
        Line[] lines = new Line[n];
        for (int i = 0; i < n; i++) {
            lines[i] = new Line(PacketBounds.pick(Kind.values(), buf.readVarInt(), "type de ligne"),
                    buf.readUtf(MAX_TIME), buf.readUtf(MAX_TIME), buf.readUtf(AlertRules.MAX_LABEL), buf.readBoolean());
        }
        return new RecorderOpenPacket(pos, owner, state, zone, max, canConfigure, List.of(lines));
    }

    public static void handle(RecorderOpenPacket packet, Supplier<NetworkEvent.Context> context) {
        context.get().setPacketHandled(true);
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> dev.oneforallsurvival.police.recorder.client.RecorderScreen.open(packet));
    }
}
