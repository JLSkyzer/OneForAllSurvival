package dev.oneforallsurvival.townhall.desk;

import io.netty.handler.codec.DecoderException;
import java.util.function.Supplier;
import javax.annotation.Nullable;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

/**
 * Serveur vers client : l'instantané d'un onglet du bureau.
 *
 * @param page la page montrée, bornée à {@code pages}
 * @param pages le nombre de pages (au moins une)
 * @param last l'issue du geste qui a précédé, nulle pour une simple demande
 */
public record TownDeskStatePacket(DeskTab tab, int page, int pages, @Nullable TownDesk.Result last, TownDeskView view) {

    public void encode(FriendlyByteBuf buf) {
        buf.writeEnum(tab);
        buf.writeVarInt(page);
        buf.writeVarInt(pages);
        buf.writeVarInt(last == null ? 0 : last.ordinal() + 1);
        view.write(buf);
    }

    public static TownDeskStatePacket decode(FriendlyByteBuf buf) {
        DeskTab tab = buf.readEnum(DeskTab.class);
        int page = buf.readVarInt();
        int pages = buf.readVarInt();
        int last = buf.readVarInt();
        if (last < 0 || last > TownDesk.Result.values().length) {
            throw new DecoderException("bureau : issue " + last);
        }
        return new TownDeskStatePacket(tab, page, pages, last == 0 ? null : TownDesk.Result.values()[last - 1],
                TownDeskView.read(tab, buf));
    }

    public static void handle(TownDeskStatePacket packet, Supplier<NetworkEvent.Context> context) {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> dev.oneforallsurvival.townhall.client.TownHallScreen.accept(packet));
    }
}
