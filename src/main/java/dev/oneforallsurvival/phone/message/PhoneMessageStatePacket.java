package dev.oneforallsurvival.phone.message;

import dev.oneforallsurvival.phone.call.ContactRules;
import io.netty.handler.codec.DecoderException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;
import javax.annotation.Nullable;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

/**
 * Serveur vers client (lot T3, tâche 10) : ce que la messagerie d'un porteur montre, envoyé écran fermé compris
 * ({@link MessageUpdates}). Ni jeton, ni identifiant de carte, ni joueur : des numéros de correspondants, le nom que leur
 * donne le carnet de <b>ce</b> porteur (vide s'ils n'y sont pas) et les messages de ses conversations. Tout est borné dès
 * la construction (jamais un envoi que la lecture refuse).
 *
 * <ul>
 *   <li>{@link Kind#LIST} : {@link #chats} : les conversations, la plus récente d'abord ;
 *   <li>{@link Kind#THREAD} : {@link #number}, {@link #name}, {@link #lines} : la conversation ouverte, du plus ancien au
 *       plus récent ;
 *   <li>{@link Kind#OUTCOME} : l'issue d'un envoi ({@link #outcome}, {@link #message} : le texte du serveur) ;
 *   <li>{@link Kind#TYPING} : {@link #number}, {@link #name} : ce correspondant est en train d'écrire.
 * </ul>
 */
