package dev.oneforallsurvival.phone.photo;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.oneforallsurvival.phone.photo.PhoneMediaUploadPacket.Part;
import io.netty.buffer.Unpooled;
import io.netty.handler.codec.DecoderException;
import java.util.List;
import java.util.UUID;
import net.minecraft.network.FriendlyByteBuf;
import org.junit.jupiter.api.Test;

/**
 * Les deux paquets des photos (lot T4, tâche 3) : aller-retour, bornes à la construction (jamais un envoi que la
 * lecture refuse) et à la lecture (un paquet trafiqué ne se lit pas), taille du plus gros paquet sous la limite du
 * canal, {@code toString} sans octet ni identifiant.
 */
class PhoneMediaPacketsTest {

    /** Limite client vers serveur : 32 767 octets de charge, discriminateur du canal (1 octet) compris (tâche 0, F1). */
    private static final int LIMITE_CHARGE = 32_767;

    private static byte[] octets(int n) {
        byte[] out = new byte[n];
        for (int i = 0; i < n; i++) {
            out[i] = (byte) (i * 13 + 5);
        }
        return out;
    }

    private static PhoneMediaUploadPacket allerRetour(PhoneMediaUploadPacket packet) {
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        try {
            packet.encode(buf);
            PhoneMediaUploadPacket out = PhoneMediaUploadPacket.decode(buf);
            assertEquals(0, buf.readableBytes(), "octets laissés après la lecture");
            return out;
        } finally {
            buf.release();
        }
    }

    private static PhoneMediaStatePacket allerRetour(PhoneMediaStatePacket packet) {
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        try {
            packet.encode(buf);
            PhoneMediaStatePacket out = PhoneMediaStatePacket.decode(buf);
            assertEquals(0, buf.readableBytes(), "octets laissés après la lecture");
            return out;
        } finally {
            buf.release();
        }
    }

    @Test
    void chaqueGesteFaitLAllerRetour() {
        byte[] data = octets(PhotoRules.CHUNK_BYTES);
        PhoneMediaUploadPacket begin = PhoneMediaUploadPacket.begin(12, 3, 61_234, true);
        PhoneMediaUploadPacket back = allerRetour(begin);
        assertEquals(Part.BEGIN, back.part());
        assertEquals(12, back.session());
        assertEquals(3, back.upload());
        assertEquals(61_234, back.bytes());
        assertEquals(3, back.total());
        assertTrue(back.selfie());

        PhoneMediaUploadPacket chunk = allerRetour(PhoneMediaUploadPacket.chunk(12, 3, 1, 3, data));
        assertEquals(Part.CHUNK, chunk.part());
        assertEquals(1, chunk.index());
        assertEquals(3, chunk.total());
        assertArrayEquals(data, chunk.data());

        assertEquals(Part.END, allerRetour(PhoneMediaUploadPacket.end(12, 3)).part());
        assertEquals(Part.CANCEL, allerRetour(PhoneMediaUploadPacket.cancel(12, 3)).part());
    }

    /** Lot T5 : le drapeau de vignette ne vaut qu'au geste FETCH et à sa réponse, et fait l'aller-retour. */
    @Test
    void laVignetteFaitLAllerRetourEtNeVautQueLaOuElleASonSens() {
        UUID photo = UUID.randomUUID();
        PhoneMediaUploadPacket geste = allerRetour(PhoneMediaUploadPacket.fetchThumb(3, photo));
        assertTrue(geste.thumb());
        assertEquals(photo, geste.photo().orElseThrow());
        assertTrue(!allerRetour(PhoneMediaUploadPacket.fetch(3, photo)).thumb());
        assertTrue(!new PhoneMediaUploadPacket(3, Part.DELETE, 0, 0, 0, 0, false, geste.data(), true).thumb());
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        try {
            for (PhoneMediaStatePacket etat : new PhoneMediaStatePacket[] {
                    PhoneMediaStatePacket.thumbPart(photo, 0, 2, new byte[] {1, 2}),
                    PhoneMediaStatePacket.thumbMissing(photo), PhoneMediaStatePacket.missing(photo),
                    PhoneMediaStatePacket.part(photo, 0, 1, new byte[] {3})}) {
                buf.clear();
                etat.encode(buf);
                PhoneMediaStatePacket relu = PhoneMediaStatePacket.decode(buf);
                assertEquals(0, buf.readableBytes());
                assertEquals(etat.kind(), relu.kind());
                assertEquals(etat.thumb(), relu.thumb());
                assertEquals(etat.photo(), relu.photo());
                assertArrayEquals(etat.data(), relu.data());
            }
        } finally {
            buf.release();
        }
    }

