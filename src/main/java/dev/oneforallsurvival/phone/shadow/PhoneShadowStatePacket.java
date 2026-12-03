package dev.oneforallsurvival.phone.shadow;

import dev.oneforallsurvival.phone.shadow.PhoneShadowActionPacket.Action;
import dev.oneforallsurvival.phone.social.PacketBounds;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;
import javax.annotation.Nullable;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

/**
 * Serveur vers client (lot T5, tâche 8) : ce que le serveur dit d'Ombre à un lecteur. <b>Aucun paquet ne porte
 * d'UUID de joueur, de nom Minecraft ni de {@code phone_id} d'un auteur</b> : des pseudos, des textes, des heures à la
 * minute, des noms de canaux que le lecteur a rejoints et des identifiants de messages (tirés au hasard). Pas
 * d'indicateur « écrit… », pas de nombre de membres. « Pseudo déjà pris » et « nom d'un joueur » s'envoient avec la même
 * issue ({@link Issue#UNAVAILABLE}). Tout est borné dès la construction ; aucun pseudo, nom de canal, texte ni
 * identifiant n'entre dans un {@code toString}.
 */
public record PhoneShadowStatePacket(Body body) {

    /** Borne d'un pseudo. */
    public static final int MAX_PSEUDO = 32;
    /** Borne d'un nom de canal affiché. */
    public static final int MAX_NAME = 64;
    /** Borne d'une clé de canal (le nom en minuscules, qui peut s'allonger). */
    public static final int MAX_KEY = 128;
    /** Borne d'un texte : le plus haut réglage de {@code shadowMaxText}. */
    public static final int MAX_TEXT = 1_000;
    /** Canaux d'un accueil au plus : le plus haut réglage de {@code shadowChannelsPerPhone}. */
    public static final int MAX_CHANNELS = 500;

    public enum Kind { HOME, CHANNEL, OUTCOME, NEW, REMOVED, CLOSED }

    public enum Issue {
        OK, UNAVAILABLE, INVALID, ALREADY_SET, SERVER_FULL, TOO_FAST, TOO_MANY, EMPTY, TOO_LONG, NOT_MEMBER,
        NO_NETWORK, NO_PSEUDO, NO_SESSION, LOCKED, NO_BATTERY, BANNED
    }

    public static Issue issue(ShadowService.Pseudo outcome) {
        return switch (outcome) {
            case OK -> Issue.OK;
            case TAKEN, PLAYER_NAME -> Issue.UNAVAILABLE;
            case INVALID -> Issue.INVALID;
            case ALREADY_SET -> Issue.ALREADY_SET;
            case SERVER_FULL -> Issue.SERVER_FULL;
            case TOO_FAST -> Issue.TOO_FAST;
            case NO_SESSION -> Issue.NO_SESSION;
            case LOCKED -> Issue.LOCKED;
            case NO_BATTERY -> Issue.NO_BATTERY;
            case BANNED -> Issue.BANNED;
        };
    }

    public static Issue issue(ShadowService.Join outcome) {
        return switch (outcome) {
            case JOINED -> Issue.OK;
            case INVALID -> Issue.INVALID;
            case TOO_FAST -> Issue.TOO_FAST;
            case TOO_MANY -> Issue.TOO_MANY;
            case SERVER_FULL -> Issue.SERVER_FULL;
            case NO_NETWORK -> Issue.NO_NETWORK;
            case NO_PSEUDO -> Issue.NO_PSEUDO;
            case NO_SESSION -> Issue.NO_SESSION;
            case LOCKED -> Issue.LOCKED;
            case NO_BATTERY -> Issue.NO_BATTERY;
            case BANNED -> Issue.BANNED;
        };
    }

    public static Issue issue(ShadowService.SendOutcome outcome) {
        return switch (outcome) {
            case SENT -> Issue.OK;
            case EMPTY -> Issue.EMPTY;
            case TOO_LONG -> Issue.TOO_LONG;
            case TOO_FAST -> Issue.TOO_FAST;
            case NO_NETWORK -> Issue.NO_NETWORK;
            case NO_PSEUDO -> Issue.NO_PSEUDO;
            case NOT_MEMBER -> Issue.NOT_MEMBER;
            case NO_SESSION -> Issue.NO_SESSION;
            case LOCKED -> Issue.LOCKED;
            case NO_BATTERY -> Issue.NO_BATTERY;
            case BANNED -> Issue.BANNED;
        };
    }

