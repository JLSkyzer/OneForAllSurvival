package dev.oneforallsurvival.dev;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.netty.buffer.Unpooled;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.network.FriendlyByteBuf;
import org.junit.jupiter.api.Test;

/**
 * Lot T5, tâche 11 : la sonde des octets reçus voit bien un nom ou un UUID s'il y est (sinon son « rien trouvé » ne
 * prouverait rien), et ne lit que les paquets du type voulu sur le canal du mod.
 */
class OctetsRecusTest {

    private static final String CANAL = "oneforallsurvival:bench";
    private static final UUID AUTEUR = UUID.fromString("0f8b1c2d-1111-4222-8333-944455556666");

    private static OctetsRecus sonde() {
        return new OctetsRecus(CANAL, 42, "Corbeau", "Robin", AUTEUR);
    }

    private static byte[] trame(String canal, int type, Consumer<FriendlyByteBuf> contenu) {
        FriendlyByteBuf b = new FriendlyByteBuf(Unpooled.buffer());
        b.writeVarInt(0x17);
        b.writeUtf(canal);
        b.writeByte(type);
        contenu.accept(b);
        byte[] out = new byte[b.readableBytes()];
        b.readBytes(out);
        return out;
    }

    @Test
    void leTemoinSeulEstPropre() {
        OctetsRecus s = sonde();
        assertFalse(s.propre(), "rien lu : rien de prouvé");
        s.lire(trame(CANAL, 42, b -> b.writeUtf("Corbeau")));
        s.lire(trame(CANAL, 42, b -> b.writeUtf("autre chose")));
        assertEquals("paquets=2 avecTemoin=1 avecNom=0 avecUuid=0", s.resume());
        assertTrue(s.propre());
    }

    @Test
    void unNomSeVoitQuelleQueSoitSaCasse() {
        OctetsRecus s = sonde();
        s.lire(trame(CANAL, 42, b -> b.writeUtf("Corbeau alias rOBIN")));
        assertEquals("paquets=1 avecTemoin=1 avecNom=1 avecUuid=0", s.resume());
        assertFalse(s.propre());
    }

    @Test
    void unEchecSeSitueParGenreDEtat() {
        OctetsRecus s = sonde();
        s.lire(trame(CANAL, 42, b -> b.writeByte(0).writeCharSequence("Robineau", StandardCharsets.UTF_8)));
        s.lire(trame(CANAL, 42, b -> b.writeByte(1).writeCharSequence("Corbeau", StandardCharsets.UTF_8)));
        s.lire(trame(CANAL, 42, b -> b.writeByte(0)));
        assertEquals("g0 2/1, g1 1/0", s.parGenre(g -> "g" + g));
        assertFalse(s.propre(), "un nom au milieu d'un autre mot reste un échec");
    }

    @Test
    void unUuidSeVoitEnOctetsCommeEcrit() {
        OctetsRecus s = sonde();
        s.lire(trame(CANAL, 42, b -> b.writeUUID(AUTEUR)));
        s.lire(trame(CANAL, 42, b -> b.writeUtf(AUTEUR.toString().toUpperCase(java.util.Locale.ROOT))));
        s.lire(trame(CANAL, 42, b -> b.writeUtf(AUTEUR.toString().replace("-", ""))));
        s.lire(trame(CANAL, 42, b -> b.writeUUID(new UUID(1, 2))));
        assertEquals("paquets=4 avecTemoin=0 avecNom=0 avecUuid=3", s.resume());
    }

    @Test
    void seulsLesPaquetsDuTypeVouluSurLeCanalDuModSontLus() {
        OctetsRecus s = sonde();
        s.lire(trame(CANAL, 41, b -> b.writeUtf("Robin")));
        s.lire(trame("oneforallsurvival:autre", 42, b -> b.writeUtf("Robin")));
        s.lire("Robin".getBytes(StandardCharsets.UTF_8));
        s.lire(new byte[0]);
        assertEquals("paquets=0 avecTemoin=0 avecNom=0 avecUuid=0", s.resume());
    }
}
