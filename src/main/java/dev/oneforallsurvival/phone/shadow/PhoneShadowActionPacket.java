package dev.oneforallsurvival.phone.shadow;

import dev.oneforallsurvival.phone.social.PacketBounds;
import java.util.UUID;
import java.util.function.Supplier;
import javax.annotation.Nullable;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

/**
 * Client vers serveur (lot T5, tâche 8) : un geste de l'application Ombre depuis l'écran du téléphone ouvert sous le
 * numéro {@link #session}. Rien n'est cru : {@link ShadowActions#act} revérifie tout. Un geste ne garde que les champs
 * qu'il emploie.
 *
 * @param channel le nom du canal ({@link Action#JOIN}, {@link Action#LEAVE}, {@link Action#OPEN}, {@link Action#SEND}) ;
 *     {@link Action#OPEN} sans nom : l'accueil
 * @param text {@link Action#PSEUDO} : le pseudo voulu ; {@link Action#SEND} : le message
 * @param before {@link Action#OPEN} : les messages qui précèdent celui-ci (nul : les plus récents)
 */
public record PhoneShadowActionPacket(int session, Action action, String channel, String text, @Nullable UUID before) {

    /** Borne d'un nom de canal : au-dessus de la borne grossière de {@link ShadowRules#channel} (192). */
    public static final int MAX_CHANNEL = 256;
    /**
     * Borne d'un texte : au-dessus de la borne grossière du service ({@code shadowMaxText} au plus 1 000, fois quatre
     * plus 64) : un texte coupé ici reste refusé là-bas, jamais envoyé tronqué.
     */
    public static final int MAX_TEXT = 4_096;

    public enum Action { PSEUDO, JOIN, LEAVE, OPEN, SEND }

    public PhoneShadowActionPacket {
        if (action == null) {
            throw new IllegalArgumentException("action");
        }
        session = Math.max(0, session);
        channel = action == Action.PSEUDO ? "" : PacketBounds.cut(channel, MAX_CHANNEL);
        text = action == Action.PSEUDO || action == Action.SEND ? PacketBounds.cut(text, MAX_TEXT) : "";
        before = action == Action.OPEN ? before : null;
    }

    public static PhoneShadowActionPacket pseudo(int session, String pseudo) {
        return new PhoneShadowActionPacket(session, Action.PSEUDO, "", pseudo, null);
    }

    public static PhoneShadowActionPacket join(int session, String channel) {
        return new PhoneShadowActionPacket(session, Action.JOIN, channel, "", null);
    }

    public static PhoneShadowActionPacket leave(int session, String channel) {
        return new PhoneShadowActionPacket(session, Action.LEAVE, channel, "", null);
    }

    public static PhoneShadowActionPacket home(int session) {
        return new PhoneShadowActionPacket(session, Action.OPEN, "", "", null);
    }

    public static PhoneShadowActionPacket open(int session, String channel, @Nullable UUID before) {
        return new PhoneShadowActionPacket(session, Action.OPEN, channel, "", before);
    }

    public static PhoneShadowActionPacket send(int session, String channel, String text) {
        return new PhoneShadowActionPacket(session, Action.SEND, channel, text, null);
    }

    /** Ni nom de canal, ni pseudo, ni texte, ni identifiant dans un journal. */
    @Override
    public String toString() {
        return "PhoneShadowActionPacket[session=" + session + ", action=" + action + ", canal=***(" + channel.length()
                + "), texte=***(" + text.length() + ")]";
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeVarInt(session);
        buf.writeByte(action.ordinal());
        buf.writeUtf(channel, MAX_CHANNEL);
        buf.writeUtf(text, MAX_TEXT);
        PacketBounds.writeId(buf, before);
    }

    public static PhoneShadowActionPacket decode(FriendlyByteBuf buf) {
        int session = buf.readVarInt();
        Action action = PacketBounds.pick(Action.values(), buf.readUnsignedByte(), "geste d'Ombre");
        return new PhoneShadowActionPacket(session, action, buf.readUtf(MAX_CHANNEL), buf.readUtf(MAX_TEXT),
                PacketBounds.readId(buf));
    }

    /** Sur le fil du serveur (consommateur du fil principal). */
    public static void handle(PhoneShadowActionPacket packet, Supplier<NetworkEvent.Context> context) {
        ServerPlayer sender = context.get().getSender();
        if (sender != null) {
            ShadowActions.act(sender, packet);
        }
    }
}
