package dev.oneforallsurvival.medical;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.oneforallsurvival.medical.Diagnosis.EffectLine;
import dev.oneforallsurvival.medical.Diagnosis.WoundLine;
import ichttt.mods.firstaid.api.enums.EnumPlayerPart;
import io.netty.buffer.Unpooled;
import io.netty.handler.codec.DecoderException;
import java.util.ArrayList;
import java.util.List;
import java.util.OptionalInt;
import java.util.UUID;
import net.minecraft.network.FriendlyByteBuf;
import org.junit.jupiter.api.Test;

/** Lot M2, tâche 7 : le paquet de la fiche du médecin se relit tel quel, et refuse ce qui sort des bornes. */
class DiagnosisPacketTest {

    private static DiagnosisPacket paquet(Diagnosis d) {
        return new DiagnosisPacket(new UUID(1, 2), "Robin", d);
    }

    private static List<PartState> parts() {
        List<PartState> out = new ArrayList<>();
        for (EnumPlayerPart p : EnumPlayerPart.VALUES) {
            out.add(new PartState(p, 1.5f, 4));
        }
        return out;
    }

    private static DiagnosisPacket relu(DiagnosisPacket p) {
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        p.encode(buf);
        DiagnosisPacket back = DiagnosisPacket.decode(buf);
        assertEquals(0, buf.readableBytes(), "tout est lu");
        return back;
    }

    @Test
    void uneFicheCompleteSeRelitTelleQuelle() {
        Diagnosis d = Diagnosis.forDoctor(parts(), true, 4321, 987,
                List.of(new EffectLine("effect.minecraft.speed", 1, 90), new EffectLine("effect.minecraft.glowing", 0, -1)),
                List.of(new WoundLine(EnumPlayerPart.LEFT_LEG, WoundKind.FRACTURE, FractureRules.CAST, 750, 2, 0),
                        new WoundLine(EnumPlayerPart.BODY, WoundKind.INFECTION, 1, 0, 1, 3)));
        assertEquals(paquet(d), relu(paquet(d)));
    }

    @Test
    void laNatureDuDernierCoupSeRelit() {
        Diagnosis d = Diagnosis.forDoctor(parts(), false, -1, 0, List.of(), List.of(),
                java.util.Optional.of(new Diagnosis.Blow(WoundNature.SLASHING, 185)));
        DiagnosisPacket back = relu(paquet(d));
        assertEquals(WoundNature.SLASHING, back.diagnosis().lastBlow().orElseThrow().nature());
        assertEquals(185, back.diagnosis().lastBlow().orElseThrow().ageSeconds());
        assertEquals(paquet(d), back);
    }

    @Test
    void sansDernierCoupLaFicheNEnPorteAucun() {
        Diagnosis d = Diagnosis.forDoctor(parts(), false, -1, 0, List.of(), List.of());
        assertTrue(relu(paquet(d)).diagnosis().lastBlow().isEmpty());
    }

    @Test
    void unJoueurSainSansEffetSeRelitTelQuel() {
        Diagnosis d = Diagnosis.forDoctor(parts(), false, -1, 0, List.of(), List.of());
        DiagnosisPacket back = relu(paquet(d));
        assertEquals(OptionalInt.empty(), back.diagnosis().downedSeconds());
        assertEquals(OptionalInt.empty(), back.diagnosis().convalescenceSeconds());
        assertFalse(back.diagnosis().wounded());
        assertEquals(paquet(d), back);
    }

    @Test
    void zeroSecondeNEstPasUnTempsAbsent() {
        Diagnosis d = Diagnosis.forDoctor(parts(), false, 0, 0, List.of(), List.of());
        assertEquals(OptionalInt.of(0), relu(paquet(d)).diagnosis().downedSeconds());
    }

    @Test
    void unNomTropLongEstCoupeEtLeToStringMasque() {
        DiagnosisPacket p = new DiagnosisPacket(UUID.randomUUID(), "x".repeat(200),
                Diagnosis.forDoctor(parts(), false, -1, 0, List.of(), List.of()));
        assertEquals(DiagnosisPacket.MAX_NAME, p.name().length());
        assertFalse(p.toString().contains(p.patient().toString()));
        assertFalse(p.toString().contains("xxx"));
    }

    @Test
    void laLectureRefuseTropDEffetsEtUneDureeHorsBornes() {
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        buf.writeUUID(UUID.randomUUID());
        buf.writeUtf("a", 64);
        buf.writeVarInt(0);
        buf.writeBoolean(false);
        buf.writeVarInt(0);
        buf.writeVarInt(0);
        buf.writeVarInt(Diagnosis.MAX_EFFECTS + 1);
        assertThrows(DecoderException.class, () -> DiagnosisPacket.decode(buf));

        FriendlyByteBuf duree = new FriendlyByteBuf(Unpooled.buffer());
        duree.writeUUID(UUID.randomUUID());
        duree.writeUtf("a", 64);
        duree.writeVarInt(0);
        duree.writeBoolean(false);
        duree.writeVarInt(Diagnosis.MAX_SECONDS + 5);
        assertThrows(DecoderException.class, () -> DiagnosisPacket.decode(duree));
    }

    @Test
    void laLectureRefuseTropDeBlessuresEtUneBlessureInconnue() {
        for (int[] cas : new int[][] {{Diagnosis.MAX_WOUNDS + 1, 0, 0}, {1, 8, 0}, {1, 0, 9}}) {
            FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
            buf.writeUUID(UUID.randomUUID());
            buf.writeUtf("a", 64);
            buf.writeVarInt(0);
            buf.writeBoolean(false);
            buf.writeVarInt(0);
            buf.writeVarInt(0);
            buf.writeVarInt(0);
            buf.writeVarInt(cas[0]);
            buf.writeByte(cas[1]);
            buf.writeByte(cas[2]);
            buf.writeByte(0);
            buf.writeVarInt(0);
            buf.writeByte(0);
            buf.writeByte(0);
            assertThrows(DecoderException.class, () -> DiagnosisPacket.decode(buf));
        }
    }
}
