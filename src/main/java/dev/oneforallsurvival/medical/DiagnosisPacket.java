package dev.oneforallsurvival.medical;

import dev.oneforallsurvival.medical.Diagnosis.EffectLine;
import dev.oneforallsurvival.medical.Diagnosis.WoundLine;
import dev.oneforallsurvival.phone.social.PacketBounds;
import ichttt.mods.firstaid.api.enums.EnumPlayerPart;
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
        buf.writeVarInt(d.wounds().size());
        for (WoundLine w : d.wounds()) {
            buf.writeByte(w.part().ordinal());
            buf.writeByte(w.kind().ordinal());
            buf.writeByte(w.state());
            buf.writeVarInt(w.seconds());
            buf.writeByte(w.doses());
            buf.writeByte(w.needed());
        }
        buf.writeBoolean(d.lastBlow().isPresent());
        d.lastBlow().ifPresent(b -> {
            buf.writeByte(b.nature().ordinal());
            buf.writeVarInt(b.ageSeconds());
        });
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
        int lines = buf.readVarInt();
        if (lines < 0 || lines > Diagnosis.MAX_WOUNDS) {
            throw new DecoderException("trop de blessures : " + lines);
        }
        List<WoundLine> wounds = new ArrayList<>(lines);
        for (int i = 0; i < lines; i++) {
            EnumPlayerPart part = PacketBounds.pick(EnumPlayerPart.VALUES, buf.readUnsignedByte(), "partie");
            WoundKind kind = PacketBounds.pick(WoundKind.values(), buf.readUnsignedByte(), "blessure");
            int state = buf.readUnsignedByte();
            int seconds = buf.readVarInt();
            int doses = buf.readUnsignedByte();
            int needed = buf.readUnsignedByte();
            if (seconds < 0 || seconds > Diagnosis.MAX_SECONDS || doses > Diagnosis.MAX_WOUND_DOSES
                    || needed > Diagnosis.MAX_WOUND_DOSES) {
                throw new DecoderException("blessure hors bornes");
            }
            wounds.add(new WoundLine(part, kind, state, seconds, doses, needed));
        }
        java.util.Optional<Diagnosis.Blow> blow = java.util.Optional.empty();
        if (buf.readBoolean()) {
            WoundNature nature = PacketBounds.pick(WoundNature.values(), buf.readUnsignedByte(), "nature");
            int age = buf.readVarInt();
            if (age < 0 || age > Diagnosis.MAX_SECONDS) {
                throw new DecoderException("âge du coup hors bornes");
            }
            blow = java.util.Optional.of(new Diagnosis.Blow(nature, age));
        }
        return new DiagnosisPacket(patient, name,
                new Diagnosis(parts, wounded, downed, convalescence, effects, wounds, blow));
    }

    public static void handle(DiagnosisPacket packet, Supplier<NetworkEvent.Context> context) {
        context.get().setPacketHandled(true);
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> dev.oneforallsurvival.medical.client.DiagnosisClient.open(packet));
    }
}
