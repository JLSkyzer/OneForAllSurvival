package dev.oneforallsurvival.townhall.desk;

import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.network.FriendlyByteBuf;

/**
 * L'instantané d'un onglet du bureau, serveur vers client : ce que l'écran montre et rien d'autre. Aucun identifiant de
 * joueur n'y voyage. Les listes et les textes sont bornés à la construction (jamais un envoi que la lecture refuse) et
 * à la lecture.
 */
public sealed interface TownDeskView {

    /** Mouvements d'argent montrés à l'onglet Trésor. */
    int MAX_MOVES = 10;
    /** Noms proposés pendant la saisie d'un bénéficiaire. */
    int MAX_NAMES = 32;
    /** Annonces précédentes montrées. */
    int MAX_NOTES = 10;
    /** Lignes d'une page du registre. */
    int MAX_LINES = 8;

    int NAME_LENGTH = 32;
    int REASON_LENGTH = 200;
    int TITLE_LENGTH = 64;
    int TEXT_LENGTH = 500;
    int LINE_LENGTH = 800;

    /** L'onglet de cet instantané. */
    DeskTab tab();

    void write(FriendlyByteBuf buf);

    static TownDeskView read(DeskTab tab, FriendlyByteBuf buf) {
        return switch (tab) {
            case TREASURY -> Treasury.read(buf);
            case ANNOUNCEMENTS -> Announcements.read(buf);
            case RECORD -> Record.read(buf);
            case TAXES, NETWORKS -> new Empty(tab);
        };
    }

    /** Un texte coupé à {@code max} unités, jamais au milieu d'une paire de substitution. */
    static String clip(@Nullable String text, int max) {
        String value = text == null ? "" : text;
        if (value.length() <= max) {
            return value;
        }
        int end = Character.isHighSurrogate(value.charAt(max - 1)) ? max - 1 : max;
        return value.substring(0, end);
    }

    private static <T> List<T> first(List<T> list, int max) {
        return List.copyOf(list.subList(0, Math.min(list.size(), max)));
    }

    private static int count(FriendlyByteBuf buf, int max) {
        int size = buf.readVarInt();
        if (size < 0 || size > max) {
            throw new io.netty.handler.codec.DecoderException("liste de " + size + " (" + max + " au plus)");
        }
        return size;
    }

    /** Un onglet sans contenu. */
    record Empty(DeskTab tab) implements TownDeskView {
        @Override
        public void write(FriendlyByteBuf buf) {
        }
    }

    /**
     * Un mouvement d'argent du trésor.
     *
     * @param kind le nom d'un {@code TreasuryLedger.Kind}
     * @param actor qui a agi (vide : taxe, salaire, jeu)
     */
    record Move(long epochMillis, String kind, long amount, String actor, String reason) {
        public Move {
            kind = clip(kind, NAME_LENGTH);
            actor = clip(actor, NAME_LENGTH);
            reason = clip(reason, REASON_LENGTH);
        }
    }

    /**
     * L'onglet Trésor (le solde, lui, vient du menu).
     *
     * @param owed les salaires dus, en cuivres
     * @param moves les derniers mouvements, le plus récent d'abord
     * @param names des noms connus qui commencent par la saisie, connectés d'abord
     */
    record Treasury(long owed, List<Move> moves, List<String> names) implements TownDeskView {
        public Treasury {
            moves = first(moves, MAX_MOVES);
            names = first(names, MAX_NAMES).stream().map(n -> clip(n, NAME_LENGTH)).toList();
        }

        @Override
        public DeskTab tab() {
            return DeskTab.TREASURY;
        }

        @Override
        public void write(FriendlyByteBuf buf) {
            buf.writeVarLong(owed);
            buf.writeVarInt(moves.size());
            for (Move move : moves) {
                buf.writeVarLong(move.epochMillis());
                buf.writeUtf(move.kind(), NAME_LENGTH);
                buf.writeVarLong(move.amount());
                buf.writeUtf(move.actor(), NAME_LENGTH);
                buf.writeUtf(move.reason(), REASON_LENGTH);
            }
            buf.writeVarInt(names.size());
            names.forEach(n -> buf.writeUtf(n, NAME_LENGTH));
        }

