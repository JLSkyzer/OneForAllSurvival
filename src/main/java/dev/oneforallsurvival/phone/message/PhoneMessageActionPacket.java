package dev.oneforallsurvival.phone.message;

import dev.oneforallsurvival.phone.call.PhoneCallActionPacket;
import io.netty.handler.codec.DecoderException;
import java.util.UUID;
import java.util.function.Supplier;
import javax.annotation.Nullable;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

/**
 * Client vers serveur (lot T3, tâche 10) : un geste de l'application Messages depuis l'écran du téléphone ouvert sous le
 * numéro {@link #session}. Rien n'est cru : {@link MessageActions#act} revérifie la session, le téléphone en main, le
 * verrou et le frein, puis {@link MessageService} juge le geste.
 *
 * @param number le numéro du correspondant, en chiffres sans espaces ; vide pour {@link Action#LIST}
 * @param text {@link Action#SEND} : le texte du message ; {@link Action#SEND_PHOTO} : la légende (vide permise) ;
 *     {@link Action#RESEND} : l'identifiant (UUID écrit) du message non distribué ; {@link Action#SEND_CONTACT} : le
 *     numéro du contact, un saut de ligne, son nom ; {@link Action#SEND_LOCATION} : vide (le serveur lit la position de
 *     l'expéditeur, jamais une position venue du client) ; sinon vide
 * @param photo {@link Action#SEND_PHOTO} seulement (lot T4, tâche 7) : l'identifiant de la photo de la galerie à envoyer ;
 *     nul pour tout autre geste (un identifiant porté par un autre geste est jeté à la construction)
 */
public record PhoneMessageActionPacket(int session, Action action, String number, String text, @Nullable UUID photo) {

    /** Borne d'un numéro, à la construction (coupé) et à la lecture (refusé au-delà). */
    public static final int MAX_NUMBER = PhoneCallActionPacket.MAX_TEXT;
    /** Borne d'un texte : celle d'un message ({@link MessageRules#MAX_TEXT}), qui couvre aussi un identifiant. */
    public static final int MAX_TEXT = MessageRules.MAX_TEXT;

    /**
     * Les gestes : écrire, renvoyer un message non distribué, ouvrir une conversation (la marque lue), la supprimer,
     * signaler qu'on écrit, demander la liste, envoyer une photo de la galerie (lot T4, tâche 7).
     */
    public enum Action { SEND, RESEND, OPEN, DELETE, TYPING, LIST, SEND_PHOTO, SEND_LOCATION, SEND_CONTACT }

    /** Un geste sans photo (tout ce qui précède le lot T4). */
    public PhoneMessageActionPacket(int session, Action action, String number, String text) {
        this(session, action, number, text, null);
    }

    public PhoneMessageActionPacket {
        if (action == null) {
            throw new IllegalArgumentException("action");
        }
        number = bound(number, MAX_NUMBER);
        text = bound(text, MAX_TEXT);
        if (action != Action.SEND_PHOTO) {
            photo = null;
        }
    }

    /** {@code text} coupé à {@code max} unités UTF-16, sans couper un caractère en deux ; nul se lit vide. */
    static String bound(String text, int max) {
        if (text == null) {
            return "";
        }
        if (text.length() <= max) {
            return text;
        }
        int cut = max;
        if (Character.isHighSurrogate(text.charAt(cut - 1))) {
            cut--;
        }
        return text.substring(0, cut);
    }

    /**
     * Ni numéro, ni texte, ni identifiant de photo dans un journal : seules la session, le geste, la taille du texte et
     * la présence d'une photo restent.
     */
    @Override
    public String toString() {
        return "PhoneMessageActionPacket[session=" + session + ", action=" + action + ", number=***, text=***("
                + text.length() + ")" + (photo != null ? ", photo=***" : "") + "]";
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeVarInt(session);
        buf.writeByte(action.ordinal());
        buf.writeUtf(number, MAX_NUMBER);
        buf.writeUtf(text, MAX_TEXT);
        buf.writeBoolean(photo != null);
        if (photo != null) {
            buf.writeUUID(photo);
        }
    }

    public static PhoneMessageActionPacket decode(FriendlyByteBuf buf) {
        int session = buf.readVarInt();
        int ordinal = buf.readUnsignedByte();
        if (ordinal >= Action.values().length) {
            throw new DecoderException("geste de messagerie inconnu : " + ordinal);
        }
        String number = buf.readUtf(MAX_NUMBER);
        String text = buf.readUtf(MAX_TEXT);
        UUID photo = buf.readBoolean() ? buf.readUUID() : null;
        return new PhoneMessageActionPacket(session, Action.values()[ordinal], number, text, photo);
    }

    /** Sur le fil du serveur (consommateur du fil principal). */
    public static void handle(PhoneMessageActionPacket packet, Supplier<NetworkEvent.Context> context) {
        ServerPlayer sender = context.get().getSender();
        if (sender != null) {
            MessageActions.act(sender, packet);
        }
    }
}
