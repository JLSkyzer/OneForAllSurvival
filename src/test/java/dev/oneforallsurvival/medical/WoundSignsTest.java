package dev.oneforallsurvival.medical;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import ichttt.mods.firstaid.api.enums.EnumPlayerPart;
import io.netty.buffer.Unpooled;
import io.netty.handler.codec.DecoderException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import org.junit.jupiter.api.Test;

/** Lot M4, tâche 8 : ce qui se voit sur un blessé, et les deux paquets qui le portent au client. */
class WoundSignsTest {

    private static Wound plaie(EnumPlayerPart p, WoundKind k, int a, int b) {
        return new Wound(p, k, 0, a, b);
    }

    @Test
    void leSangEtLeGarrotSeVoient() {
        long signes = WoundSigns.pack(List.of(plaie(EnumPlayerPart.LEFT_ARM, WoundKind.BLEED_SEVERE, 0, 0),
                plaie(EnumPlayerPart.RIGHT_LEG, WoundKind.BLEED_LIGHT, 0, BleedingRules.TOURNIQUET)));
        assertEquals(WoundSigns.BLEEDING, WoundSigns.at(signes, EnumPlayerPart.LEFT_ARM));
        assertEquals(WoundSigns.TOURNIQUET, WoundSigns.at(signes, EnumPlayerPart.RIGHT_LEG));
        assertTrue(WoundSigns.bleeding(signes));
        assertFalse(WoundSigns.limping(signes));
    }

    @Test
    void uneFractureConnueSeVoitAvecSonAttelleOuSonPlatre() {
        long signes = WoundSigns.pack(List.of(
                plaie(EnumPlayerPart.LEFT_ARM, WoundKind.FRACTURE, FractureRules.SPLINTED, 0),
                plaie(EnumPlayerPart.RIGHT_FOOT, WoundKind.FRACTURE, FractureRules.CAST | FractureRules.SPLINTED, 0)));
        assertEquals(WoundSigns.FRACTURE | WoundSigns.SPLINT, WoundSigns.at(signes, EnumPlayerPart.LEFT_ARM));
        assertEquals(WoundSigns.FRACTURE | WoundSigns.CAST, WoundSigns.at(signes, EnumPlayerPart.RIGHT_FOOT));
        assertTrue(WoundSigns.limping(signes), "un pied cassé fait boiter");
        assertFalse(WoundSigns.limping(WoundSigns.pack(
                List.of(plaie(EnumPlayerPart.LEFT_ARM, WoundKind.FRACTURE, 0, 0)))), "pas un bras");
    }

    @Test
    void niLaFractureCacheeNiLInfectionNeSortent() {
        List<Wound> tout = new ArrayList<>();
        for (EnumPlayerPart p : EnumPlayerPart.VALUES) {
            tout.add(plaie(p, WoundKind.FRACTURE, FractureRules.HIDDEN | FractureRules.SPLINTED, 0));
            tout.add(plaie(p, WoundKind.INFECTION, 100, InfectionRules.State.fresh().b()));
        }
        assertEquals(0L, WoundSigns.pack(tout));
    }

    @Test
    void lOuvertureDuSoinPorteLesSignesEtRefuseDesBitsInconnus() {
        long signes = WoundSigns.pack(List.of(plaie(EnumPlayerPart.RIGHT_FOOT, WoundKind.FRACTURE, 0, 0),
                plaie(EnumPlayerPart.HEAD, WoundKind.BLEED_INTERNAL, 0, 0)));
        CarePackets.Open ouverture = new CarePackets.Open(new UUID(1, 2), "Robin", List.of(),
                new ResourceLocation("a", "b"), InteractionHand.MAIN_HAND, 40, true, 0, signes);
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        ouverture.encode(buf);
        assertEquals(ouverture, CarePackets.Open.decode(buf));
        assertEquals(0, buf.readableBytes());

        FriendlyByteBuf faux = new FriendlyByteBuf(Unpooled.buffer());
        ouverture.encode(faux);
        faux.writerIndex(faux.writerIndex() - varLong(signes));
        faux.writeVarLong(1L << 41);
        assertThrows(DecoderException.class, () -> CarePackets.Open.decode(faux));
    }

    private static int varLong(long v) {
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        buf.writeVarLong(v);
        return buf.readableBytes();
    }

    @Test
    void lesFamillesDesPilulesSeRelisentEtSontBornees() {
        Map<ResourceLocation, PillRules.Family> familles = new LinkedHashMap<>();
        familles.put(new ResourceLocation("hospitals", "red_pill"), PillRules.Family.ANTIBIOTIC);
        familles.put(new ResourceLocation("hospitals", "blue_pill"), PillRules.Family.OPIOID);
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        new PillFamiliesPacket(familles, true).encode(buf);
        PillFamiliesPacket lu = PillFamiliesPacket.decode(buf);
        assertEquals(familles, lu.families());
        assertTrue(lu.keepOriginal());
        assertEquals(0, buf.readableBytes());

        FriendlyByteBuf trop = new FriendlyByteBuf(Unpooled.buffer());
        trop.writeVarInt(PillFamiliesPacket.MAX + 1);
        assertThrows(DecoderException.class, () -> PillFamiliesPacket.decode(trop));
    }
}