        private static Treasury read(FriendlyByteBuf buf) {
            long owed = buf.readVarLong();
            int size = count(buf, MAX_MOVES);
            java.util.ArrayList<Move> moves = new java.util.ArrayList<>(size);
            for (int i = 0; i < size; i++) {
                moves.add(new Move(buf.readVarLong(), buf.readUtf(NAME_LENGTH), buf.readVarLong(),
                        buf.readUtf(NAME_LENGTH), buf.readUtf(REASON_LENGTH)));
            }
            int names = count(buf, MAX_NAMES);
            java.util.ArrayList<String> out = new java.util.ArrayList<>(names);
            for (int i = 0; i < names; i++) {
                out.add(buf.readUtf(NAME_LENGTH));
            }
            return new Treasury(owed, moves, out);
        }
    }

    /** Une annonce déjà publiée ; {@code author} est le texte du registre (« Maire Robin »). */
    record Note(long epochMillis, String author, String title, String text) {
        public Note {
            author = clip(author, TITLE_LENGTH);
            title = clip(title, TITLE_LENGTH);
            text = clip(text, TEXT_LENGTH);
        }
    }

    /**
     * L'onglet Annonces.
     *
     * @param left annonces qu'il reste à publier aujourd'hui, sur {@code perDay}
     * @param notes les précédentes, la plus récente d'abord
     */
    record Announcements(int left, int perDay, int titleMax, int textMax, List<Note> notes) implements TownDeskView {
        public Announcements {
            notes = first(notes, MAX_NOTES);
        }

        @Override
        public DeskTab tab() {
            return DeskTab.ANNOUNCEMENTS;
        }

        @Override
        public void write(FriendlyByteBuf buf) {
            buf.writeVarInt(left);
            buf.writeVarInt(perDay);
            buf.writeVarInt(titleMax);
            buf.writeVarInt(textMax);
            buf.writeVarInt(notes.size());
            for (Note note : notes) {
                buf.writeVarLong(note.epochMillis());
                buf.writeUtf(note.author(), TITLE_LENGTH);
                buf.writeUtf(note.title(), TITLE_LENGTH);
                buf.writeUtf(note.text(), TEXT_LENGTH);
            }
        }

        private static Announcements read(FriendlyByteBuf buf) {
            int left = buf.readVarInt();
            int perDay = buf.readVarInt();
            int titleMax = buf.readVarInt();
            int textMax = buf.readVarInt();
            int size = count(buf, MAX_NOTES);
            java.util.ArrayList<Note> notes = new java.util.ArrayList<>(size);
            for (int i = 0; i < size; i++) {
                notes.add(new Note(buf.readVarLong(), buf.readUtf(TITLE_LENGTH), buf.readUtf(TITLE_LENGTH),
                        buf.readUtf(TEXT_LENGTH)));
            }
            return new Announcements(left, perDay, titleMax, textMax, notes);
        }
    }

    /** L'onglet Registre : une page de lignes toutes faites (français fixe), la plus récente d'abord. */
    record Record(List<String> lines) implements TownDeskView {
        public Record {
            lines = first(lines, MAX_LINES).stream().map(l -> clip(l, LINE_LENGTH)).toList();
        }

        @Override
        public DeskTab tab() {
            return DeskTab.RECORD;
        }

        @Override
        public void write(FriendlyByteBuf buf) {
            buf.writeVarInt(lines.size());
            lines.forEach(l -> buf.writeUtf(l, LINE_LENGTH));
        }

        private static Record read(FriendlyByteBuf buf) {
            int size = count(buf, MAX_LINES);
            java.util.ArrayList<String> lines = new java.util.ArrayList<>(size);
            for (int i = 0; i < size; i++) {
                lines.add(buf.readUtf(LINE_LENGTH));
            }
            return new Record(lines);
        }
    }
}
