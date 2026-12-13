package dev.oneforallsurvival.farm.granary;

import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

/**
 * Client vers serveur : un geste aux onglets du grenier ouvert. Tout est revérifié côté serveur
 * ({@link GranaryService}) : menu ouvert, bloc présent, distance et droits.
 */
public record GranaryActionPacket(Action action, String text, long value, int count) {

    public enum Action {
        /** Une page du registre ({@code count}), avec le reste des onglets. */
        DATA,
        /** Autoriser ({@code value} 1) ou retirer (0) le rôle {@code text}. */
        ROLE,
        /** Nommer le joueur {@code text}. */
        NAME,
        /** Retirer le joueur nommé d'identifiant {@code text}. */
        UNNAME,
        /** Recopier le registre sur un relevé (une feuille de papier). */
        STATEMENT,
        /** La ville achète l'objet tenu en main, {@code value} cuivres l'unité, {@code count} unités. */
        OFFER,
        /** La ville n'achète plus {@code text}. */
        REMOVE_OFFER
    }

    public static final int MAX_TEXT = 64;

    public void encode(FriendlyByteBuf buf) {
        buf.writeEnum(action);
        buf.writeUtf(text, MAX_TEXT);
        buf.writeVarLong(value);
        buf.writeVarInt(count);
    }

    public static GranaryActionPacket decode(FriendlyByteBuf buf) {
        return new GranaryActionPacket(buf.readEnum(Action.class), buf.readUtf(MAX_TEXT), buf.readVarLong(),
                buf.readVarInt());
    }

    public static void handle(GranaryActionPacket packet, Supplier<NetworkEvent.Context> context) {
        ServerPlayer player = context.get().getSender();
        if (player != null) {
            GranaryService.handle(player, packet);
        }
    }
}