    @Test
    void leMorceauLePlusGrosTientSousLaLimiteDuCanal() {
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        try {
            // Les valeurs les plus larges de chaque champ : le pire en-tête.
            PhoneMediaUploadPacket pire = new PhoneMediaUploadPacket(Integer.MAX_VALUE, Part.CHUNK,
                    Integer.MAX_VALUE, PhoneMediaUploadPacket.MAX_TOTAL, PhoneMediaUploadPacket.MAX_TOTAL,
                    PhoneMediaUploadPacket.MAX_BYTES, true, octets(PhotoRules.CHUNK_BYTES));
            pire.encode(buf);
            // + 1 octet de discriminateur du canal.
            assertTrue(buf.readableBytes() + 1 <= LIMITE_CHARGE, "charge : " + (buf.readableBytes() + 1));
            assertTrue(LIMITE_CHARGE - (buf.readableBytes() + 1) >= 2_000,
                    "marge d'au moins 2 Kio : " + (LIMITE_CHARGE - (buf.readableBytes() + 1)));
        } finally {
            buf.release();
        }
    }

    @Test
    void unMorceauAuDelaDeLaBorneNeSeConstruitPas() {
        assertThrows(IllegalArgumentException.class, () -> PhoneMediaUploadPacket.chunk(1, 1, 0, 1,
                new byte[PhotoRules.CHUNK_BYTES + 1]));
        // À la borne : permis.
        PhoneMediaUploadPacket.chunk(1, 1, 0, 1, new byte[PhotoRules.CHUNK_BYTES]);
        assertThrows(IllegalArgumentException.class, () -> new PhoneMediaUploadPacket(1, null, 1, 0, 0, 0, false,
                new byte[0]));
    }

    @Test
    void lesNumerosSontBornesALaConstruction() {
        PhoneMediaUploadPacket p = new PhoneMediaUploadPacket(-5, Part.BEGIN, -1, 9_999, 9_999, Integer.MAX_VALUE,
                false, null);
        assertEquals(0, p.session());
        assertEquals(0, p.upload());
        assertEquals(PhoneMediaUploadPacket.MAX_TOTAL, p.index());
        assertEquals(PhoneMediaUploadPacket.MAX_TOTAL, p.total());
        assertEquals(PhoneMediaUploadPacket.MAX_BYTES, p.bytes());
        assertEquals(0, p.data().length);
        // Ce qui se construit se lit.
        allerRetour(p);
    }

    @Test
    void unPaquetTrafiqueNeSeLitPas() {
        // Un tableau d'octets plus long que la borne.
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        try {
            buf.writeVarInt(1);
            buf.writeByte(Part.CHUNK.ordinal());
            buf.writeVarInt(1);
            buf.writeVarInt(0);
            buf.writeVarInt(1);
            buf.writeVarInt(0);
            buf.writeBoolean(false);
            buf.writeByteArray(new byte[PhotoRules.CHUNK_BYTES + 1]);
            assertThrows(DecoderException.class, () -> PhoneMediaUploadPacket.decode(buf));
        } finally {
            buf.release();
        }
        // Un geste inconnu.
        FriendlyByteBuf inconnu = new FriendlyByteBuf(Unpooled.buffer());
        try {
            inconnu.writeVarInt(1);
            inconnu.writeByte(Part.values().length);
            assertThrows(DecoderException.class, () -> PhoneMediaUploadPacket.decode(inconnu));
        } finally {
            inconnu.release();
        }
        // Un nombre de morceaux hors borne.
        FriendlyByteBuf total = new FriendlyByteBuf(Unpooled.buffer());
        try {
            total.writeVarInt(1);
            total.writeByte(Part.BEGIN.ordinal());
            total.writeVarInt(1);
            total.writeVarInt(0);
            total.writeVarInt(PhoneMediaUploadPacket.MAX_TOTAL + 1);
            total.writeVarInt(10);
            total.writeBoolean(false);
            total.writeByteArray(new byte[0]);
            assertThrows(DecoderException.class, () -> PhoneMediaUploadPacket.decode(total));
        } finally {
            total.release();
        }
    }

    @Test
    void leDescriptifDuGesteNeMontreAucunOctet() {
        byte[] data = octets(100);
        String texte = PhoneMediaUploadPacket.chunk(1, 2, 3, 4, data).toString();
        assertTrue(texte.contains("data=***(100)"), texte);
        assertFalse(texte.contains(java.util.Arrays.toString(data)), texte);
        assertFalse(texte.contains("[B@"), texte);
    }