public record PhoneMessageStatePacket(Kind kind, String number, String name, List<Chat> chats, List<Line> lines,
        MessageService.Outcome outcome, Component message) {

    public static final int MAX_NUMBER = PhoneMessageActionPacket.MAX_NUMBER;
    /** Borne du nom d'un correspondant (celle d'un contact). */
    public static final int MAX_NAME = ContactRules.MAX_NAME;
    /** Borne de l'aperçu du dernier message d'une conversation (le fil entier est dans {@link Kind#THREAD}). */
    public static final int MAX_PREVIEW = 80;
    public static final int MAX_CHATS = MessageRules.MAX_CONVERSATIONS;
    public static final int MAX_LINES = MessageRules.MAX_MESSAGES;

    public enum Kind { LIST, THREAD, OUTCOME, TYPING }

    /**
     * Une conversation de la liste.
     *
     * @param preview le début du dernier message
     * @param out le dernier message est de ce porteur
     * @param undelivered le dernier message est non distribué
     * @param unread les messages reçus non lus
     * @param photo le dernier message porte une photo (l'aperçu dit « Photo », éventuellement suivi de la légende)
     * @param extraKind le dernier message porte une position, un vocal ou un contact (l'aperçu le dit) ; nul sinon
     */
    public record Chat(String number, String name, String preview, long atMillis, boolean out, boolean undelivered,
            int unread, boolean photo, @Nullable Extra.Kind extraKind) {

        /** Une conversation dont le dernier message est une photo ou du texte. */
        public Chat(String number, String name, String preview, long atMillis, boolean out, boolean undelivered,
                int unread, boolean photo) {
            this(number, name, preview, atMillis, out, undelivered, unread, photo, null);
        }

        /** Une conversation dont le dernier message n'a pas de photo. */
        public Chat(String number, String name, String preview, long atMillis, boolean out, boolean undelivered,
                int unread) {
            this(number, name, preview, atMillis, out, undelivered, unread, false);
        }

        public Chat {
            number = PhoneMessageActionPacket.bound(number, MAX_NUMBER);
            name = PhoneMessageActionPacket.bound(name, MAX_NAME);
            preview = PhoneMessageActionPacket.bound(preview, MAX_PREVIEW);
            atMillis = Math.max(0L, atMillis);
            unread = Math.max(0, Math.min(unread, MAX_LINES));
        }
    }

    /**
     * Un message du fil ouvert.
     *
     * @param photo l'identifiant de la photo jointe (lot T4, tâche 7), nul sans photo ; l'image se demande à part
     * @param photoGone la photo n'existe plus (retirée par l'équipe) : la bulle dit « Photo retirée »
     * @param extra une position, un vocal ou un contact (bouton « + »), nul sinon
     * @param extraGone le vocal n'existe plus (fichier balayé ou perdu) : la bulle dit « Vocal introuvable »
     */
    public record Line(UUID id, boolean out, String text, long atMillis, boolean undelivered, @Nullable UUID photo,
            boolean photoGone, @Nullable Extra extra, boolean extraGone) {

        /** Un message avec ou sans photo, sans extra. */
        public Line(UUID id, boolean out, String text, long atMillis, boolean undelivered, @Nullable UUID photo,
                boolean photoGone) {
            this(id, out, text, atMillis, undelivered, photo, photoGone, null, false);
        }

        /** Un message sans photo. */
        public Line(UUID id, boolean out, String text, long atMillis, boolean undelivered) {
            this(id, out, text, atMillis, undelivered, null, false);
        }

        public Line {
            photoGone = photo != null && photoGone;
            extraGone = extra != null && extra.kind() == Extra.Kind.VOICE && extraGone;
            text = PhoneMessageActionPacket.bound(text, MessageRules.MAX_TEXT);
            atMillis = Math.max(0L, atMillis);
        }
    }

    public PhoneMessageStatePacket {
        if (kind == null || outcome == null) {
            throw new IllegalArgumentException("kind");
        }
        number = PhoneMessageActionPacket.bound(number, MAX_NUMBER);
        name = PhoneMessageActionPacket.bound(name, MAX_NAME);
        chats = chats == null ? List.of() : List.copyOf(chats.subList(0, Math.min(chats.size(), MAX_CHATS)));
        // Un fil trop long perd ses messages les plus anciens, jamais les plus récents.
        lines = lines == null ? List.of()
                : List.copyOf(lines.subList(Math.max(0, lines.size() - MAX_LINES), lines.size()));
        message = message == null ? Component.empty() : message;
    }

    public static PhoneMessageStatePacket list(List<Chat> chats) {
        return new PhoneMessageStatePacket(Kind.LIST, "", "", chats, List.of(), MessageService.Outcome.DELIVERED,
                Component.empty());
    }

    public static PhoneMessageStatePacket thread(String number, String name, List<Line> lines) {
        return new PhoneMessageStatePacket(Kind.THREAD, number, name, List.of(), lines,
                MessageService.Outcome.DELIVERED, Component.empty());
    }

    public static PhoneMessageStatePacket outcome(String number, MessageService.Send send) {
        return new PhoneMessageStatePacket(Kind.OUTCOME, number, "", List.of(), List.of(), send.outcome(),
                send.message());
    }

    public static PhoneMessageStatePacket typing(String number, String name) {
        return new PhoneMessageStatePacket(Kind.TYPING, number, name, List.of(), List.of(),
                MessageService.Outcome.DELIVERED, Component.empty());
    }

    /** Sans numéro, nom ni texte : que des tailles. */
    @Override
    public String toString() {
        return "PhoneMessageStatePacket[kind=" + kind + ", number=***, name=***, chats=" + chats.size() + ", lines="
                + lines.size() + ", outcome=" + outcome + ", message="
                + (message.getContents() instanceof TranslatableContents t ? t.getKey() : "…") + "]";
    }

    // ---------------------------------------------------------------------------------------------
    // Réseau
    // ---------------------------------------------------------------------------------------------

    public void encode(FriendlyByteBuf buf) {
        buf.writeByte(kind.ordinal());
        switch (kind) {
            case LIST -> {
                buf.writeVarInt(chats.size());
                for (Chat c : chats) {
                    buf.writeUtf(c.number(), MAX_NUMBER);
                    buf.writeUtf(c.name(), MAX_NAME);
                    buf.writeUtf(c.preview(), MAX_PREVIEW);
                    buf.writeLong(c.atMillis());
                    buf.writeBoolean(c.out());
                    buf.writeBoolean(c.undelivered());
                    buf.writeVarInt(c.unread());
                    buf.writeBoolean(c.photo());
                    buf.writeByte(c.extraKind() == null ? 0 : c.extraKind().ordinal() + 1);
                }
            }
            case THREAD -> {
                buf.writeUtf(number, MAX_NUMBER);
                buf.writeUtf(name, MAX_NAME);
                buf.writeVarInt(lines.size());
                for (Line l : lines) {
                    buf.writeUUID(l.id());
                    buf.writeBoolean(l.out());
                    buf.writeUtf(l.text(), MessageRules.MAX_TEXT);
                    buf.writeLong(l.atMillis());
                    buf.writeBoolean(l.undelivered());
                    buf.writeBoolean(l.photo() != null);
                    if (l.photo() != null) {
                        buf.writeUUID(l.photo());
                        buf.writeBoolean(l.photoGone());
                    }
                    buf.writeBoolean(l.extra() != null);
                    if (l.extra() != null) {
                        writeExtra(buf, l.extra());
                        if (l.extra().kind() == Extra.Kind.VOICE) {
                            buf.writeBoolean(l.extraGone());
                        }
                    }
                }
            }
            case OUTCOME -> {
                buf.writeUtf(number, MAX_NUMBER);
                buf.writeByte(outcome.ordinal());
                boolean has = !message.equals(Component.empty());
                buf.writeBoolean(has);
                if (has) {
                    buf.writeComponent(message);
                }
            }
            case TYPING -> {
                buf.writeUtf(number, MAX_NUMBER);
                buf.writeUtf(name, MAX_NAME);
            }
        }
    }

    public static PhoneMessageStatePacket decode(FriendlyByteBuf buf) {
        Kind kind = pick(Kind.values(), buf.readUnsignedByte(), "genre");
        switch (kind) {
            case LIST -> {
                int n = size(buf.readVarInt(), MAX_CHATS, "conversations");
                List<Chat> chats = new ArrayList<>(n);
                for (int i = 0; i < n; i++) {
                    chats.add(new Chat(buf.readUtf(MAX_NUMBER), buf.readUtf(MAX_NAME), buf.readUtf(MAX_PREVIEW),
                            buf.readLong(), buf.readBoolean(), buf.readBoolean(), buf.readVarInt(),
                            buf.readBoolean(), extraKindOf(buf.readUnsignedByte())));
                }
                return list(chats);
            }
            case THREAD -> {
                String number = buf.readUtf(MAX_NUMBER);
                String name = buf.readUtf(MAX_NAME);
                int n = size(buf.readVarInt(), MAX_LINES, "messages");
                List<Line> lines = new ArrayList<>(n);
                for (int i = 0; i < n; i++) {
                    UUID id = buf.readUUID();
                    boolean out = buf.readBoolean();
                    String text = buf.readUtf(MessageRules.MAX_TEXT);
                    long at = buf.readLong();
                    boolean undelivered = buf.readBoolean();
                    UUID photo = buf.readBoolean() ? buf.readUUID() : null;
                    boolean photoGone = photo != null && buf.readBoolean();
                    Extra extra = buf.readBoolean() ? readExtra(buf) : null;
                    boolean extraGone = extra != null && extra.kind() == Extra.Kind.VOICE && buf.readBoolean();
                    lines.add(new Line(id, out, text, at, undelivered, photo, photoGone, extra, extraGone));
                }
                return thread(number, name, lines);
            }
            case OUTCOME -> {
                String number = buf.readUtf(MAX_NUMBER);
                MessageService.Outcome outcome = pick(MessageService.Outcome.values(), buf.readUnsignedByte(),
                        "issue");
                Component message = buf.readBoolean() ? buf.readComponent() : Component.empty();
                return new PhoneMessageStatePacket(Kind.OUTCOME, number, "", List.of(), List.of(), outcome, message);
            }
            default -> {
                return typing(buf.readUtf(MAX_NUMBER), buf.readUtf(MAX_NAME));
            }
        }
    }

    private static Extra.Kind extraKindOf(int code) {
        if (code == 0) {
            return null;
        }
        return pick(Extra.Kind.values(), code - 1, "genre d'extra");
    }

    private static void writeExtra(FriendlyByteBuf buf, Extra e) {
        buf.writeByte(e.kind().ordinal());
        switch (e.kind()) {
            case LOCATION -> {
                buf.writeInt(e.x());
                buf.writeInt(e.z());
                buf.writeUtf(e.label(), Extra.MAX_DIMENSION);
            }
            case VOICE -> {
                buf.writeUUID(e.ref());
                buf.writeVarInt(e.n());
            }
            case CONTACT -> {
                buf.writeUtf(e.label(), MAX_NAME);
                buf.writeUtf(e.value(), MAX_NUMBER);
            }
        }
    }

    private static Extra readExtra(FriendlyByteBuf buf) {
        Extra.Kind kind = pick(Extra.Kind.values(), buf.readUnsignedByte(), "genre d'extra");
        return switch (kind) {
            case LOCATION -> {
                int x = buf.readInt();
                int z = buf.readInt();
                yield Extra.location(buf.readUtf(Extra.MAX_DIMENSION), x, z);
            }
            case VOICE -> Extra.voice(buf.readUUID(), buf.readVarInt());
            case CONTACT -> Extra.contact(buf.readUtf(MAX_NAME), buf.readUtf(MAX_NUMBER));
        };
    }

    private static int size(int n, int max, String what) {
        if (n < 0 || n > max) {
            throw new DecoderException(what + " : " + n + " (au plus " + max + ")");
        }
        return n;
    }

    private static <E> E pick(E[] values, int ordinal, String what) {
        if (ordinal < 0 || ordinal >= values.length) {
            throw new DecoderException(what + " inconnu : " + ordinal);
        }
        return values[ordinal];
    }

    /** Côté client, sur son fil principal : gardé, et passé à l'écran du téléphone s'il est ouvert. */
    public static void handle(PhoneMessageStatePacket packet, Supplier<NetworkEvent.Context> context) {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> dev.oneforallsurvival.phone.client.PhoneClient.acceptMessage(packet));
    }
}
