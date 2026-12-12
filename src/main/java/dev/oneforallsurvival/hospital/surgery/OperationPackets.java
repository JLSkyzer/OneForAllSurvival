package dev.oneforallsurvival.hospital.surgery;

import dev.oneforallsurvival.bench.BenchNetwork;
import dev.oneforallsurvival.phone.social.PacketBounds;
import io.netty.handler.codec.DecoderException;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;

/**
 * Les paquets de l'opération (lot M5, tâche 9), identifiants 68 à 71. La suite des instruments ne part qu'au médecin
 * (Q1) ; le patient ne reçoit que la proposition, et sa réponse est la seule chose que le serveur attend de lui.
 */
public final class OperationPackets {

    private static final int MAX_STEPS = 32;
    private static final int MAX_NAME = 64;
    private static final int MAX_KEY = 128;

    private OperationPackets() {}

    public static void register() {
        BenchNetwork.CHANNEL.messageBuilder(Offer.class, BenchNetwork.ID_OPERATION_OFFER, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(Offer::encode).decoder(Offer::decode).consumerMainThread(Offer::handle).add();
        BenchNetwork.CHANNEL
                .messageBuilder(Consent.class, BenchNetwork.ID_OPERATION_CONSENT, NetworkDirection.PLAY_TO_SERVER)
                .encoder(Consent::encode).decoder(Consent::decode).consumerMainThread(Consent::handle).add();
        BenchNetwork.CHANNEL.messageBuilder(Step.class, BenchNetwork.ID_OPERATION_STEP, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(Step::encode).decoder(Step::decode).consumerMainThread(Step::handle).add();
        BenchNetwork.CHANNEL.messageBuilder(State.class, BenchNetwork.ID_OPERATION_STATE, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(State::encode).decoder(State::decode).consumerMainThread(State::handle).add();
    }

    /**
     * Serveur vers patient : « {@code doctor} propose une opération, accepter ? ». {@code seconds} est le temps pour
     * répondre ; zéro retire la proposition (expirée ou devenue impossible).
     */
    public record Offer(String doctor, String typeKey, int seconds) {

        public Offer {
            doctor = PacketBounds.cut(doctor, MAX_NAME);
            typeKey = PacketBounds.cut(typeKey, MAX_KEY);
            seconds = Math.max(0, seconds);
        }

        public void encode(FriendlyByteBuf buf) {
            buf.writeUtf(doctor, MAX_NAME);
            buf.writeUtf(typeKey, MAX_KEY);
            buf.writeVarInt(seconds);
        }

        public static Offer decode(FriendlyByteBuf buf) {
            return new Offer(buf.readUtf(MAX_NAME), buf.readUtf(MAX_KEY), buf.readVarInt());
        }

        public static void handle(Offer packet, Supplier<NetworkEvent.Context> context) {
            context.get().setPacketHandled(true);
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                    () -> () -> dev.oneforallsurvival.hospital.client.OperationClient.offer(packet));
        }
    }

    /** Patient vers serveur : il accepte, ou refuse, la proposition en cours. */
    public record Consent(boolean accepted) {

        public void encode(FriendlyByteBuf buf) {
            buf.writeBoolean(accepted);
        }

        public static Consent decode(FriendlyByteBuf buf) {
            return new Consent(buf.readBoolean());
        }

        public static void handle(Consent packet, Supplier<NetworkEvent.Context> context) {
            NetworkEvent.Context ctx = context.get();
            ctx.setPacketHandled(true);
            if (ctx.getSender() != null) {
                OperationService.consent(ctx.getSender(), packet.accepted());
            }
        }
    }

    /** Serveur vers médecin : le résultat d'un instrument présenté à l'étape {@code index} (à compter de zéro). */
    public record Step(int index, OperationRules.StepResult result, ResourceLocation instrument) {

        public void encode(FriendlyByteBuf buf) {
            buf.writeVarInt(index);
            buf.writeByte(result.ordinal());
            buf.writeResourceLocation(instrument);
        }

        public static Step decode(FriendlyByteBuf buf) {
            int index = buf.readVarInt();
            OperationRules.StepResult result = PacketBounds.pick(OperationRules.StepResult.values(),
                    buf.readUnsignedByte(), "résultat d'étape");
            return new Step(index, result, buf.readResourceLocation());
        }

        public static void handle(Step packet, Supplier<NetworkEvent.Context> context) {
            context.get().setPacketHandled(true);
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                    () -> () -> dev.oneforallsurvival.hospital.client.OperationClient.step(packet));
        }
    }

    /**
     * Serveur vers médecin : la fiche entière. {@code active} faux : l'opération est finie ou abandonnée (le reste est
     * vide) ; {@code show} : le médecin vient de la demander (ou de commencer), l'écran s'ouvre ; sinon il se met à jour.
     * {@code done} compte les étapes faites, la suivante à faire est {@code steps.get(done)}.
     */
    public record State(boolean active, boolean show, String typeKey, String patient, List<ResourceLocation> steps,
            int done, boolean suspended, int mistakes) {

        public State {
            typeKey = PacketBounds.cut(typeKey, MAX_KEY);
            patient = PacketBounds.cut(patient, MAX_NAME);
            steps = PacketBounds.first(steps, MAX_STEPS);
            done = Math.max(0, done);
            mistakes = Math.max(0, mistakes);
        }

        public static State closed() {
            return new State(false, false, "", "", List.of(), 0, false, 0);
        }

        public void encode(FriendlyByteBuf buf) {
            buf.writeBoolean(active);
            buf.writeBoolean(show);
            buf.writeUtf(typeKey, MAX_KEY);
            buf.writeUtf(patient, MAX_NAME);
            buf.writeVarInt(steps.size());
            steps.forEach(buf::writeResourceLocation);
            buf.writeVarInt(done);
            buf.writeBoolean(suspended);
            buf.writeVarInt(mistakes);
        }

        public static State decode(FriendlyByteBuf buf) {
            boolean active = buf.readBoolean();
            boolean show = buf.readBoolean();
            String typeKey = buf.readUtf(MAX_KEY);
            String patient = buf.readUtf(MAX_NAME);
            int n = buf.readVarInt();
            if (n < 0 || n > MAX_STEPS) {
                throw new DecoderException("trop d'étapes : " + n);
            }
            List<ResourceLocation> steps = new ArrayList<>(n);
            for (int i = 0; i < n; i++) {
                steps.add(buf.readResourceLocation());
            }
            return new State(active, show, typeKey, patient, steps, buf.readVarInt(), buf.readBoolean(),
                    buf.readVarInt());
        }

        public static void handle(State packet, Supplier<NetworkEvent.Context> context) {
            context.get().setPacketHandled(true);
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                    () -> () -> dev.oneforallsurvival.hospital.client.OperationClient.state(packet));
        }
    }
}
