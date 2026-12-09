package dev.oneforallsurvival.medical;

import dev.oneforallsurvival.medical.Diagnosis.EffectLine;
import dev.oneforallsurvival.phone.social.PacketBounds;
import io.netty.handler.codec.DecoderException;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.OptionalInt;
import java.util.UUID;
import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

/**
 * Serveur vers client : la fiche du stéthoscope d'un médecin (lot M2, tâche 7). Envoyée au médecin seul : les autres lisent
 * une ligne en barre d'action et ne reçoivent jamais ce paquet. Le client n'affiche que ce qu'il reçoit (écran en lecture
 * seule). Bornée à la construction, refusée à la lecture au-delà des bornes ; le {@code toString} masque identifiant et nom.
 *
 * @param patient   le joueur ausculté
 * @param name      son nom tel que le médecin le lit (Tab, cagoule)
 * @param diagnosis la fiche
 */
public record DiagnosisPacket(UUID patient, String name, Diagnosis diagnosis) {

    public static final int MAX_NAME = CarePackets.MAX_NAME;

    public DiagnosisPacket {
        Objects.requireNonNull(patient, "patient");
        Objects.requireNonNull(diagnosis, "diagnosis");
        name = PacketBounds.cut(name, MAX_NAME);
    }

    @Override
    public String toString() {
        return "DiagnosisPacket[patient=<masqué>, name=<masqué>, parts=" + diagnosis.parts().size() + "]";
    }

    private static int shifted(OptionalInt seconds) {
        return seconds.isPresent() ? seconds.getAsInt() + 1 : 0;
    }

    private static OptionalInt unshifted(int value, String what) {
        if (value < 0 || value > Diagnosis.MAX_SECONDS + 1) {
            throw new DecoderException(what + " hors bornes : " + value);
        }
        return value == 0 ? OptionalInt.empty() : OptionalInt.of(value - 1);
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeUUID(patient);
        buf.writeUtf(name, MAX_NAME);
        Diagnosis d = diagnosis;
        buf.writeVarInt(d.parts().size());
        for (PartState p : d.parts()) {
            CarePackets.writePart(buf, CarePackets.bounded(p));
        }
        buf.writeBoolean(d.wounded());
        buf.writeVarInt(shifted(d.downedSeconds()));
        buf.writeVarInt(shifted(d.convalescenceSeconds()));
        buf.writeVarInt(d.effects().size());
        for (EffectLine e : d.effects()) {
            buf.writeUtf(e.key(), Diagnosis.MAX_KEY);
            buf.writeVarInt(e.amplifier());
            buf.writeVarInt(e.seconds() + 1);
        }
    }

    public static DiagnosisPacket decode(FriendlyByteBuf buf) {
        UUID patient = buf.readUUID();
        String name = buf.readUtf(MAX_NAME);
        int n = buf.readVarInt();
        if (n < 0 || n > CarePackets.MAX_PARTS) {
            throw new DecoderException("trop de parties : " + n);
        }
        List<PartState> parts = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            parts.add(CarePackets.readPart(buf));
        }
        boolean wounded = buf.readBoolean();
        OptionalInt downed = unshifted(buf.readVarInt(), "temps à terre");
        OptionalInt convalescence = unshifted(buf.readVarInt(), "convalescence");
        int count = buf.readVarInt();
        if (count < 0 || count > Diagnosis.MAX_EFFECTS) {
            throw new DecoderException("trop d'effets : " + count);
        }
        List<EffectLine> effects = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            String key = buf.readUtf(Diagnosis.MAX_KEY);
            int amplifier = buf.readVarInt();
            int seconds = buf.readVarInt() - 1;
            if (amplifier < 0 || amplifier > Diagnosis.MAX_AMPLIFIER || seconds < Diagnosis.INFINITE
                    || seconds > Diagnosis.MAX_SECONDS) {
                throw new DecoderException("effet hors bornes");
            }
            effects.add(new EffectLine(key, amplifier, seconds));
        }
        return new DiagnosisPacket(patient, name, new Diagnosis(parts, wounded, downed, convalescence, effects));
    }

    public static void handle(DiagnosisPacket packet, Supplier<NetworkEvent.Context> context) {
        context.get().setPacketHandled(true);
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> dev.oneforallsurvival.medical.client.DiagnosisClient.open(packet));
    }
}