    public static Issue issue(ShadowService.Status status) {
        return switch (status) {
            case OK -> Issue.OK;
            case NOT_MEMBER -> Issue.NOT_MEMBER;
            case NO_NETWORK -> Issue.NO_NETWORK;
            case NO_PSEUDO -> Issue.NO_PSEUDO;
            case NO_SESSION -> Issue.NO_SESSION;
            case LOCKED -> Issue.LOCKED;
            case NO_BATTERY -> Issue.NO_BATTERY;
        };
    }

    /** Un canal rejoint, vu à l'accueil ; {@code fresh} : un message y est arrivé depuis la dernière ouverture. */
    public record Entry(String name, String key, boolean fresh) {

        public Entry {
            name = PacketBounds.cut(name, MAX_NAME);
            key = PacketBounds.cut(key, MAX_KEY);
        }

        @Override
        public String toString() {
            return "Entry[nouveau=" + fresh + "]";
        }

        private void write(FriendlyByteBuf buf) {
            buf.writeUtf(name, MAX_NAME);
            buf.writeUtf(key, MAX_KEY);
            buf.writeBoolean(fresh);
        }

        private static Entry read(FriendlyByteBuf buf) {
            return new Entry(buf.readUtf(MAX_NAME), buf.readUtf(MAX_KEY), buf.readBoolean());
        }
    }

    /** Un message tel que la page le montre ({@link ShadowView}). */
    public record Line(UUID id, String pseudo, String text, long atMinute, boolean mine) {

        public Line {
            pseudo = PacketBounds.cut(pseudo, MAX_PSEUDO);
            text = PacketBounds.cut(text, MAX_TEXT);
            atMinute = ShadowRules.minute(atMinute);
        }

        public static Line of(ShadowView v) {
            return new Line(v.id(), v.pseudo(), v.text(), v.atMinute(), v.mine());
        }

        @Override
        public String toString() {
            return "Line[" + text.length() + " caracteres]";
        }

        private void write(FriendlyByteBuf buf) {
            buf.writeUUID(id);
            buf.writeUtf(pseudo, MAX_PSEUDO);
            buf.writeUtf(text, MAX_TEXT);
            buf.writeLong(atMinute);
            buf.writeBoolean(mine);
        }

        private static Line read(FriendlyByteBuf buf) {
            return new Line(buf.readUUID(), buf.readUtf(MAX_PSEUDO), buf.readUtf(MAX_TEXT), buf.readLong(),
                    buf.readBoolean());
        }
    }

    public sealed interface Body permits Home, Channel, Outcome, New, Removed, Closed {

        Kind kind();
    }

    /** L'accueil : le pseudo de ce téléphone (vide s'il n'en a pas) et les canaux qu'il a rejoints. */
    public record Home(Issue issue, String pseudo, List<Entry> channels) implements Body {

        public Home {
            pseudo = PacketBounds.cut(pseudo, MAX_PSEUDO);
            channels = PacketBounds.first(channels, MAX_CHANNELS);
        }

        @Override
        public Kind kind() {
            return Kind.HOME;
        }

        @Override
        public String toString() {
            return "Home[" + issue + ", canaux=" + channels.size() + "]";
        }
    }

    /** Le fil d'un canal, du plus ancien au plus récent ; vide si l'issue n'est pas {@link Issue#OK}. */
    public record Channel(Issue issue, String name, String key, @Nullable UUID before, List<Line> messages)
            implements Body {

        public Channel {
            name = PacketBounds.cut(name, MAX_NAME);
            key = PacketBounds.cut(key, MAX_KEY);
            messages = PacketBounds.first(messages, ShadowService.PAGE_MAX);
        }

        @Override
        public Kind kind() {
            return Kind.CHANNEL;
        }

        @Override
        public String toString() {
            return "Channel[" + issue + ", messages=" + messages.size() + "]";
        }
    }

    /** L'issue d'un geste ; le canal n'est nommé qu'après un geste réussi. */
    public record Outcome(Action action, Issue issue, String name, String key, @Nullable UUID message)
            implements Body {

        public Outcome {
            name = PacketBounds.cut(name, MAX_NAME);
            key = PacketBounds.cut(key, MAX_KEY);
        }

        @Override
        public Kind kind() {
            return Kind.OUTCOME;
        }

        @Override
        public String toString() {
            return "Outcome[" + action + ", " + issue + "]";
        }
    }

    /** Un message vient d'arriver dans ce canal : la pastille, ni son ni bandeau. */
    public record New(String key) implements Body {

        public New {
            key = PacketBounds.cut(key, MAX_KEY);
        }

        @Override
        public Kind kind() {
            return Kind.NEW;
        }

        @Override
        public String toString() {
            return "New[]";
        }
    }

    /** L'équipe a retiré ce message. */
    public record Removed(String key, UUID message) implements Body {

        public Removed {
            key = PacketBounds.cut(key, MAX_KEY);
        }

