package dev.oneforallsurvival.phone.call;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.oneforallsurvival.phone.call.PhoneFaceTimePacket.Kind;
import dev.oneforallsurvival.phone.call.PhoneFaceTimePacket.Property;
import io.netty.buffer.Unpooled;
import io.netty.handler.codec.DecoderException;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.FriendlyByteBuf;
import org.junit.jupiter.api.Test;

/**
 * Le paquet FaceTime (lot T4, tâche 8, id 38) : aller-retour, bornes à la construction (jamais un envoi que la lecture
 * refuse) et à la lecture (un paquet trafiqué ne se lit pas), {@code toString} sans nom ni propriété ni signature.
 */
class PhoneFaceTimePacketTest {

    private static final String SIGNATURE_SECRETE = "SIGNATURE-QUI-NE-DOIT-PAS-SORTIR";
    private static final String VALEUR_SECRETE = "eyJ0ZXh0dXJlcyI6IlZBTEVVUi1TRUNSRVRFIn0=";

    private static PhoneFaceTimePacket allerRetour(PhoneFaceTimePacket packet) {
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        try {
            packet.encode(buf);
            PhoneFaceTimePacket out = PhoneFaceTimePacket.decode(buf);
            assertEquals(0, buf.readableBytes(), "octets laissés après la lecture");
            return out;
        } finally {
            buf.release();
        }
    }

    private static void refuse(FriendlyByteBuf buf, String pourquoi) {
        try {
            assertThrows(DecoderException.class, () -> PhoneFaceTimePacket.decode(buf), pourquoi);
        } finally {
            buf.release();
        }
    }

    @Test
    void leProfilEtLaPoseFontLAllerRetour() {
        PhoneFaceTimePacket profil = PhoneFaceTimePacket.profile(42, "Robin",
                List.of(new Property("textures", VALEUR_SECRETE, SIGNATURE_SECRETE),
                        new Property("autre", "v", null)));
        assertEquals(profil, allerRetour(profil));
        PhoneFaceTimePacket pose = PhoneFaceTimePacket.pose(42, -33.5f, 12f, true);
        assertEquals(pose, allerRetour(pose));
        PhoneFaceTimePacket muette = PhoneFaceTimePacket.pose(42, 0f, 0f, false);
        assertEquals(muette, allerRetour(muette));
        PhoneFaceTimePacket sansSkin = PhoneFaceTimePacket.profile(1, "Alex", null);
        assertEquals(sansSkin, allerRetour(sansSkin));
        assertEquals(List.of(), sansSkin.textures());
        assertNull(allerRetour(profil).textures().get(1).signature(), "une propriété sans signature le reste");
    }

    @Test
    void unProfilNePorteQueSonProfilEtUnePoseQueSaPose() {
        PhoneFaceTimePacket profil = new PhoneFaceTimePacket(7, Kind.PROFILE, "Robin",
                List.of(new Property("textures", "v", "s")), 40f, 40f, true);
        assertEquals(0f, profil.headYaw());
        assertEquals(0f, profil.headPitch());
        assertFalse(profil.talking());
        PhoneFaceTimePacket pose = new PhoneFaceTimePacket(7, Kind.POSE, "Robin",
                List.of(new Property("textures", "v", "s")), 40f, 40f, true);
        assertEquals("", pose.name(), "la pose ne redit pas le nom");
        assertEquals(List.of(), pose.textures(), "ni la skin");
    }

    @Test
    void lesAnglesSontFinisEtLimitesALaConstruction() {
        assertEquals(PhoneFaceTimePacket.MAX_YAW, PhoneFaceTimePacket.pose(1, 1e9f, 0f, false).headYaw());
        assertEquals(-PhoneFaceTimePacket.MAX_YAW, PhoneFaceTimePacket.pose(1, -1e9f, 0f, false).headYaw());
        assertEquals(PhoneFaceTimePacket.MAX_PITCH, PhoneFaceTimePacket.pose(1, 0f, 500f, false).headPitch());
        assertEquals(0f, PhoneFaceTimePacket.pose(1, Float.NaN, Float.POSITIVE_INFINITY, false).headYaw());
        assertEquals(0f, PhoneFaceTimePacket.pose(1, Float.NaN, Float.POSITIVE_INFINITY, false).headPitch());
        PhoneFaceTimePacket trafique = PhoneFaceTimePacket.pose(1, 99_999f, -99_999f, true);
        assertEquals(trafique, allerRetour(trafique), "ce qui part se relit");
    }

