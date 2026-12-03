package dev.oneforallsurvival.phone.store;

import dev.oneforallsurvival.phone.social.PacketBounds;
import io.netty.handler.codec.DecoderException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;
import javax.annotation.Nullable;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

/**
 * Client vers serveur (lot T5, tâche 8) : un geste de l'App Store ou d'une de ses applis (Annonces, Carte, Notes)
 * depuis l'écran du téléphone ouvert sous le numéro {@link #session}. Rien n'est cru : {@link StoreActions#act}
 * revérifie tout. Un geste ne garde que les champs qu'il emploie.
 *
 * <p>Une note peut peser plus qu'un message client vers serveur (32 767 octets) : {@link Action#NOTES_SAVE} part en
 * {@link #parts} morceaux de {@link #MAX_PART} unités au plus, dans l'ordre ({@link #notesSave}), que le serveur
 * recolle ({@link NoteAssembly}).
 *
 * @param id {@link Action#ADS_LIST} : l'annonce après laquelle reprendre ; {@link Action#ADS_DELETE},
 *     {@link Action#ADS_CONTACT} : l'annonce ; {@link Action#NOTES_OPEN}, {@link Action#NOTES_DELETE},
 *     {@link Action#NOTES_SAVE} : la note (nul à une note neuve)
 * @param price {@link Action#BUY} : le prix que la page affichait
 * @param flag {@link Action#ADS_LIST} : les siennes seulement ; {@link Action#ADS_POST} : joindre son numéro
 * @param first {@link Action#BUY}, {@link Action#UNINSTALL} : l'appli ; {@link Action#ADS_POST} : le titre
 * @param second {@link Action#ADS_POST} : le texte ; {@link Action#NOTES_SAVE} : un morceau de la note
 * @param third {@link Action#ADS_POST} : le prix, texte libre
 */