        @Override
        public Kind kind() {
            return Kind.REMOVED;
        }

        @Override
        public String toString() {
            return "Removed[]";
        }
    }

    /** L'équipe a fermé ce canal. */
    public record Closed(String key) implements Body {

        public Closed {
            key = PacketBounds.cut(key, MAX_KEY);
        }

        @Override
        public Kind kind() {
            return Kind.CLOSED;
        }

        @Override
        public String toString() {
            return "Closed[]";
        }
    }

    public static PhoneShadowStatePacket home(Issue issue, String pseudo, List<Entry> channels) {
        return new PhoneShadowStatePacket(new Home(issue, pseudo, channels));
    }

    public static PhoneShadowStatePacket channel(Issue issue, String name, String key, @Nullable UUID before,
            List<Line> messages) {
        return new PhoneShadowStatePacket(new Channel(issue, name, key, before, messages));
    }

    public static PhoneShadowStatePacket outcome(Action action, Issue issue, String name, String key,
            @Nullable UUID message) {
        return new PhoneShadowStatePacket(new Outcome(action, issue, name, key, message));
    }

    public static PhoneShadowStatePacket fresh(String key) {
        return new PhoneShadowStatePacket(new New(key));
    }

    public static PhoneShadowStatePacket removed(String key, UUID message) {
        return new PhoneShadowStatePacket(new Removed(key, message));
    }

    public static PhoneShadowStatePacket closed(String key) {
        return new PhoneShadowStatePacket(new Closed(key));
    }

    @Override
    public String toString() {
        return "PhoneShadowStatePacket[" + body + "]";
    }

    // ---------------------------------------------------------------------------------------------
    // Réseau
    // ---------------------------------------------------------------------------------------------

    public void encode(FriendlyByteBuf buf) {
        buf.writeByte(body.kind().ordinal());
        if (body instanceof Home h) {
            buf.writeByte(h.issue().ordinal());
            buf.writeUtf(h.pseudo(), MAX_PSEUDO);
            PacketBounds.writeList(buf, h.channels(), (b, e) -> e.write(b));
        } else if (body instanceof Channel c) {
            buf.writeByte(c.issue().ordinal());
            buf.writeUtf(c.name(), MAX_NAME);
            buf.writeUtf(c.key(), MAX_KEY);
            PacketBounds.writeId(buf, c.before());
            PacketBounds.writeList(buf, c.messages(), (b, m) -> m.write(b));
        } else if (body instanceof Outcome o) {
            buf.writeByte(o.action().ordinal());
            buf.writeByte(o.issue().ordinal());
            buf.writeUtf(o.name(), MAX_NAME);
            buf.writeUtf(o.key(), MAX_KEY);
            PacketBounds.writeId(buf, o.message());
        } else if (body instanceof New n) {
            buf.writeUtf(n.key(), MAX_KEY);
        } else if (body instanceof Removed r) {
            buf.writeUtf(r.key(), MAX_KEY);
            buf.writeUUID(r.message());
        } else if (body instanceof Closed c) {
            buf.writeUtf(c.key(), MAX_KEY);
        }
    }

    public static PhoneShadowStatePacket decode(FriendlyByteBuf buf) {
        Kind kind = PacketBounds.pick(Kind.values(), buf.readUnsignedByte(), "genre d'Ombre");
        return switch (kind) {
            case HOME -> home(readIssue(buf), buf.readUtf(MAX_PSEUDO),
                    PacketBounds.readList(buf, MAX_CHANNELS, Entry::read));
            case CHANNEL -> channel(readIssue(buf), buf.readUtf(MAX_NAME), buf.readUtf(MAX_KEY),
                    PacketBounds.readId(buf), PacketBounds.readList(buf, ShadowService.PAGE_MAX, Line::read));
            case OUTCOME -> outcome(PacketBounds.pick(Action.values(), buf.readUnsignedByte(), "geste"),
                    readIssue(buf), buf.readUtf(MAX_NAME), buf.readUtf(MAX_KEY), PacketBounds.readId(buf));
            case NEW -> fresh(buf.readUtf(MAX_KEY));
            case REMOVED -> removed(buf.readUtf(MAX_KEY), buf.readUUID());
            case CLOSED -> closed(buf.readUtf(MAX_KEY));
        };
    }

    private static Issue readIssue(FriendlyByteBuf buf) {
        return PacketBounds.pick(Issue.values(), buf.readUnsignedByte(), "issue");
    }

    /** Côté client, sur son fil principal. */
    public static void handle(PhoneShadowStatePacket packet, Supplier<NetworkEvent.Context> context) {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> dev.oneforallsurvival.phone.client.PhoneClient.acceptShadow(packet));
    }
}