    @Test
    void auPlusDeuxProprietesEtTailleBornee() {
        List<Property> beaucoup = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            beaucoup.add(new Property("p" + i, "v" + i, "s" + i));
        }
        assertEquals(PhoneFaceTimePacket.MAX_PROPERTIES, PhoneFaceTimePacket.profile(1, "x", beaucoup).textures().size());
        Property enorme = new Property("textures", "v".repeat(PhoneFaceTimePacket.MAX_VALUE + 1), "s");
        Property signeeEnorme = new Property("textures", "v", "s".repeat(PhoneFaceTimePacket.MAX_SIGNATURE + 1));
        Property limite = new Property("textures", "v".repeat(PhoneFaceTimePacket.MAX_VALUE),
                "s".repeat(PhoneFaceTimePacket.MAX_SIGNATURE));
        PhoneFaceTimePacket profil = PhoneFaceTimePacket.profile(1, "n".repeat(500), List.of(enorme, signeeEnorme, limite));
        assertEquals(List.of(limite), profil.textures(), "une propriété trop grosse est écartée, jamais coupée");
        assertEquals(PhoneFaceTimePacket.MAX_NAME, profil.name().length());
        assertEquals(profil, allerRetour(profil), "ce qui part se relit, à la limite exacte");
    }

    @Test
    void unPaquetTrafiqueNeSeLitPas() {
        FriendlyByteBuf genre = new FriendlyByteBuf(Unpooled.buffer());
        genre.writeVarInt(1);
        genre.writeByte(Kind.values().length);
        refuse(genre, "genre inconnu");

        FriendlyByteBuf trop = new FriendlyByteBuf(Unpooled.buffer());
        trop.writeVarInt(1);
        trop.writeByte(Kind.PROFILE.ordinal());
        trop.writeUtf("Robin");
        trop.writeVarInt(PhoneFaceTimePacket.MAX_PROPERTIES + 1);
        refuse(trop, "trop de propriétés");

        FriendlyByteBuf negatif = new FriendlyByteBuf(Unpooled.buffer());
        negatif.writeVarInt(1);
        negatif.writeByte(Kind.PROFILE.ordinal());
        negatif.writeUtf("Robin");
        negatif.writeVarInt(-1);
        refuse(negatif, "nombre de propriétés négatif");

        FriendlyByteBuf valeur = new FriendlyByteBuf(Unpooled.buffer());
        valeur.writeVarInt(1);
        valeur.writeByte(Kind.PROFILE.ordinal());
        valeur.writeUtf("Robin");
        valeur.writeVarInt(1);
        valeur.writeUtf("textures");
        valeur.writeUtf("v".repeat(PhoneFaceTimePacket.MAX_VALUE + 1), 32_767);
        valeur.writeBoolean(false);
        refuse(valeur, "valeur trop longue");

        FriendlyByteBuf signature = new FriendlyByteBuf(Unpooled.buffer());
        signature.writeVarInt(1);
        signature.writeByte(Kind.PROFILE.ordinal());
        signature.writeUtf("Robin");
        signature.writeVarInt(1);
        signature.writeUtf("textures");
        signature.writeUtf("v");
        signature.writeBoolean(true);
        signature.writeUtf("s".repeat(PhoneFaceTimePacket.MAX_SIGNATURE + 1), 32_767);
        refuse(signature, "signature trop longue");

        FriendlyByteBuf nom = new FriendlyByteBuf(Unpooled.buffer());
        nom.writeVarInt(1);
        nom.writeByte(Kind.PROFILE.ordinal());
        nom.writeUtf("n".repeat(PhoneFaceTimePacket.MAX_NAME + 1), 32_767);
        refuse(nom, "nom trop long");
    }

    /** Un angle trafiqué (non-nombre, énorme) qui franchit la lecture est ramené dans les bornes. */
    @Test
    void unAngleTrafiqueEstRamene() {
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        buf.writeVarInt(3);
        buf.writeByte(Kind.POSE.ordinal());
        buf.writeFloat(Float.NaN);
        buf.writeFloat(1e30f);
        buf.writeBoolean(true);
        try {
            PhoneFaceTimePacket lu = PhoneFaceTimePacket.decode(buf);
            assertEquals(0f, lu.headYaw());
            assertEquals(PhoneFaceTimePacket.MAX_PITCH, lu.headPitch());
            assertTrue(lu.talking());
        } finally {
            buf.release();
        }
    }

    @Test
    void leToStringNeMontreNiNomNiSkinNiSignature() {
        PhoneFaceTimePacket profil = PhoneFaceTimePacket.profile(42, "Robin",
                List.of(new Property("textures", VALEUR_SECRETE, SIGNATURE_SECRETE)));
        String texte = profil + " " + profil.textures() + " " + profil.textures().get(0);
        for (String secret : new String[] {"Robin", VALEUR_SECRETE, SIGNATURE_SECRETE, "textures"}) {
            assertFalse(texte.contains(secret), secret + " dans " + texte);
        }
        assertTrue(texte.contains("42") && texte.contains("PROFILE"), texte);
        String pose = PhoneFaceTimePacket.pose(42, 12f, -7f, true).toString();
        assertFalse(pose.contains("12") && pose.contains("-7"), "pas d'angle dans un journal : " + pose);
        assertTrue(pose.contains("POSE"), pose);
    }
}
