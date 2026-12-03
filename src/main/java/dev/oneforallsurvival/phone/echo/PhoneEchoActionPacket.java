package dev.oneforallsurvival.phone.echo;

import dev.oneforallsurvival.phone.social.PacketBounds;
import java.util.UUID;
import java.util.function.Supplier;
import javax.annotation.Nullable;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

/**
 * Client vers serveur (lot T5, tâche 8) : un geste de l'application Écho depuis l'écran du téléphone ouvert sous le
 * numéro {@link #session}. Rien n'est cru : {@link EchoActions#act} revérifie la session, le téléphone en main, le
 * verrou, le frein et le réseau, puis {@link EchoService} juge le geste. Un geste ne garde que les champs qu'il emploie
 * (le reste est jeté à la construction).
 *
 * @param feed {@link Action#PAGE} : le fil demandé
 * @param target {@link Action#PAGE} : la publication après laquelle reprendre (nul : depuis la plus récente) ;
 *     {@link Action#LIKE}, {@link Action#UNLIKE}, {@link Action#DELETE} : la publication visée
 * @param text {@link Action#POST} : le texte
 * @param photo {@link Action#POST} : la photo de la galerie, ou nul
 * @param official {@link Action#POST} : publier au nom de la Mairie
 */
public record PhoneEchoActionPacket(int session, Action action, EchoService.Feed feed, @Nullable UUID target,
        String text, @Nullable UUID photo, boolean official) {

    /**
     * Borne d'un texte, à la construction (coupé) et à la lecture (refusé au-delà). Au-dessus de la borne grossière du
     * service ({@code echoMaxText} au plus 1 000, fois quatre plus 64) : un texte coupé ici reste refusé là-bas, jamais
     * publié tronqué.
     */
    public static final int MAX_TEXT = 4_096;

    public enum Action { PAGE, POST, LIKE, UNLIKE, DELETE }

    public PhoneEchoActionPacket {
        if (action == null) {
            throw new IllegalArgumentException("action");
        }
        session = Math.max(0, session);
        feed = action == Action.PAGE && feed != null ? feed : EchoService.Feed.ALL;
        boolean posts = action == Action.POST;
        target = posts ? null : target;
        text = posts ? PacketBounds.cut(text, MAX_TEXT) : "";
        photo = posts ? photo : null;
        official = posts && official;
    }

    public static PhoneEchoActionPacket page(int session, EchoService.Feed feed, @Nullable UUID before) {
        return new PhoneEchoActionPacket(session, Action.PAGE, feed, before, "", null, false);
    }

    public static PhoneEchoActionPacket post(int session, String text, @Nullable UUID photo, boolean official) {
        return new PhoneEchoActionPacket(session, Action.POST, null, null, text, photo, official);
    }

    public static PhoneEchoActionPacket like(int session, UUID post) {
        return new PhoneEchoActionPacket(session, Action.LIKE, null, post, "", null, false);
    }

    public static PhoneEchoActionPacket unlike(int session, UUID post) {
        return new PhoneEchoActionPacket(session, Action.UNLIKE, null, post, "", null, false);
    }

    public static PhoneEchoActionPacket delete(int session, UUID post) {
        return new PhoneEchoActionPacket(session, Action.DELETE, null, post, "", null, false);
    }

    /** Ni texte ni identifiant dans un journal. */
    @Override
    public String toString() {
        return "PhoneEchoActionPacket[session=" + session + ", action=" + action + ", feed=" + feed + ", text=***("
                + text.length() + ")" + (photo != null ? ", photo=***" : "") + "]";
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeVarInt(session);
        buf.writeByte(action.ordinal());
        buf.writeByte(feed.ordinal());
        PacketBounds.writeId(buf, target);
        buf.writeUtf(text, MAX_TEXT);
        PacketBounds.writeId(buf, photo);
        buf.writeBoolean(official);
    }

    public static PhoneEchoActionPacket decode(FriendlyByteBuf buf) {
        int session = buf.readVarInt();
        Action action = PacketBounds.pick(Action.values(), buf.readUnsignedByte(), "geste d'Écho");
        EchoService.Feed feed = PacketBounds.pick(EchoService.Feed.values(), buf.readUnsignedByte(), "fil");
        UUID target = PacketBounds.readId(buf);
        String text = buf.readUtf(MAX_TEXT);
        UUID photo = PacketBounds.readId(buf);
        return new PhoneEchoActionPacket(session, action, feed, target, text, photo, buf.readBoolean());
    }

    /** Sur le fil du serveur (consommateur du fil principal). */
    public static void handle(PhoneEchoActionPacket packet, Supplier<NetworkEvent.Context> context) {
        ServerPlayer sender = context.get().getSender();
        if (sender != null) {
            EchoActions.act(sender, packet);
        }
    }
}
