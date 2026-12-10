package dev.oneforallsurvival.townhall.desk;

import io.netty.handler.codec.DecoderException;
import java.util.function.Supplier;
import javax.annotation.Nullable;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

/**
 * Client vers serveur : un geste du bureau du maire, ou, sans geste ({@code action} nulle), la demande de l'instantané
 * d'un onglet ({@code target} est alors le début d'un nom de joueur, pour les propositions de l'onglet Trésor). Le
 * serveur ne répond qu'à un joueur qui a le bureau ouvert et valide ({@link TownDesk#check}) et revalide tout.
 *
 * @param tab le rang de l'onglet ({@link DeskTab}) dont on veut l'instantané en retour
 * @param page la page de cet onglet
 */
public record TownDeskActionPacket(int tab, int page, @Nullable DeskAction action, String target, long value,
        String text, String reason) {

    public static final int MAX_TARGET = 128;
    public static final int MAX_TEXT = 512;
    public static final int MAX_REASON = 256;

    public TownDeskActionPacket {
        target = TownDeskView.clip(target, MAX_TARGET);
        text = TownDeskView.clip(text, MAX_TEXT);
        reason = TownDeskView.clip(reason, MAX_REASON);
    }

    /** La demande de l'instantané d'un onglet, sans rien changer. */
    public static TownDeskActionPacket ask(DeskTab tab, int page, String query) {
        return new TownDeskActionPacket(tab.ordinal(), page, null, query, 0L, "", "");
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeVarInt(tab);
        buf.writeVarInt(page);
        buf.writeVarInt(action == null ? 0 : action.ordinal() + 1);
        buf.writeUtf(target, MAX_TARGET);
        buf.writeVarLong(value);
        buf.writeUtf(text, MAX_TEXT);
        buf.writeUtf(reason, MAX_REASON);
    }

    public static TownDeskActionPacket decode(FriendlyByteBuf buf) {
        int tab = buf.readVarInt();
        int page = buf.readVarInt();
        int action = buf.readVarInt();
        if (tab < 0 || tab >= DeskTab.values().length || action < 0 || action > DeskAction.values().length) {
            throw new DecoderException("bureau : onglet " + tab + ", geste " + action);
        }
        return new TownDeskActionPacket(tab, page, action == 0 ? null : DeskAction.values()[action - 1],
                buf.readUtf(MAX_TARGET), buf.readVarLong(), buf.readUtf(MAX_TEXT), buf.readUtf(MAX_REASON));
    }

    /** Sur le fil du serveur : un client n'est jamais cru sur parole. */
    public static void handle(TownDeskActionPacket packet, Supplier<NetworkEvent.Context> context) {
        ServerPlayer sender = context.get().getSender();
        if (sender != null) {
            TownDeskViews.answer(sender, packet);
        }
    }
}