    @Test
    void lIssueFaitLAllerRetourPourChaqueResultat() {
        UUID photo = UUID.randomUUID();
        for (PhotoStore.Outcome outcome : PhotoStore.Outcome.values()) {
            PhoneMediaStatePacket back = allerRetour(PhoneMediaStatePacket.outcome(9, outcome, photo));
            assertEquals(PhoneMediaStatePacket.Kind.OUTCOME, back.kind());
            assertEquals(9, back.upload());
            assertEquals(outcome, back.outcome());
            assertEquals(photo, back.photo());
        }
    }

    @Test
    void uneIssueSansPhotoSeLitSansIdentifiant() {
        PhoneMediaStatePacket back = allerRetour(PhoneMediaStatePacket.outcome(1, PhotoStore.Outcome.PLAYER_FULL, null));
        assertEquals(new UUID(0L, 0L), back.photo());
    }

    @Test
    void uneIssueInconnueNeSeLitPas() {
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        try {
            buf.writeByte(0);
            buf.writeVarInt(1);
            buf.writeByte(PhotoStore.Outcome.values().length);
            buf.writeUUID(UUID.randomUUID());
            assertThrows(DecoderException.class, () -> PhoneMediaStatePacket.decode(buf));
        } finally {
            buf.release();
        }
    }

    @Test
    void leDescriptifDeLEtatNeMontreNiIdentifiantNiOctet() {
        UUID photo = UUID.randomUUID();
        String texte = PhoneMediaStatePacket.outcome(5, PhotoStore.Outcome.STORED, photo).toString();
        assertFalse(texte.contains(photo.toString()), texte);
        assertTrue(texte.contains("STORED"), texte);
    }

    // ---------------------------------------------------------------------------------------------
    // Tâche 4 : galerie, lecture, retrait
    // ---------------------------------------------------------------------------------------------

    @Test
    void lesGestesDeLaGalerieFontLAllerRetourEtPortentLIdentifiant() {
        UUID photo = UUID.randomUUID();
        assertEquals(Part.LIST, allerRetour(PhoneMediaUploadPacket.list(4)).part());
        assertTrue(allerRetour(PhoneMediaUploadPacket.list(4)).photo().isEmpty());
        for (PhoneMediaUploadPacket p : new PhoneMediaUploadPacket[] {PhoneMediaUploadPacket.fetch(4, photo),
                PhoneMediaUploadPacket.delete(4, photo), PhoneMediaUploadPacket.save(4, photo)}) {
            PhoneMediaUploadPacket back = allerRetour(p);
            assertEquals(p.part(), back.part());
            assertEquals(photo, back.photo().orElseThrow());
            assertFalse(back.toString().contains(photo.toString()), back.toString());
        }
        // Un identifiant qui n'en est pas un, ou porté par un autre geste : rien.
        assertTrue(new PhoneMediaUploadPacket(1, Part.FETCH, 0, 0, 0, 0, false, new byte[15]).photo().isEmpty());
        assertTrue(new PhoneMediaUploadPacket(1, Part.CHUNK, 0, 0, 1, 0, false, new byte[16]).photo().isEmpty());
    }

    @Test
    void laGalerieFaitLAllerRetourDansLOrdre() {
        List<PhotoRef> photos = new java.util.ArrayList<>();
        for (int i = 0; i < 5; i++) {
            photos.add(new PhotoRef(UUID.randomUUID(), 1_000L + i, i % 2 == 0));
        }
        PhoneMediaStatePacket back = allerRetour(PhoneMediaStatePacket.gallery(photos));
        assertEquals(PhoneMediaStatePacket.Kind.GALLERY, back.kind());
        assertEquals(photos, back.photos());
        assertTrue(allerRetour(PhoneMediaStatePacket.gallery(List.of())).photos().isEmpty());
    }