public record PhoneStoreActionPacket(int session, Action action, @Nullable UUID id, long price, boolean flag,
        String first, String second, String third, int part, int parts) {

    /** Borne d'un identifiant d'appli, d'un titre ou d'un prix : bien au-dessus de ce que le serveur accepte. */
    public static final int MAX_SHORT = 512;
    /** Borne d'un texte d'annonce ou d'un morceau de note (au pire 24 000 octets). */
    public static final int MAX_PART = 8_000;
    /** Morceaux d'une note au plus. */
    public static final int MAX_PARTS = 3;
    /** Ce qui part d'une note au plus : au-dessus du plus haut réglage de {@code noteMaxText} (20 000). */
    public static final int MAX_NOTE_RAW = MAX_PART * MAX_PARTS;

    public enum Action {
        CATALOGUE, BUY, UNINSTALL, ADS_LIST, ADS_POST, ADS_DELETE, ADS_CONTACT, MAP, NOTES_LIST, NOTES_OPEN,
        NOTES_SAVE, NOTES_DELETE
    }

    public PhoneStoreActionPacket {
        if (action == null) {
            throw new IllegalArgumentException("action");
        }
        session = Math.max(0, session);
        boolean named = action == Action.BUY || action == Action.UNINSTALL || action == Action.ADS_POST;
        boolean posts = action == Action.ADS_POST;
        boolean saves = action == Action.NOTES_SAVE;
        id = switch (action) {
            case ADS_LIST, ADS_DELETE, ADS_CONTACT, NOTES_OPEN, NOTES_SAVE, NOTES_DELETE -> id;
            default -> null;
        };
        price = action == Action.BUY ? price : 0L;
        flag = (action == Action.ADS_LIST || posts) && flag;
        first = named ? PacketBounds.cut(first, MAX_SHORT) : "";
        second = posts || saves ? PacketBounds.cut(second, MAX_PART) : "";
        third = posts ? PacketBounds.cut(third, MAX_SHORT) : "";
        parts = saves ? Math.max(1, Math.min(parts, MAX_PARTS)) : 0;
        part = saves ? Math.max(0, Math.min(part, parts - 1)) : 0;
    }

    private static PhoneStoreActionPacket of(int session, Action action, @Nullable UUID id, long price, boolean flag,
            String first, String second, String third) {
        return new PhoneStoreActionPacket(session, action, id, price, flag, first, second, third, 0, 0);
    }

    public static PhoneStoreActionPacket catalogue(int session) {
        return of(session, Action.CATALOGUE, null, 0L, false, "", "", "");
    }

    public static PhoneStoreActionPacket buy(int session, String app, long expectedPrice) {
        return of(session, Action.BUY, null, expectedPrice, false, app, "", "");
    }

    public static PhoneStoreActionPacket uninstall(int session, String app) {
        return of(session, Action.UNINSTALL, null, 0L, false, app, "", "");
    }

    public static PhoneStoreActionPacket adsList(int session, boolean mineOnly, @Nullable UUID after) {
        return of(session, Action.ADS_LIST, after, 0L, mineOnly, "", "", "");
    }

    public static PhoneStoreActionPacket adsPost(int session, String title, String text, String price,
            boolean withNumber) {
        return of(session, Action.ADS_POST, null, 0L, withNumber, title, text, price);
    }

    public static PhoneStoreActionPacket adsDelete(int session, UUID ad) {
        return of(session, Action.ADS_DELETE, ad, 0L, false, "", "", "");
    }

    public static PhoneStoreActionPacket adsContact(int session, UUID ad) {
        return of(session, Action.ADS_CONTACT, ad, 0L, false, "", "", "");
    }

    public static PhoneStoreActionPacket map(int session) {
        return of(session, Action.MAP, null, 0L, false, "", "", "");
    }

    public static PhoneStoreActionPacket notesList(int session) {
        return of(session, Action.NOTES_LIST, null, 0L, false, "", "", "");
    }

    public static PhoneStoreActionPacket notesOpen(int session, UUID note) {
        return of(session, Action.NOTES_OPEN, note, 0L, false, "", "", "");
    }

    public static PhoneStoreActionPacket notesDelete(int session, UUID note) {
        return of(session, Action.NOTES_DELETE, note, 0L, false, "", "", "");
    }

    /**
     * Les morceaux d'une note à écrire, à envoyer dans l'ordre. Au-delà de {@link #MAX_NOTE_RAW} le reste ne part pas :
     * ce qui part dépasse encore tout réglage, le serveur refuse la note entière.
     */
    public static List<PhoneStoreActionPacket> notesSave(int session, @Nullable UUID note, String text) {
        String all = text == null ? "" : text;
        List<String> cuts = new ArrayList<>();
        int from = 0;
        do {
            int end = PacketBounds.cutAt(all, from, MAX_PART);
            cuts.add(all.substring(from, end));
            from = end;
        } while (from < all.length() && cuts.size() < MAX_PARTS);
        List<PhoneStoreActionPacket> out = new ArrayList<>(cuts.size());
        for (int i = 0; i < cuts.size(); i++) {
            out.add(new PhoneStoreActionPacket(session, Action.NOTES_SAVE, note, 0L, false, "", cuts.get(i), "", i,
                    cuts.size()));
        }
        return out;
    }

    /** Aucun texte, titre, prix ni identifiant dans un journal. */
    @Override
    public String toString() {
        return "PhoneStoreActionPacket[session=" + session + ", action=" + action + ", textes=***(" + first.length()
                + "," + second.length() + "," + third.length() + "), morceau=" + part + "/" + parts + "]";
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeVarInt(session);
        buf.writeByte(action.ordinal());
        PacketBounds.writeId(buf, id);
        buf.writeLong(price);
        buf.writeBoolean(flag);
        buf.writeUtf(first, MAX_SHORT);
        buf.writeUtf(second, MAX_PART);
        buf.writeUtf(third, MAX_SHORT);
        buf.writeByte(part);
        buf.writeByte(parts);
    }

    public static PhoneStoreActionPacket decode(FriendlyByteBuf buf) {
        int session = buf.readVarInt();
        Action action = PacketBounds.pick(Action.values(), buf.readUnsignedByte(), "geste de l'App Store");
        UUID id = PacketBounds.readId(buf);
        long price = buf.readLong();
        boolean flag = buf.readBoolean();
        String first = buf.readUtf(MAX_SHORT);
        String second = buf.readUtf(MAX_PART);
        String third = buf.readUtf(MAX_SHORT);
        int part = buf.readUnsignedByte();
        int parts = buf.readUnsignedByte();
        if (parts > MAX_PARTS || part >= Math.max(1, parts)) {
            throw new DecoderException("morceau " + part + " sur " + parts);
        }
        return new PhoneStoreActionPacket(session, action, id, price, flag, first, second, third, part, parts);
    }

    /** Sur le fil du serveur (consommateur du fil principal). */
    public static void handle(PhoneStoreActionPacket packet, Supplier<NetworkEvent.Context> context) {
        ServerPlayer sender = context.get().getSender();
        if (sender != null) {
            StoreActions.act(sender, packet);
        }
    }
}
