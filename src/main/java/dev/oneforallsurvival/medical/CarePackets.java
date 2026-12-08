package dev.oneforallsurvival.medical;

import dev.oneforallsurvival.phone.social.PacketBounds;
import ichttt.mods.firstaid.api.enums.EnumPlayerPart;
import io.netty.handler.codec.DecoderException;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Supplier;
import javax.annotation.Nullable;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraftforge.network.NetworkEvent;

/**
 * Les paquets du soin ciblé (lot M1, tâche 3), sur le canal du mod : l'ouverture (serveur vers client), le choix de la
 * partie (client vers serveur), l'avancement (serveur vers client). Le client ne fait que demander : le serveur revérifie
 * tout ({@link TreatmentService#choose}). Bornés à la construction, refusés à la lecture au-delà des bornes ; les
 * {@code toString} masquent l'identifiant du patient.
 */
public final class CarePackets {

    /** Borne d'un nom de patient (un nom de joueur en a 16). */
    public static final int MAX_NAME = 64;
    /** Parties d'un corps au plus. */
    public static final int MAX_PARTS = EnumPlayerPart.VALUES.length;
    /** Borne d'une vie de partie envoyée (First Aid en compte quelques dizaines au plus). */
    public static final int MAX_PART_HEALTH = 1024;

    private CarePackets() {}

    private static void writePart(FriendlyByteBuf buf, PartState p) {
        buf.writeByte(p.part().ordinal());
        buf.writeFloat(p.current());
        buf.writeVarInt(p.max());
    }

    private static PartState readPart(FriendlyByteBuf buf) {
        EnumPlayerPart part = PacketBounds.pick(EnumPlayerPart.VALUES, buf.readUnsignedByte(), "partie");
        float current = buf.readFloat();
        int max = buf.readVarInt();
        if (!(current >= 0f && current <= MAX_PART_HEALTH) || max < 0 || max > MAX_PART_HEALTH) {
            throw new DecoderException("partie hors bornes");
        }
        return new PartState(part, current, max);
    }

    private static PartState bounded(PartState p) {
        float current = Float.isFinite(p.current()) ? Math.max(0f, Math.min(MAX_PART_HEALTH, p.current())) : 0f;
        return new PartState(p.part(), current, Math.max(0, Math.min(MAX_PART_HEALTH, p.max())));
    }

    /**
     * Serveur vers client : le soin s'ouvre sur ce patient avec l'objet tenu dans {@code hand}. Le client choisit une
     * partie et répond par {@link Choose}.
     */
    public record Open(UUID patient, String patientName, List<PartState> parts, ResourceLocation item,
            InteractionHand hand, int useTicks) {

        public Open {
            Objects.requireNonNull(patient, "patient");
            Objects.requireNonNull(item, "item");
            Objects.requireNonNull(hand, "hand");
            patientName = PacketBounds.cut(patientName, MAX_NAME);
            parts = PacketBounds.first(parts, MAX_PARTS).stream().map(CarePackets::bounded).toList();
            useTicks = Math.max(0, Math.min(CareItems.MAX_USE_TICKS, useTicks));
        }

        @Override
        public String toString() {
            return "CarePackets.Open[patient=<masqué>, parts=" + parts.size() + ", item=" + item + ", hand=" + hand
                    + ", useTicks=" + useTicks + "]";
        }

        public void encode(FriendlyByteBuf buf) {
            buf.writeUUID(patient);
            buf.writeUtf(patientName, MAX_NAME);
            buf.writeByte(parts.size());
            for (PartState p : parts) {
                writePart(buf, p);
            }
            buf.writeResourceLocation(item);
            buf.writeByte(hand.ordinal());
            buf.writeVarInt(useTicks);
        }

        public static Open decode(FriendlyByteBuf buf) {
            UUID patient = buf.readUUID();
            String name = buf.readUtf(MAX_NAME);
            int n = buf.readUnsignedByte();
            if (n > MAX_PARTS) {
                throw new DecoderException("trop de parties : " + n);
            }
            List<PartState> parts = new ArrayList<>(n);
            for (int i = 0; i < n; i++) {
                parts.add(readPart(buf));
            }
            ResourceLocation item = buf.readResourceLocation();
            InteractionHand hand = PacketBounds.pick(InteractionHand.values(), buf.readUnsignedByte(), "main");
            int useTicks = buf.readVarInt();
            if (useTicks < 0 || useTicks > CareItems.MAX_USE_TICKS) {
                throw new DecoderException("durée hors bornes : " + useTicks);
            }
            return new Open(patient, name, parts, item, hand, useTicks);
        }

        public static void handle(Open packet, Supplier<NetworkEvent.Context> context) {
            context.get().setPacketHandled(true);
            CareClientState.open(packet);
        }
    }

