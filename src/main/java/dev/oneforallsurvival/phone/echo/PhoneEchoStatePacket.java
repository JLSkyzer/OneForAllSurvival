package dev.oneforallsurvival.phone.echo;

import dev.oneforallsurvival.phone.echo.PhoneEchoActionPacket.Action;
import dev.oneforallsurvival.phone.social.PacketBounds;
import dev.oneforallsurvival.phone.social.SocialGate;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;
import javax.annotation.Nullable;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

/**
 * Serveur vers client (lot T5, tâche 8) : ce que le serveur dit d'Écho. Ni UUID d'auteur, ni liste de ceux qui aiment :
 * ce qu'une {@link EchoView} porte, rien d'autre. Tout est borné dès la construction (jamais un envoi que la lecture
 * refuse), et aucun texte, nom ni identifiant n'entre dans un {@code toString}.
 */
public record PhoneEchoStatePacket(Body body) {

    /** Borne d'un nom affiché (un nom de joueur, ou « Mairie »). */
    public static final int MAX_NAME = 40;
    /** Borne d'un texte : le plus haut réglage de {@code echoMaxText}. */
    public static final int MAX_TEXT = 1_000;

    public enum Kind { PAGE, OUTCOME, REMOVED, PHOTO_REMOVED, BADGE }

    /** L'issue d'un geste ou d'une demande de page. */
    public enum Issue {
        OK, EMPTY, TOO_LONG, TOO_FAST, SUSPENDED, NO_NETWORK, NOT_IN_GALLERY, NOT_OFFICIAL, OFFICIAL_LIMIT,
        UNCHANGED, NO_SUCH_POST, REFUSED, NO_SESSION, LOCKED, NO_BATTERY
    }

    public static Issue issue(EchoService.Outcome outcome) {
        return switch (outcome) {
            case POSTED -> Issue.OK;
            case EMPTY -> Issue.EMPTY;
            case TOO_LONG -> Issue.TOO_LONG;
            case TOO_FAST -> Issue.TOO_FAST;
            case SUSPENDED -> Issue.SUSPENDED;
            case NO_NETWORK -> Issue.NO_NETWORK;
            case NOT_IN_GALLERY -> Issue.NOT_IN_GALLERY;
            case NOT_OFFICIAL -> Issue.NOT_OFFICIAL;
            case OFFICIAL_LIMIT -> Issue.OFFICIAL_LIMIT;
            case NO_SESSION -> Issue.NO_SESSION;
            case LOCKED -> Issue.LOCKED;
            case NO_BATTERY -> Issue.NO_BATTERY;
        };
    }

    public static Issue issue(EchoService.LikeOutcome outcome) {
        return switch (outcome) {
            case DONE -> Issue.OK;
            case UNCHANGED -> Issue.UNCHANGED;
            case NO_SUCH_POST -> Issue.NO_SUCH_POST;
            case TOO_FAST -> Issue.TOO_FAST;
            case SUSPENDED -> Issue.SUSPENDED;
            case REFUSED -> Issue.REFUSED;
        };
    }

    public static Issue issue(SocialGate.Gate gate) {
        return switch (gate) {
            case OK -> Issue.OK;
            case FAKE_PLAYER, NO_SESSION -> Issue.NO_SESSION;
            case LOCKED -> Issue.LOCKED;
            case NO_BATTERY -> Issue.NO_BATTERY;
            case NO_NETWORK -> Issue.NO_NETWORK;
        };
    }

    /** Une publication telle que la page la montre. */
    public record Post(UUID id, String name, boolean verified, String text, @Nullable UUID photo, boolean thumb,
            long atMinute, int likes, boolean likedByMe, boolean mine) {

        public Post {
            name = PacketBounds.cut(name, MAX_NAME);
            text = PacketBounds.cut(text, MAX_TEXT);
            thumb = thumb && photo != null;
            atMinute = Math.max(0L, atMinute);
            likes = Math.max(0, likes);
        }

        public static Post of(EchoView v) {
            return new Post(v.id(), v.name(), v.verified(), v.text(), v.photo(), v.hasThumb(), v.atMinute(), v.likes(),
                    v.likedByMe(), v.mine());
        }

        @Override
        public String toString() {
            return "Post[" + id.toString().substring(0, 8) + ", texte " + text.length() + "]";
        }

        private void write(FriendlyByteBuf buf) {
            buf.writeUUID(id);
            buf.writeUtf(name, MAX_NAME);
            buf.writeBoolean(verified);
            buf.writeUtf(text, MAX_TEXT);
            PacketBounds.writeId(buf, photo);
            buf.writeBoolean(thumb);
            buf.writeLong(atMinute);
            buf.writeVarInt(likes);
            buf.writeBoolean(likedByMe);
            buf.writeBoolean(mine);
        }

        private static Post read(FriendlyByteBuf buf) {
            return new Post(buf.readUUID(), buf.readUtf(MAX_NAME), buf.readBoolean(), buf.readUtf(MAX_TEXT),
                    PacketBounds.readId(buf), buf.readBoolean(), buf.readLong(), buf.readVarInt(), buf.readBoolean(),
                    buf.readBoolean());
        }
    }

    public sealed interface Body permits Page, Outcome, Removed, PhotoRemoved, Badge {

        Kind kind();
    }

