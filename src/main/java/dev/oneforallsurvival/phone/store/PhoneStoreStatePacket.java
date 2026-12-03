package dev.oneforallsurvival.phone.store;

import dev.oneforallsurvival.phone.apps.AdsBook;
import dev.oneforallsurvival.phone.apps.AdsService;
import dev.oneforallsurvival.phone.apps.AppOutcome;
import dev.oneforallsurvival.phone.apps.MapService;
import dev.oneforallsurvival.phone.apps.NotesBook;
import dev.oneforallsurvival.phone.apps.NotesService;
import dev.oneforallsurvival.phone.social.PacketBounds;
import dev.oneforallsurvival.phone.social.SocialGate;
import io.netty.handler.codec.DecoderException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;
import javax.annotation.Nullable;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

/**
 * Serveur vers client (lot T5, tâche 8) : ce que le serveur dit de l'App Store et de ses applis. Tout est borné dès la
 * construction sur le plus haut réglage possible (jamais un envoi que la lecture refuse) ; ce qui pèserait trop pour un
 * paquet part en plusieurs : les notes en liste d'extraits puis une à la fois, la carte en parties de
 * {@link #MAP_PAGE} antennes ({@link #mapParts}). Aucun texte, nom, numéro, position ni identifiant entier dans un
 * {@code toString}.
 */
public record PhoneStoreStatePacket(Body body) {

    /** Notes d'une liste au plus : le plus haut réglage de {@code notesPerPhone}. */
    public static final int MAX_NOTES = 1_000;
    /** Texte d'une note au plus : le plus haut réglage de {@code noteMaxText}. */
    public static final int MAX_NOTE = 20_000;
    /** Antennes d'une partie de carte au plus. */
    public static final int MAP_PAGE = 256;
    /** Parties d'une carte au plus : 4 096 antennes, le plus haut réglage de {@code mapAntennasPerPhone}. */
    public static final int MAX_MAP_PARTS = 16;
    public static final int MAX_NAME = 64;
    public static final int MAX_DIMENSION = 256;
    /** Borne d'un identifiant d'appli ou d'un numéro formaté. */
    public static final int MAX_SHORT = 32;

    public enum Kind { CATALOGUE, OUTCOME, ADS, CONTACT, MAP, NOTES, NOTE }

    public enum Issue {
        OK, ALREADY, UNKNOWN, PRICE_CHANGED, NOT_ENOUGH, NO_ROOM_FOR_CHANGE, NO_NETWORK, TOO_FAST, NO_SESSION, LOCKED,
        NO_BATTERY, UNKNOWN_APP, INVALID, NOT_FOUND, NO_NUMBER, LIMIT, SERVER_FULL
    }

    public static Issue issue(StoreService.Buy outcome) {
        return switch (outcome) {
            case INSTALLED -> Issue.OK;
            case ALREADY -> Issue.ALREADY;
            case UNKNOWN -> Issue.UNKNOWN;
            case PRICE_CHANGED -> Issue.PRICE_CHANGED;
            case NOT_ENOUGH -> Issue.NOT_ENOUGH;
            case NO_ROOM_FOR_CHANGE -> Issue.NO_ROOM_FOR_CHANGE;
            case NO_NETWORK -> Issue.NO_NETWORK;
            case TOO_FAST -> Issue.TOO_FAST;
            case NO_SESSION -> Issue.NO_SESSION;
            case LOCKED -> Issue.LOCKED;
            case NO_BATTERY -> Issue.NO_BATTERY;
        };
    }

