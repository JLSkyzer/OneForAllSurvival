package dev.oneforallsurvival.medical.record;

import dev.oneforallsurvival.phone.social.PacketBounds;
import io.netty.handler.codec.DecoderException;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

/**
 * Les paquets du dossier médical (lot M3, tâche 7). {@link Open} et {@link Notice} ne partent qu'au médecin (ou à
 * l'équipe) qui a ouvert le dossier ; {@link AddNote}, {@link GiveCopy} et {@link AskPage} viennent du client, qui n'est
 * jamais cru : {@link RecordService} revérifie tout. Bornés à la construction, refusés à la lecture au-delà des bornes ;
 * aucun {@code toString} ne montre de patient, de nom ni de texte. Une ligne voyage sans l'identifiant de son auteur.
 */
public final class RecordPackets {

    /** Lignes par page, la plus récente d'abord. */
    public static final int PAGE = 50;
    /** Borne dure d'une note sur le réseau : la plus grande valeur du réglage {@code recordNoteMax}. */
    public static final int MAX_NOTE = 500;
    public static final int MAX_NAME = 64;
    static final int MAX_KEY = 100;
    static final int MAX_ARGS = 4;

    private RecordPackets() {}

    /**
     * Serveur vers client : une page du dossier.
     *
     * @param name    le nom du patient tel que ce médecin le lit (cagoule : « inconnu masqué ») ; vide pour soi
     * @param total   le nombre de lignes de tout le dossier
     * @param noteMax la longueur d'une note
     * @param refresh vrai : ne met à jour qu'un écran de ce patient resté ouvert, sans en ouvrir un
     * @param lines   les lignes de la page, la plus récente d'abord
     */
    public record Open(UUID patient, String name, boolean self, int total, int page, int pages, int noteMax,
            boolean refresh, List<RecordLine> lines) {

        public Open {
            Objects.requireNonNull(patient, "patient");
            name = PacketBounds.cut(name, MAX_NAME);
            total = Math.max(0, total);
            pages = Math.max(1, pages);
            page = Math.max(0, Math.min(page, pages - 1));
            noteMax = Math.max(0, Math.min(noteMax, MAX_NOTE));
            lines = lines.stream().limit(PAGE).map(RecordPackets::bounded).toList();
        }

        @Override
        public String toString() {
            return "RecordPackets.Open[patient=<masqué>, page=" + page + "/" + pages + ", lignes=" + lines.size() + "]";
        }

        public void encode(FriendlyByteBuf buf) {
            buf.writeUUID(patient);
            buf.writeUtf(name, MAX_NAME);
            buf.writeBoolean(self);
            buf.writeVarInt(total);
            buf.writeVarInt(page);
            buf.writeVarInt(pages);
            buf.writeVarInt(noteMax);
            buf.writeBoolean(refresh);
            buf.writeVarInt(lines.size());
            for (RecordLine l : lines) {
                writeLine(buf, l);
            }
        }

        public static Open decode(FriendlyByteBuf buf) {
            UUID patient = buf.readUUID();
            String name = buf.readUtf(MAX_NAME);
            boolean self = buf.readBoolean();
            int total = buf.readVarInt();
            int page = buf.readVarInt();
            int pages = buf.readVarInt();
            int noteMax = buf.readVarInt();
            boolean refresh = buf.readBoolean();
            int n = buf.readVarInt();
            if (n < 0 || n > PAGE) {
                throw new DecoderException("trop de lignes : " + n);
            }
            List<RecordLine> lines = new ArrayList<>(n);
            for (int i = 0; i < n; i++) {
                lines.add(readLine(buf));
            }
            return new Open(patient, name, self, total, page, pages, noteMax, refresh, lines);
        }

        public static void handle(Open packet, Supplier<NetworkEvent.Context> context) {
            context.get().setPacketHandled(true);
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                    () -> () -> dev.oneforallsurvival.medical.record.client.RecordClient.open(packet));
        }
    }

    /** Serveur vers client : l'issue d'un geste de l'écran (clé de traduction), à montrer sur l'écran de ce patient. */
    public record Notice(UUID patient, String key) {

        public Notice {
            Objects.requireNonNull(patient, "patient");
            key = PacketBounds.cut(key, MAX_KEY);
        }

        @Override
        public String toString() {
            return "RecordPackets.Notice[" + key + "]";
        }

        public void encode(FriendlyByteBuf buf) {
            buf.writeUUID(patient);
            buf.writeUtf(key, MAX_KEY);
        }

        public static Notice decode(FriendlyByteBuf buf) {
            return new Notice(buf.readUUID(), buf.readUtf(MAX_KEY));
        }

        public static void handle(Notice packet, Supplier<NetworkEvent.Context> context) {
            context.get().setPacketHandled(true);
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                    () -> () -> dev.oneforallsurvival.medical.record.client.RecordClient.notice(packet));
        }
    }

    /** Client vers serveur : une note au dossier ouvert. */
    public record AddNote(UUID patient, String text) {

        public AddNote {
            Objects.requireNonNull(patient, "patient");
            text = PacketBounds.cut(text, MAX_NOTE);
        }

        @Override
        public String toString() {
            return "RecordPackets.AddNote[patient=<masqué>, " + text.length() + " caractères]";
        }

        public void encode(FriendlyByteBuf buf) {
            buf.writeUUID(patient);
            buf.writeUtf(text, MAX_NOTE);
        }

        public static AddNote decode(FriendlyByteBuf buf) {
            return new AddNote(buf.readUUID(), buf.readUtf(MAX_NOTE));
        }

        public static void handle(AddNote packet, Supplier<NetworkEvent.Context> context) {
            context.get().setPacketHandled(true);
            ServerPlayer sender = context.get().getSender();
            if (sender != null) {
                RecordService.addNote(sender, packet.patient(), packet.text());
            }
        }
    }

    /** Client vers serveur : remettre au patient du dossier ouvert une copie de celui-ci. */
    public record GiveCopy(UUID patient) {

        public GiveCopy {
            Objects.requireNonNull(patient, "patient");
        }

        @Override
        public String toString() {
            return "RecordPackets.GiveCopy[patient=<masqué>]";
        }

        public void encode(FriendlyByteBuf buf) {
            buf.writeUUID(patient);
        }

        public static GiveCopy decode(FriendlyByteBuf buf) {
            return new GiveCopy(buf.readUUID());
        }

        public static void handle(GiveCopy packet, Supplier<NetworkEvent.Context> context) {
            context.get().setPacketHandled(true);
            ServerPlayer sender = context.get().getSender();
            if (sender != null) {
                RecordService.giveCopy(sender, packet.patient());
            }
        }
    }

    /** Client vers serveur : établir le constat d'agression du patient du dossier ouvert (lot P4). */
    public record GiveReport(UUID patient) {

        public GiveReport {
            Objects.requireNonNull(patient, "patient");
        }

        @Override
        public String toString() {
            return "RecordPackets.GiveReport[patient=<masqué>]";
        }

        public void encode(FriendlyByteBuf buf) {
            buf.writeUUID(patient);
        }

        public static GiveReport decode(FriendlyByteBuf buf) {
            return new GiveReport(buf.readUUID());
        }

        public static void handle(GiveReport packet, Supplier<NetworkEvent.Context> context) {
            context.get().setPacketHandled(true);
            ServerPlayer sender = context.get().getSender();
            if (sender != null) {
                RecordService.giveReport(sender, packet.patient());
            }
        }
    }

    /** Client vers serveur : une autre page du dossier ouvert. */
    public record AskPage(UUID patient, int page) {

        public AskPage {
            Objects.requireNonNull(patient, "patient");
        }

        @Override
        public String toString() {
            return "RecordPackets.AskPage[patient=<masqué>, page=" + page + "]";
        }

        public void encode(FriendlyByteBuf buf) {
            buf.writeUUID(patient);
            buf.writeVarInt(page);
        }

        public static AskPage decode(FriendlyByteBuf buf) {
            return new AskPage(buf.readUUID(), buf.readVarInt());
        }

        public static void handle(AskPage packet, Supplier<NetworkEvent.Context> context) {
            context.get().setPacketHandled(true);
            ServerPlayer sender = context.get().getSender();
            if (sender != null) {
                RecordService.page(sender, packet.patient(), packet.page());
            }
        }
    }

    /** Une ligne telle qu'elle voyage et se copie : bornée, sans l'identifiant de son auteur. */
    static RecordLine bounded(RecordLine l) {
        return new RecordLine(l.gameTime(), l.dayTime(), l.epochMillis(), l.kind(), RecordLine.NOBODY,
                PacketBounds.cut(l.authorName(), MAX_NAME), PacketBounds.cut(l.textKey(), MAX_KEY),
                l.args().stream().limit(MAX_ARGS).map(a -> PacketBounds.cut(a, MAX_NOTE)).toList());
    }

    private static void writeLine(FriendlyByteBuf buf, RecordLine l) {
        buf.writeLong(l.gameTime());
        buf.writeLong(l.dayTime());
        buf.writeLong(l.epochMillis());
        buf.writeEnum(l.kind());
        buf.writeUtf(l.authorName(), MAX_NAME);
        buf.writeUtf(l.textKey(), MAX_KEY);
        buf.writeVarInt(l.args().size());
        for (String a : l.args()) {
            buf.writeUtf(a, MAX_NOTE);
        }
    }

    private static RecordLine readLine(FriendlyByteBuf buf) {
        long gameTime = buf.readLong();
        long dayTime = buf.readLong();
        long epoch = buf.readLong();
        int kind = buf.readVarInt();
        if (kind < 0 || kind >= RecordKind.values().length) {
            throw new DecoderException("genre de ligne inconnu : " + kind);
        }
        String author = buf.readUtf(MAX_NAME);
        String key = buf.readUtf(MAX_KEY);
        int n = buf.readVarInt();
        if (n < 0 || n > MAX_ARGS) {
            throw new DecoderException("trop d'arguments : " + n);
        }
        List<String> args = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            args.add(buf.readUtf(MAX_NOTE));
        }
        return new RecordLine(gameTime, dayTime, epoch, RecordKind.values()[kind], RecordLine.NOBODY, author, key, args);
    }
}