    /**
     * Une page d'un fil, la plus récente d'abord ; vide si l'issue n'est pas {@link Issue#OK}.
     *
     * @param before ce que le geste demandait (nul : la tête du fil)
     * @param mayOfficial le lecteur peut publier au nom de la Mairie (maire ou équipe)
     * @param unread les mentions que le lecteur n'a pas vues
     */
    public record Page(EchoService.Feed feed, @Nullable UUID before, Issue issue, boolean mayOfficial, int unread,
            List<Post> posts) implements Body {

        public Page {
            unread = Math.max(0, unread);
            posts = PacketBounds.first(posts, EchoService.PAGE_MAX);
        }

        @Override
        public Kind kind() {
            return Kind.PAGE;
        }

        @Override
        public String toString() {
            return "Page[" + feed + ", " + issue + ", publications=" + posts.size() + ", non vues=" + unread + "]";
        }
    }

    /**
     * L'issue d'un geste.
     *
     * @param post la publication visée ou née (nul si aucune)
     * @param view la publication à jour (zéro ou une)
     */
    public record Outcome(Action action, Issue issue, @Nullable UUID post, List<Post> view) implements Body {

        public Outcome {
            view = PacketBounds.first(view, 1);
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

    /** Cette publication n'existe plus pour personne. */
    public record Removed(UUID post) implements Body {

        @Override
        public Kind kind() {
            return Kind.REMOVED;
        }

        @Override
        public String toString() {
            return "Removed[]";
        }
    }

    /** La photo de cette publication n'existe plus. */
    public record PhotoRemoved(UUID post) implements Body {

        @Override
        public Kind kind() {
            return Kind.PHOTO_REMOVED;
        }

        @Override
        public String toString() {
            return "PhotoRemoved[]";
        }
    }

    /** La pastille de l'icône : les mentions non vues. */
    public record Badge(int unread) implements Body {

        public Badge {
            unread = Math.max(0, unread);
        }

        @Override
        public Kind kind() {
            return Kind.BADGE;
        }
    }

    public static PhoneEchoStatePacket page(EchoService.Feed feed, @Nullable UUID before, Issue issue,
            boolean mayOfficial, int unread, List<Post> posts) {
        return new PhoneEchoStatePacket(new Page(feed, before, issue, mayOfficial, unread, posts));
    }

    public static PhoneEchoStatePacket outcome(Action action, Issue issue, @Nullable UUID post, @Nullable Post view) {
        return new PhoneEchoStatePacket(new Outcome(action, issue, post, view == null ? List.of() : List.of(view)));
    }

    public static PhoneEchoStatePacket removed(UUID post) {
        return new PhoneEchoStatePacket(new Removed(post));
    }

    public static PhoneEchoStatePacket photoRemoved(UUID post) {
        return new PhoneEchoStatePacket(new PhotoRemoved(post));
    }

    public static PhoneEchoStatePacket badge(int unread) {
        return new PhoneEchoStatePacket(new Badge(unread));
    }

    @Override
    public String toString() {
        return "PhoneEchoStatePacket[" + body + "]";
    }

    // ---------------------------------------------------------------------------------------------
    // Réseau
    // ---------------------------------------------------------------------------------------------

    public void encode(FriendlyByteBuf buf) {
        buf.writeByte(body.kind().ordinal());
        if (body instanceof Page p) {
            buf.writeByte(p.feed().ordinal());
            PacketBounds.writeId(buf, p.before());
            buf.writeByte(p.issue().ordinal());
            buf.writeBoolean(p.mayOfficial());
            buf.writeVarInt(p.unread());
            PacketBounds.writeList(buf, p.posts(), (b, post) -> post.write(b));
        } else if (body instanceof Outcome o) {
            buf.writeByte(o.action().ordinal());
            buf.writeByte(o.issue().ordinal());
            PacketBounds.writeId(buf, o.post());
            PacketBounds.writeList(buf, o.view(), (b, post) -> post.write(b));
        } else if (body instanceof Removed r) {
            buf.writeUUID(r.post());
        } else if (body instanceof PhotoRemoved r) {
            buf.writeUUID(r.post());
        } else if (body instanceof Badge badge) {
            buf.writeVarInt(badge.unread());
        }
    }

    public static PhoneEchoStatePacket decode(FriendlyByteBuf buf) {
        Kind kind = PacketBounds.pick(Kind.values(), buf.readUnsignedByte(), "genre d'Écho");
        return switch (kind) {
            case PAGE -> page(readFeed(buf), PacketBounds.readId(buf), readIssue(buf), buf.readBoolean(),
                    buf.readVarInt(), PacketBounds.readList(buf, EchoService.PAGE_MAX, Post::read));
            case OUTCOME -> new PhoneEchoStatePacket(new Outcome(
                    PacketBounds.pick(Action.values(), buf.readUnsignedByte(), "geste"), readIssue(buf),
                    PacketBounds.readId(buf), PacketBounds.readList(buf, 1, Post::read)));
            case REMOVED -> removed(buf.readUUID());
            case PHOTO_REMOVED -> photoRemoved(buf.readUUID());
            case BADGE -> badge(buf.readVarInt());
        };
    }

    private static EchoService.Feed readFeed(FriendlyByteBuf buf) {
        return PacketBounds.pick(EchoService.Feed.values(), buf.readUnsignedByte(), "fil");
    }

    private static Issue readIssue(FriendlyByteBuf buf) {
        return PacketBounds.pick(Issue.values(), buf.readUnsignedByte(), "issue");
    }

    /** Côté client, sur son fil principal. */
    public static void handle(PhoneEchoStatePacket packet, Supplier<NetworkEvent.Context> context) {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> dev.oneforallsurvival.phone.client.PhoneClient.acceptEcho(packet));
    }
}
