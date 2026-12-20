package dev.oneforallsurvival.phone.call;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.netty.buffer.Unpooled;
import io.netty.handler.codec.DecoderException;
import net.minecraft.network.FriendlyByteBuf;
import org.junit.jupiter.api.Test;

/** Les deux paquets de la caméra d'appel : aller-retour, bornes, rien de l'image dans le texte. */
class PhoneCallFramePacketsTest {

    private static byte[] octets(int n) {
        byte[] b = new byte[n];
        for (int i = 0; i < n; i++) {
            b[i] = (byte) (i * 7 + 1);
        }
        return b;
    }

    @Test
    void lePaquetMontantFaitUnAllerRetour() {
        PhoneCallFrameUpPacket p = new PhoneCallFrameUpPacket(42, 192, 108, octets(9_000));
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        p.encode(buf);
        PhoneCallFrameUpPacket out = PhoneCallFrameUpPacket.decode(buf);
        assertEquals(0, buf.readableBytes());
        assertEquals(42, out.callId());
        assertEquals(192, out.width());
        assertEquals(108, out.height());
        assertArrayEquals(p.jpeg(), out.jpeg());
    }

    @Test
    void lePaquetDescendantFaitUnAllerRetour() {
        PhoneCallFrameDownPacket p = new PhoneCallFrameDownPacket(7, 64, 36, octets(500));
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        p.encode(buf);
        PhoneCallFrameDownPacket out = PhoneCallFrameDownPacket.decode(buf);
        assertEquals(7, out.callId());
        assertArrayEquals(p.jpeg(), out.jpeg());
    }

    @Test
    void leGrosPaquetMontantTientSousLaLimiteDuCanal() {
        PhoneCallFrameUpPacket pire = new PhoneCallFrameUpPacket(Integer.MAX_VALUE, 1024, 1024,
                octets(PhoneCallFrameUpPacket.MAX_BYTES));
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        pire.encode(buf);
        assertTrue(buf.readableBytes() + 1 <= 32_767, "charge : " + buf.readableBytes());
    }

    @Test
    void uneImageTropGrosseNeSEcritPasEtUnPaquetTrafiqueNeSeLitPas() {
        assertThrows(IllegalArgumentException.class,
                () -> new PhoneCallFrameUpPacket(1, 10, 10, octets(PhoneCallFrameUpPacket.MAX_BYTES + 1)));
        assertThrows(IllegalArgumentException.class,
                () -> new PhoneCallFrameDownPacket(1, 10, 10, octets(PhoneCallFrameUpPacket.MAX_BYTES + 1)));
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        buf.writeVarInt(1);
        buf.writeVarInt(5_000);
        buf.writeVarInt(5);
        buf.writeByteArray(new byte[3]);
        assertThrows(DecoderException.class, () -> PhoneCallFrameUpPacket.decode(buf));
        FriendlyByteBuf long2 = new FriendlyByteBuf(Unpooled.buffer());
        long2.writeVarInt(1);
        long2.writeVarInt(10);
        long2.writeVarInt(10);
        long2.writeByteArray(new byte[PhoneCallFrameUpPacket.MAX_BYTES + 1]);
        assertThrows(DecoderException.class, () -> PhoneCallFrameUpPacket.decode(long2));
    }

    @Test
    void lesValeursNegativesSontRamenees() {
        PhoneCallFrameUpPacket p = new PhoneCallFrameUpPacket(-3, -1, 99_999, null);
        assertEquals(0, p.callId());
        assertEquals(0, p.width());
        assertEquals(PhoneCallFrameUpPacket.MAX_SIDE, p.height());
        assertEquals(0, p.jpeg().length);
    }

    @Test
    void leTexteNeMontreAucunOctet() {
        String up = new PhoneCallFrameUpPacket(5, 10, 10, octets(30)).toString();
        String down = new PhoneCallFrameDownPacket(5, 10, 10, octets(30)).toString();
        assertTrue(up.contains("***(30)") && down.contains("***(30)"));
        assertFalse(up.contains("[B@"));
    }
}
