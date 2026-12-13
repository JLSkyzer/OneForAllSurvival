package dev.oneforallsurvival.farm.granary;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

/**
 * Serveur vers client : ce que les onglets du grenier montrent (une page du registre, les rôles, les nommés, les
 * offres de la ville et ce que ce joueur peut régler). Envoyée au seul joueur qui a le grenier ouvert.
 */
public record GranaryDataPacket(BlockPos pos, int page, int pages, List<Line> lines, List<RoleRow> roles,
        List<Named> named, boolean canSetRoles, boolean canName, boolean canPrice, List<OfferRow> offers) {

    public static final int LINES_PER_PAGE = 9;

    public record Line(long epochMillis, long day, String name, boolean automatic, boolean withdraw, String item,
            int count) {}

    public record RoleRow(String id, String label, boolean allowed) {}

    public record Named(UUID id, String name) {}

    public record OfferRow(String item, long price, int remaining) {}

    public GranaryDataPacket {
        lines = List.copyOf(lines);
        roles = List.copyOf(roles);
        named = List.copyOf(named);
        offers = List.copyOf(offers);
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeBlockPos(pos);
        buf.writeVarInt(page);
        buf.writeVarInt(pages);
        buf.writeCollection(lines, (b, l) -> {
            b.writeLong(l.epochMillis());
            b.writeVarLong(l.day());
            b.writeUtf(l.name(), 64);
            b.writeBoolean(l.automatic());
            b.writeBoolean(l.withdraw());
            b.writeUtf(l.item(), 256);
            b.writeVarInt(l.count());
        });
        buf.writeCollection(roles, (b, r) -> {
            b.writeUtf(r.id(), 64);
            b.writeUtf(r.label().length() > 128 ? r.label().substring(0, 128) : r.label(), 128);
            b.writeBoolean(r.allowed());
        });
        buf.writeCollection(named, (b, n) -> {
            b.writeUUID(n.id());
            b.writeUtf(n.name(), 64);
        });
        buf.writeBoolean(canSetRoles);
        buf.writeBoolean(canName);
        buf.writeBoolean(canPrice);
        buf.writeCollection(offers, (b, o) -> {
            b.writeUtf(o.item(), 256);
            b.writeVarLong(o.price());
            b.writeVarInt(o.remaining());
        });
    }

    public static GranaryDataPacket decode(FriendlyByteBuf buf) {
        BlockPos pos = buf.readBlockPos();
        int page = buf.readVarInt();
        int pages = buf.readVarInt();
        List<Line> lines = buf.readCollection(ArrayList::new, b -> new Line(b.readLong(), b.readVarLong(), b.readUtf(64),
                b.readBoolean(), b.readBoolean(), b.readUtf(256), b.readVarInt()));
        List<RoleRow> roles = buf.readCollection(ArrayList::new,
                b -> new RoleRow(b.readUtf(64), b.readUtf(128), b.readBoolean()));
        List<Named> named = buf.readCollection(ArrayList::new, b -> new Named(b.readUUID(), b.readUtf(64)));
        boolean canSetRoles = buf.readBoolean();
        boolean canName = buf.readBoolean();
        boolean canPrice = buf.readBoolean();
        List<OfferRow> offers = buf.readCollection(ArrayList::new,
                b -> new OfferRow(b.readUtf(256), b.readVarLong(), b.readVarInt()));
        return new GranaryDataPacket(pos, page, pages, lines, roles, named, canSetRoles, canName, canPrice, offers);
    }

    public static void handle(GranaryDataPacket packet, Supplier<NetworkEvent.Context> context) {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> dev.oneforallsurvival.farm.granary.client.GranaryClientData.accept(packet));
    }
}
