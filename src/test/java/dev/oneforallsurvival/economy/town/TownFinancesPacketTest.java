package dev.oneforallsurvival.economy.town;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.oneforallsurvival.economy.town.TownFinances.Snapshot;
import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import org.junit.jupiter.api.Test;

/** Le paquet des comptes de la ville : aller-retour avec et sans annonce, bornes posées à la construction seulement. */
class TownFinancesPacketTest {

    private static TownFinancesPacket allerRetour(TownFinancesPacket paquet) {
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        paquet.encode(buf);
        TownFinancesPacket lu = TownFinancesPacket.decode(buf);
        assertEquals(0, buf.readableBytes(), "tout est lu");
        return lu;
    }

    @Test
    void sansAnnonce() {
        TownFinancesPacket paquet = TownFinancesPacket.of(new Snapshot(205L, 90L, 2), 48, 280);
        assertNull(paquet.announcementTitle());
        TownFinancesPacket lu = allerRetour(paquet);
        assertEquals(paquet, lu);
        assertEquals(new Snapshot(205L, 90L, 2), lu.snapshot());
    }

    @Test
    void avecAnnonce() {
        Snapshot comptes = new Snapshot(205L, 90L, 2, "Fête du port", "Rendez-vous samedi à l'été indien.", 12L);
        TownFinancesPacket lu = allerRetour(TownFinancesPacket.of(comptes, 48, 280));
        assertEquals(comptes, lu.snapshot());
        assertTrue(lu.snapshot().hasAnnouncement());
        assertEquals(new Snapshot(205L, 90L, 2), lu.snapshot().accounts());
    }

    @Test
    void lAnnonceEstBorneeALaConstructionJamaisALaLecture() {
        Snapshot comptes = new Snapshot(1L, 0L, 0, "t".repeat(80), "x".repeat(700), 3L);
        TownFinancesPacket paquet = TownFinancesPacket.of(comptes, 48, 280);
        assertEquals("t".repeat(47) + "…", paquet.announcementTitle());
        assertEquals("x".repeat(279) + "…", paquet.announcementText());
        // Des réglages au plus grand : la limite des réglages vaut quand même.
        assertEquals(64, TownFinancesPacket.of(comptes, 1_000, 1_000).announcementTitle().length());
        assertEquals(500, TownFinancesPacket.of(comptes, 1_000, 1_000).announcementText().length());
        // La lecture ne coupe rien : un paquet au-delà du réglage par défaut arrive tel quel.
        TownFinancesPacket large = new TownFinancesPacket(1L, 0L, 0, "t".repeat(64), "x".repeat(500), 3L);
        assertEquals(large, allerRetour(large));
    }
}