    @Test
    void laGalerieEstBorneeALaConstructionEtALaLectureEtLePlusGrosPaquetTient() {
        List<PhotoRef> trop = new java.util.ArrayList<>();
        for (int i = 0; i < PhoneMediaStatePacket.MAX_PHOTOS + 40; i++) {
            trop.add(new PhotoRef(UUID.randomUUID(), i, false));
        }
        PhoneMediaStatePacket borne = PhoneMediaStatePacket.gallery(trop);
        assertEquals(PhoneMediaStatePacket.MAX_PHOTOS, borne.photos().size());
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        try {
            borne.encode(buf);
            assertTrue(buf.readableBytes() < 1_048_576, "sous la limite serveur vers client : " + buf.readableBytes());
            assertEquals(PhoneMediaStatePacket.MAX_PHOTOS, PhoneMediaStatePacket.decode(buf).photos().size());
        } finally {
            buf.release();
        }
        // Un paquet qui annonce plus de photos que la borne ne se lit pas.
        FriendlyByteBuf menteur = new FriendlyByteBuf(Unpooled.buffer());
        try {
            menteur.writeByte(PhoneMediaStatePacket.Kind.GALLERY.ordinal());
            menteur.writeVarInt(PhoneMediaStatePacket.MAX_PHOTOS + 1);
            assertThrows(DecoderException.class, () -> PhoneMediaStatePacket.decode(menteur));
        } finally {
            menteur.release();
        }
    }

    @Test
    void unMorceauDImageFaitLAllerRetourEtSeBorneALaConstruction() {
        UUID photo = UUID.randomUUID();
        byte[] data = octets(PhotoRules.CHUNK_BYTES);
        PhoneMediaStatePacket back = allerRetour(PhoneMediaStatePacket.part(photo, 2, 3, data));
        assertEquals(PhoneMediaStatePacket.Kind.PART, back.kind());
        assertEquals(photo, back.photo());
        assertEquals(2, back.index());
        assertEquals(3, back.total());
        assertArrayEquals(data, back.data());
        assertThrows(IllegalArgumentException.class, () -> PhoneMediaStatePacket.part(photo, 0, 1,
                new byte[PhotoRules.CHUNK_BYTES + 1]));
    }

    @Test
    void unMorceauAuRangOuAuTotalMenteurNeSeLitPas() {
        for (int[] rangTotal : new int[][] {{3, 3}, {-1, 3}, {0, 0}, {0, PhoneMediaUploadPacket.MAX_TOTAL + 1}}) {
            FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
            try {
                buf.writeByte(PhoneMediaStatePacket.Kind.PART.ordinal());
                buf.writeUUID(UUID.randomUUID());
                buf.writeVarInt(rangTotal[0]);
                buf.writeVarInt(rangTotal[1]);
                buf.writeByteArray(new byte[10]);
                assertThrows(DecoderException.class, () -> PhoneMediaStatePacket.decode(buf));
            } finally {
                buf.release();
            }
        }
        // Un tableau plus long que la borne.
        FriendlyByteBuf gros = new FriendlyByteBuf(Unpooled.buffer());
        try {
            gros.writeByte(PhoneMediaStatePacket.Kind.PART.ordinal());
            gros.writeUUID(UUID.randomUUID());
            gros.writeVarInt(0);
            gros.writeVarInt(1);
            gros.writeByteArray(new byte[PhotoRules.CHUNK_BYTES + 1]);
            assertThrows(DecoderException.class, () -> PhoneMediaStatePacket.decode(gros));
        } finally {
            gros.release();
        }
    }

    @Test
    void retraitEtIntrouvableFontLAllerRetour() {
        UUID photo = UUID.randomUUID();
        PhoneMediaStatePacket removed = allerRetour(PhoneMediaStatePacket.removed(photo));
        assertEquals(PhoneMediaStatePacket.Kind.REMOVED, removed.kind());
        assertEquals(photo, removed.photo());
        PhoneMediaStatePacket missing = allerRetour(PhoneMediaStatePacket.missing(photo));
        assertEquals(PhoneMediaStatePacket.Kind.MISSING, missing.kind());
        assertEquals(photo, missing.photo());
    }

    @Test
    void leDescriptifDeLEtatNeMontreNiIdentifiantNiOctetNiGalerie() {
        UUID photo = UUID.randomUUID();
        byte[] data = octets(50);
        List<PhoneMediaStatePacket> paquets = List.of(PhoneMediaStatePacket.part(photo, 0, 1, data),
                PhoneMediaStatePacket.removed(photo), PhoneMediaStatePacket.missing(photo),
                PhoneMediaStatePacket.gallery(List.of(new PhotoRef(photo, 1L, false))));
        for (PhoneMediaStatePacket p : paquets) {
            assertFalse(p.toString().contains(photo.toString()), p.toString());
            assertFalse(p.toString().contains(java.util.Arrays.toString(data)), p.toString());
            assertFalse(p.toString().contains("[B@"), p.toString());
        }
        assertTrue(paquets.get(0).toString().contains("data=***(50)"), paquets.get(0).toString());
        assertTrue(paquets.get(3).toString().contains("photos=1"), paquets.get(3).toString());
    }
}