    /**
     * Client vers serveur : la partie choisie pour le soin ouvert sur {@code patient}, avec l'objet tenu dans
     * {@code hand}. Sans partie ({@code part} nul), le soignant renonce : le soin ouvert ou en cours s'arrête.
     */
    public record Choose(UUID patient, @Nullable EnumPlayerPart part, InteractionHand hand, ResourceLocation item) {

        public Choose {
            Objects.requireNonNull(patient, "patient");
            Objects.requireNonNull(hand, "hand");
            Objects.requireNonNull(item, "item");
        }

        /** Le soignant renonce au soin ouvert sur ce patient. */
        public static Choose giveUp(UUID patient, InteractionHand hand, ResourceLocation item) {
            return new Choose(patient, null, hand, item);
        }

        @Override
        public String toString() {
            return "CarePackets.Choose[patient=<masqué>, part=" + part + ", hand=" + hand + ", item=" + item + "]";
        }

        public void encode(FriendlyByteBuf buf) {
            buf.writeUUID(patient);
            buf.writeByte(part == null ? 255 : part.ordinal());
            buf.writeByte(hand.ordinal());
            buf.writeResourceLocation(item);
        }

        public static Choose decode(FriendlyByteBuf buf) {
            UUID patient = buf.readUUID();
            int p = buf.readUnsignedByte();
            EnumPlayerPart part = p == 255 ? null : PacketBounds.pick(EnumPlayerPart.VALUES, p, "partie");
            InteractionHand hand = PacketBounds.pick(InteractionHand.values(), buf.readUnsignedByte(), "main");
            return new Choose(patient, part, hand, buf.readResourceLocation());
        }

        public static void handle(Choose packet, Supplier<NetworkEvent.Context> context) {
            context.get().setPacketHandled(true);
            ServerPlayer sender = context.get().getSender();
            if (sender != null) {
                TreatmentService.receive(sender, packet);
            }
        }
    }

    /** Ce que devient un soin. */
    public enum Status {
        RUNNING, DONE, INTERRUPTED
    }

    /**
     * Serveur vers client : un soin commence ({@link Status#RUNNING}, {@code elapsed} 0), finit ou s'interrompt. Le
     * client anime la barre à partir de {@code total} ; la barre d'action dit aussi l'avancement.
     */
    public record Progress(UUID patient, EnumPlayerPart part, Status status, int elapsed, int total) {

        public Progress {
            Objects.requireNonNull(patient, "patient");
            Objects.requireNonNull(part, "part");
            Objects.requireNonNull(status, "status");
            total = Math.max(0, Math.min(CareItems.MAX_USE_TICKS, total));
            elapsed = Math.max(0, Math.min(total, elapsed));
        }

        @Override
        public String toString() {
            return "CarePackets.Progress[patient=<masqué>, part=" + part + ", status=" + status + ", " + elapsed + "/"
                    + total + "]";
        }

        public void encode(FriendlyByteBuf buf) {
            buf.writeUUID(patient);
            buf.writeByte(part.ordinal());
            buf.writeByte(status.ordinal());
            buf.writeVarInt(elapsed);
            buf.writeVarInt(total);
        }

        public static Progress decode(FriendlyByteBuf buf) {
            UUID patient = buf.readUUID();
            EnumPlayerPart part = PacketBounds.pick(EnumPlayerPart.VALUES, buf.readUnsignedByte(), "partie");
            Status status = PacketBounds.pick(Status.values(), buf.readUnsignedByte(), "état");
            int elapsed = buf.readVarInt();
            int total = buf.readVarInt();
            if (total < 0 || total > CareItems.MAX_USE_TICKS || elapsed < 0 || elapsed > total) {
                throw new DecoderException("avancement hors bornes");
            }
            return new Progress(patient, part, status, elapsed, total);
        }

        public static void handle(Progress packet, Supplier<NetworkEvent.Context> context) {
            context.get().setPacketHandled(true);
            CareClientState.progress(packet);
        }
    }
}
