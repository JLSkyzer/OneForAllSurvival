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
    /** Réglages de l'onglet Taxes : les six réglages et les motifs d'amende. */
    int MAX_SETTINGS = 6 + dev.oneforallsurvival.townhall.TownFines.MAX_MOTIFS;
    /** Fournisseurs et opérateurs d'une page de l'onglet Réseaux. */
    int NETWORKS_PER_PAGE = 4;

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
            case TAXES -> Taxes.read(buf);
            case NETWORKS -> Networks.read(buf);
            case WARRANTS -> Mandates.read(buf);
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

    /**
     * Un réglage de l'onglet Taxes.
     *
     * @param action le geste qui le change
     * @param target l'identifiant du motif pour une amende, vide sinon
     * @param label le libellé du motif pour une amende ; la tranche de FE pour le plafond du courant ; vide sinon
     * @param now ce qui est en vigueur (un pourcentage, ou des cuivres)
     * @param next ce qui s'appliquera demain à minuit, -1 sans changement annoncé
     * @param max la borne haute que le serveur acceptera
     */
    record Setting(DeskAction action, String target, String label, long now, long next, long max) {
        public Setting {
            target = clip(target, TITLE_LENGTH);
            label = clip(label, TITLE_LENGTH);
        }

        /** La valeur à laquelle un nouveau changement se compare : celle de demain si elle est déjà annoncée. */
        public long effective() {
            return next < 0L ? now : next;
        }

        private static void writeAll(FriendlyByteBuf buf, List<Setting> settings) {
            buf.writeVarInt(settings.size());
            for (Setting s : settings) {
                buf.writeEnum(s.action());
                buf.writeUtf(s.target(), TITLE_LENGTH);
                buf.writeUtf(s.label(), TITLE_LENGTH);
                buf.writeVarLong(s.now());
                buf.writeVarLong(s.next());
                buf.writeVarLong(s.max());
            }
        }

        private static List<Setting> readAll(FriendlyByteBuf buf, int max) {
            int size = count(buf, max);
            java.util.ArrayList<Setting> settings = new java.util.ArrayList<>(size);
            for (int i = 0; i < size; i++) {
                settings.add(new Setting(buf.readEnum(DeskAction.class), buf.readUtf(TITLE_LENGTH),
                        buf.readUtf(TITLE_LENGTH), buf.readVarLong(), buf.readVarLong(), buf.readVarLong()));
            }
            return settings;
        }
    }

    /** L'onglet Taxes. */
    record Taxes(List<Setting> settings) implements TownDeskView {
        public Taxes {
            settings = first(settings, MAX_SETTINGS);
        }

        @Override
        public DeskTab tab() {
            return DeskTab.TAXES;
        }

        @Override
        public void write(FriendlyByteBuf buf) {
            Setting.writeAll(buf, settings);
        }

        private static Taxes read(FriendlyByteBuf buf) {
            return new Taxes(Setting.readAll(buf, MAX_SETTINGS));
        }
    }

    /**
     * Un fournisseur d'électricité ({@code power}) ou un opérateur téléphonique.
     *
     * @param founder le nom de son fondateur
     * @param clients compteurs raccordés, ceux où le courant passe (courant), ou cartes SIM actives (téléphone)
     * @param pending les compteurs qui attendent ou sont coupés (courant), ou les demandes de carte (téléphone)
     * @param antennas antennes posées (téléphone), 0 pour le courant
     * @param till la valeur de sa caisse, versée au fondateur s'il est supprimé
     * @param price le prix du courant, ou le forfait par jour
     * @param nextPrice celui de demain après plafond, -1 sans changement
     * @param subscription l'abonnement (courant), -1 pour le téléphone
     * @param nextSubscription celui de demain, -1 sans changement
     */
    record Network(boolean power, String name, String founder, int clients, int pending, int antennas, long till, long price,
            long nextPrice, long subscription, long nextSubscription) {
        public Network {
            name = clip(name, TITLE_LENGTH);
            founder = clip(founder, NAME_LENGTH);
        }
    }

    /**
     * L'onglet Réseaux, une page.
     *
     * @param total le nombre de fournisseurs et d'opérateurs, toutes pages confondues
     * @param priceUnit la tranche de FE à laquelle les prix du courant se rapportent
     * @param priceMax le plafond de demain du courant ; {@code subscriptionMax} celui de l'abonnement
     * @param tariffMax le plafond de demain du forfait
     * @param caps les deux plafonds que le maire règle de là (courant, forfait), comme à l'onglet Taxes
     */
    record Networks(int total, long priceUnit, long priceMax, long subscriptionMax, long tariffMax,
            List<Setting> caps, List<Network> entries) implements TownDeskView {
        public Networks {
            caps = first(caps, 2);
            entries = first(entries, NETWORKS_PER_PAGE);
        }

        /**
         * La clé de l'en-tête des plafonds : {@code priceMax} et {@code tariffMax} sont ceux de demain, à dire tel quel
         * dès qu'un des deux a un changement annoncé.
         */
        public String capsKey() {
            boolean pending = caps.stream().anyMatch(s -> s.next() >= 0L);
            return "gui.oneforallsurvival.desk.networks." + (pending ? "caps_next" : "caps");
        }

        @Override
        public DeskTab tab() {
            return DeskTab.NETWORKS;
        }

        @Override
        public void write(FriendlyByteBuf buf) {
            buf.writeVarInt(total);
            buf.writeVarLong(priceUnit);
            buf.writeVarLong(priceMax);
            buf.writeVarLong(subscriptionMax);
            buf.writeVarLong(tariffMax);
            Setting.writeAll(buf, caps);
            buf.writeVarInt(entries.size());
            for (Network n : entries) {
                buf.writeBoolean(n.power());
                buf.writeUtf(n.name(), TITLE_LENGTH);
                buf.writeUtf(n.founder(), NAME_LENGTH);
                buf.writeVarInt(n.clients());
                buf.writeVarInt(n.pending());
                buf.writeVarInt(n.antennas());
                buf.writeVarLong(n.till());
                buf.writeVarLong(n.price());
                buf.writeVarLong(n.nextPrice());
                buf.writeVarLong(n.subscription());
                buf.writeVarLong(n.nextSubscription());
            }
        }

        private static Networks read(FriendlyByteBuf buf) {
            int total = buf.readVarInt();
            long priceUnit = buf.readVarLong();
            long priceMax = buf.readVarLong();
            long subscriptionMax = buf.readVarLong();
            long tariffMax = buf.readVarLong();
            List<Setting> caps = Setting.readAll(buf, 2);
            int size = count(buf, NETWORKS_PER_PAGE);
            java.util.ArrayList<Network> entries = new java.util.ArrayList<>(size);
            for (int i = 0; i < size; i++) {
                entries.add(new Network(buf.readBoolean(), buf.readUtf(TITLE_LENGTH), buf.readUtf(NAME_LENGTH),
                        buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readVarLong(), buf.readVarLong(), buf.readVarLong(),
                        buf.readVarLong(), buf.readVarLong()));
            }
            return new Networks(total, priceUnit, priceMax, subscriptionMax, tariffMax, caps, entries);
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

    /** Un mandat en cours, tel que le bureau le montre. */
    record Mandate(int id, boolean zone, String target, int minutesLeft, String reason) {
        public Mandate {
            target = clip(target, NAME_LENGTH * 2);
            reason = clip(reason, REASON_LENGTH);
        }
    }

    /** L'onglet Mandats : la durée d'un mandat neuf et les mandats en cours. */
    record Mandates(int minutes, List<Mandate> entries) implements TownDeskView {
        public Mandates {
            entries = first(entries, dev.oneforallsurvival.police.warrant.WarrantRules.MAX_ACTIVE);
        }

        @Override
        public DeskTab tab() {
            return DeskTab.WARRANTS;
        }

        @Override
        public void write(FriendlyByteBuf buf) {
            buf.writeVarInt(minutes);
            buf.writeVarInt(entries.size());
            for (Mandate m : entries) {
                buf.writeVarInt(m.id());
                buf.writeBoolean(m.zone());
                buf.writeUtf(m.target(), NAME_LENGTH * 2);
                buf.writeVarInt(m.minutesLeft());
                buf.writeUtf(m.reason(), REASON_LENGTH);
            }
        }

        private static Mandates read(FriendlyByteBuf buf) {
            int minutes = buf.readVarInt();
            int size = count(buf, dev.oneforallsurvival.police.warrant.WarrantRules.MAX_ACTIVE);
            java.util.ArrayList<Mandate> entries = new java.util.ArrayList<>(size);
            for (int i = 0; i < size; i++) {
                entries.add(new Mandate(buf.readVarInt(), buf.readBoolean(), buf.readUtf(NAME_LENGTH * 2),
                        buf.readVarInt(), buf.readUtf(REASON_LENGTH)));
            }
            return new Mandates(minutes, entries);
        }
    }
}
