package dev.oneforallsurvival.townhall.app;

import dev.oneforallsurvival.townhall.desk.TownDeskActionPacket;
import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

/**
 * Client vers serveur (lot Maire M4) : un onglet ou un geste de l'appli Mairie, avec le numéro de la session du
 * téléphone. Le reste est le paquet du bureau, bornes comprises ({@link TownDeskActionPacket}) : mêmes onglets, mêmes
 * gestes. Le serveur ne croit rien et revalide tout ({@link TownAppService}).
 */
public record PhoneTownActionPacket(int session, TownDeskActionPacket desk) {

    public void encode(FriendlyByteBuf buf) {
        buf.writeVarInt(session);
        desk.encode(buf);
    }

    public static PhoneTownActionPacket decode(FriendlyByteBuf buf) {
        return new PhoneTownActionPacket(buf.readVarInt(), TownDeskActionPacket.decode(buf));
    }

    /** Ni motif, ni texte, ni nom. */
    @Override
    public String toString() {
        return "PhoneTownActionPacket[onglet " + desk.tab() + ", geste " + desk.action() + "]";
    }

    /** Sur le fil du serveur. */
    public static void handle(PhoneTownActionPacket packet, Supplier<NetworkEvent.Context> context) {
        ServerPlayer sender = context.get().getSender();
        if (sender != null) {
            TownAppService.answer(sender, packet);
        }
    }
}