    public static Issue issue(AppOutcome outcome) {
        return switch (outcome) {
            case OK -> Issue.OK;
            case NO_SESSION -> Issue.NO_SESSION;
            case LOCKED -> Issue.LOCKED;
            case NO_BATTERY -> Issue.NO_BATTERY;
            case UNKNOWN_APP -> Issue.UNKNOWN_APP;
            case NO_NETWORK -> Issue.NO_NETWORK;
            case INVALID -> Issue.INVALID;
            case NOT_FOUND -> Issue.NOT_FOUND;
            case NO_NUMBER -> Issue.NO_NUMBER;
            case LIMIT -> Issue.LIMIT;
            case SERVER_FULL -> Issue.SERVER_FULL;
            case TOO_FAST -> Issue.TOO_FAST;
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

    /** Une appli du catalogue. */
    public record App(StoreApp app, long price, boolean installed, boolean owned) {

        public App {
            price = Math.max(0L, price);
        }

        public static App of(StoreService.StoreView v) {
            return new App(v.app(), v.price(), v.installed(), v.owned());
        }

        private void write(FriendlyByteBuf buf) {
            buf.writeByte(app.ordinal());
            buf.writeLong(price);
            buf.writeBoolean(installed);
            buf.writeBoolean(owned);
        }

        private static App read(FriendlyByteBuf buf) {
            return new App(PacketBounds.pick(StoreApp.values(), buf.readUnsignedByte(), "appli"), buf.readLong(),
                    buf.readBoolean(), buf.readBoolean());
        }
    }

    /** Une annonce : le nom de son auteur, jamais son numéro (il ne part qu'au geste « Contacter ») ni son UUID. */
    public record Ad(UUID id, String author, String title, String text, String price, boolean hasNumber, long at,
            boolean mine) {

        public Ad {
            author = PacketBounds.cut(author, MAX_NAME);
            title = PacketBounds.cut(title, AdsBook.MAX_TITLE);
            text = PacketBounds.cut(text, AdsBook.MAX_TEXT);
            price = PacketBounds.cut(price, AdsBook.MAX_PRICE);
        }

        public static Ad of(AdsService.AdView v) {
            return new Ad(v.id(), v.author(), v.title(), v.text(), v.price(), v.hasNumber(), v.at(), v.mine());
        }

        @Override
        public String toString() {
            return "Ad[titre " + title.length() + ", texte " + text.length() + "]";
        }

        private void write(FriendlyByteBuf buf) {
            buf.writeUUID(id);
            buf.writeUtf(author, MAX_NAME);
            buf.writeUtf(title, AdsBook.MAX_TITLE);
            buf.writeUtf(text, AdsBook.MAX_TEXT);
            buf.writeUtf(price, AdsBook.MAX_PRICE);
            buf.writeBoolean(hasNumber);
            buf.writeLong(at);
            buf.writeBoolean(mine);
        }

        private static Ad read(FriendlyByteBuf buf) {
            return new Ad(buf.readUUID(), buf.readUtf(MAX_NAME), buf.readUtf(AdsBook.MAX_TITLE),
                    buf.readUtf(AdsBook.MAX_TEXT), buf.readUtf(AdsBook.MAX_PRICE), buf.readBoolean(), buf.readLong(),
                    buf.readBoolean());
        }
    }

    /** Une antenne connue du téléphone. */
    public record Antenna(String operator, String dimension, int x, int y, int z, MapService.State state) {

        public Antenna {
            operator = PacketBounds.cut(operator, MAX_NAME);
            dimension = PacketBounds.cut(dimension, MAX_DIMENSION);
        }

        public static Antenna of(MapService.Antenna a) {
            return new Antenna(a.operator(), a.dimension(), a.x(), a.y(), a.z(), a.state());
        }

        @Override
        public String toString() {
            return "Antenna[" + state + "]";
        }

        private void write(FriendlyByteBuf buf) {
            buf.writeUtf(operator, MAX_NAME);
            buf.writeUtf(dimension, MAX_DIMENSION);
            buf.writeInt(x);
            buf.writeInt(y);
            buf.writeInt(z);
            buf.writeByte(state.ordinal());
        }

        private static Antenna read(FriendlyByteBuf buf) {
            return new Antenna(buf.readUtf(MAX_NAME), buf.readUtf(MAX_DIMENSION), buf.readInt(), buf.readInt(),
                    buf.readInt(), PacketBounds.pick(MapService.State.values(), buf.readUnsignedByte(), "état"));
        }
    }

    /** Une note dans la liste : son extrait seulement. */
    public record Summary(UUID id, String excerpt, int length, long at) {

        public Summary {
            excerpt = PacketBounds.cut(excerpt, NotesBook.EXCERPT);
            length = Math.max(0, length);
        }

        public static Summary of(NotesService.Summary s) {
            return new Summary(s.id(), s.excerpt(), s.length(), s.at());
        }

        @Override
        public String toString() {
            return "Summary[" + length + " caractères]";
        }

        private void write(FriendlyByteBuf buf) {
            buf.writeUUID(id);
            buf.writeUtf(excerpt, NotesBook.EXCERPT);
            buf.writeVarInt(length);
            buf.writeLong(at);
        }

        private static Summary read(FriendlyByteBuf buf) {
            return new Summary(buf.readUUID(), buf.readUtf(NotesBook.EXCERPT), buf.readVarInt(), buf.readLong());
        }
    }

    public sealed interface Body permits Catalogue, Outcome, Ads, Contact, MapPart, Notes, Note {

        Kind kind();
    }

    /** Les applis publiées, vues de ce téléphone ; vide si l'issue n'est pas {@link Issue#OK}. */
    public record Catalogue(Issue issue, List<App> apps) implements Body {

        public Catalogue {
            apps = PacketBounds.first(apps, StoreApp.values().length);
        }

        @Override
        public Kind kind() {
            return Kind.CATALOGUE;
        }
    }

    /**
     * L'issue d'un geste qui écrit.
     *
     * @param id l'annonce ou la note visée ou née, nul sinon
     * @param app l'appli visée par un achat ou une désinstallation, vide sinon
     */
    public record Outcome(PhoneStoreActionPacket.Action action, Issue issue, @Nullable UUID id, String app)
            implements Body {

        public Outcome {
            app = PacketBounds.cut(app, MAX_SHORT);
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

    /** Une page d'annonces, la plus récente d'abord. */
    public record Ads(Issue issue, boolean mineOnly, @Nullable UUID after, List<Ad> ads) implements Body {

        public Ads {
            ads = PacketBounds.first(ads, AdsService.PAGE_MAX);
        }

        @Override
        public Kind kind() {
            return Kind.ADS;
        }

        @Override
        public String toString() {
            return "Ads[" + issue + ", annonces=" + ads.size() + "]";
        }
    }

    /** Le numéro joint à une annonce, formaté ; vide hors {@link Issue#OK}. */
    public record Contact(Issue issue, @Nullable UUID ad, String number) implements Body {

        public Contact {
            number = PacketBounds.cut(number, MAX_SHORT);
        }

        @Override
        public Kind kind() {
            return Kind.CONTACT;
        }

        @Override
        public String toString() {
            return "Contact[" + issue + "]";
        }
    }

    /** Une partie de la carte du téléphone ({@code part} de 0 à {@code parts - 1}, dans l'ordre). */
    public record MapPart(Issue issue, boolean network, int range, String dimension, int x, int y, int z, int part,
            int parts, List<Antenna> antennas) implements Body {

        public MapPart {
            range = Math.max(0, range);
            dimension = PacketBounds.cut(dimension, MAX_DIMENSION);
            parts = Math.max(1, Math.min(parts, MAX_MAP_PARTS));
            part = Math.max(0, Math.min(part, parts - 1));
            antennas = PacketBounds.first(antennas, MAP_PAGE);
        }

        @Override
        public Kind kind() {
            return Kind.MAP;
        }

        @Override
        public String toString() {
            return "MapPart[" + issue + ", " + (part + 1) + "/" + parts + ", antennes=" + antennas.size() + "]";
        }
    }

    /** Les notes du téléphone en extraits, la dernière écrite d'abord. */
    public record Notes(Issue issue, List<Summary> notes) implements Body {

        public Notes {
            notes = PacketBounds.first(notes, MAX_NOTES);
        }

        @Override
        public Kind kind() {
            return Kind.NOTES;
        }

        @Override
        public String toString() {
            return "Notes[" + issue + ", notes=" + notes.size() + "]";
        }
    }

    /** Une note entière ; texte vide hors {@link Issue#OK}. */
    public record Note(Issue issue, @Nullable UUID id, String text, long at) implements Body {

        public Note {
            text = PacketBounds.cut(text, MAX_NOTE);
        }

        @Override
        public Kind kind() {
            return Kind.NOTE;
        }

        @Override
        public String toString() {
            return "Note[" + issue + ", " + text.length() + " caractères]";
        }
    }

    public static PhoneStoreStatePacket catalogue(Issue issue, List<App> apps) {
        return new PhoneStoreStatePacket(new Catalogue(issue, apps));
    }

    public static PhoneStoreStatePacket outcome(PhoneStoreActionPacket.Action action, Issue issue, @Nullable UUID id,
            String app) {
        return new PhoneStoreStatePacket(new Outcome(action, issue, id, app));
    }

    public static PhoneStoreStatePacket ads(Issue issue, boolean mineOnly, @Nullable UUID after, List<Ad> ads) {
        return new PhoneStoreStatePacket(new Ads(issue, mineOnly, after, ads));
    }

    public static PhoneStoreStatePacket contact(Issue issue, @Nullable UUID ad, String number) {
        return new PhoneStoreStatePacket(new Contact(issue, ad, number));
    }

    public static PhoneStoreStatePacket map(Issue issue, boolean network, int range, String dimension, int x, int y,
            int z, int part, int parts, List<Antenna> antennas) {
        return new PhoneStoreStatePacket(
                new MapPart(issue, network, range, dimension, x, y, z, part, parts, antennas));
    }

    /** La carte d'un téléphone en autant de parties qu'il faut, au moins une. */
    public static List<PhoneStoreStatePacket> mapParts(MapService.View view) {
        List<Antenna> all = view.antennas().stream().limit((long) MAP_PAGE * MAX_MAP_PARTS).map(Antenna::of).toList();
        int parts = Math.max(1, (all.size() + MAP_PAGE - 1) / MAP_PAGE);
        List<PhoneStoreStatePacket> out = new ArrayList<>(parts);
        for (int i = 0; i < parts; i++) {
            out.add(map(issue(view.outcome()), view.network(), view.range(), view.dimension(), view.x(), view.y(),
                    view.z(), i, parts, all.subList(i * MAP_PAGE, Math.min(all.size(), (i + 1) * MAP_PAGE))));
        }
        return out;
    }

    public static PhoneStoreStatePacket notes(Issue issue, List<Summary> notes) {
        return new PhoneStoreStatePacket(new Notes(issue, notes));
    }

    public static PhoneStoreStatePacket note(Issue issue, @Nullable UUID id, String text, long at) {
        return new PhoneStoreStatePacket(new Note(issue, id, text, at));
    }

    @Override
    public String toString() {
        return "PhoneStoreStatePacket[" + body + "]";
    }

    // ---------------------------------------------------------------------------------------------
    // Réseau
    // ---------------------------------------------------------------------------------------------

    public void encode(FriendlyByteBuf buf) {
        buf.writeByte(body.kind().ordinal());
        if (body instanceof Catalogue c) {
            buf.writeByte(c.issue().ordinal());
            PacketBounds.writeList(buf, c.apps(), (b, a) -> a.write(b));
        } else if (body instanceof Outcome o) {
            buf.writeByte(o.action().ordinal());
            buf.writeByte(o.issue().ordinal());
            PacketBounds.writeId(buf, o.id());
            buf.writeUtf(o.app(), MAX_SHORT);
        } else if (body instanceof Ads a) {
            buf.writeByte(a.issue().ordinal());
            buf.writeBoolean(a.mineOnly());
            PacketBounds.writeId(buf, a.after());
            PacketBounds.writeList(buf, a.ads(), (b, ad) -> ad.write(b));
        } else if (body instanceof Contact c) {
            buf.writeByte(c.issue().ordinal());
            PacketBounds.writeId(buf, c.ad());
            buf.writeUtf(c.number(), MAX_SHORT);
        } else if (body instanceof MapPart m) {
            buf.writeByte(m.issue().ordinal());
            buf.writeBoolean(m.network());
            buf.writeVarInt(m.range());
            buf.writeUtf(m.dimension(), MAX_DIMENSION);
            buf.writeInt(m.x());
            buf.writeInt(m.y());
            buf.writeInt(m.z());
            buf.writeByte(m.part());
            buf.writeByte(m.parts());
            PacketBounds.writeList(buf, m.antennas(), (b, a) -> a.write(b));
        } else if (body instanceof Notes n) {
            buf.writeByte(n.issue().ordinal());
            PacketBounds.writeList(buf, n.notes(), (b, s) -> s.write(b));
        } else if (body instanceof Note n) {
            buf.writeByte(n.issue().ordinal());
            PacketBounds.writeId(buf, n.id());
            buf.writeUtf(n.text(), MAX_NOTE);
            buf.writeLong(n.at());
        }
    }

    public static PhoneStoreStatePacket decode(FriendlyByteBuf buf) {
        Kind kind = PacketBounds.pick(Kind.values(), buf.readUnsignedByte(), "genre de l'App Store");
        return switch (kind) {
            case CATALOGUE -> catalogue(readIssue(buf),
                    PacketBounds.readList(buf, StoreApp.values().length, App::read));
            case OUTCOME -> outcome(
                    PacketBounds.pick(PhoneStoreActionPacket.Action.values(), buf.readUnsignedByte(), "geste"),
                    readIssue(buf), PacketBounds.readId(buf), buf.readUtf(MAX_SHORT));
            case ADS -> ads(readIssue(buf), buf.readBoolean(), PacketBounds.readId(buf),
                    PacketBounds.readList(buf, AdsService.PAGE_MAX, Ad::read));
            case CONTACT -> contact(readIssue(buf), PacketBounds.readId(buf), buf.readUtf(MAX_SHORT));
            case MAP -> {
                Issue issue = readIssue(buf);
                boolean network = buf.readBoolean();
                int range = buf.readVarInt();
                String dimension = buf.readUtf(MAX_DIMENSION);
                int x = buf.readInt();
                int y = buf.readInt();
                int z = buf.readInt();
                int part = buf.readUnsignedByte();
                int parts = buf.readUnsignedByte();
                if (parts < 1 || parts > MAX_MAP_PARTS || part >= parts) {
                    throw new DecoderException("partie " + part + " sur " + parts);
                }
                yield map(issue, network, range, dimension, x, y, z, part, parts,
                        PacketBounds.readList(buf, MAP_PAGE, Antenna::read));
            }
            case NOTES -> notes(readIssue(buf), PacketBounds.readList(buf, MAX_NOTES, Summary::read));
            case NOTE -> note(readIssue(buf), PacketBounds.readId(buf), buf.readUtf(MAX_NOTE), buf.readLong());
        };
    }

    private static Issue readIssue(FriendlyByteBuf buf) {
        return PacketBounds.pick(Issue.values(), buf.readUnsignedByte(), "issue");
    }

    /** Côté client, sur son fil principal. */
    public static void handle(PhoneStoreStatePacket packet, Supplier<NetworkEvent.Context> context) {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> dev.oneforallsurvival.phone.client.PhoneClient.acceptStore(packet));
    }
}
