package dev.oneforallsurvival.medical.record;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.oneforallsurvival.medical.AssaultTraces;
import dev.oneforallsurvival.medical.AssaultTraces.Kind;
import dev.oneforallsurvival.medical.AssaultTraces.Trace;
import dev.oneforallsurvival.medical.WoundNature;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

class AssaultReportsTest {

    private static final UUID VICTIME = new UUID(1, 1);
    private static final UUID AGRESSEUR = new UUID(0xABCDEF, 0x123456);
    private static final ResourceLocation EPEE = new ResourceLocation("minecraft", "iron_sword");
    private static final ResourceLocation ATTAQUE = new ResourceLocation("minecraft", "player_attack");
    private static final ResourceLocation MONDE = new ResourceLocation("minecraft", "overworld");

    private static Trace trace(Kind kind, long game, int hits, long episode) {
        return new Trace(game, 1_700_000_000_000L + game, VICTIME, AGRESSEUR, kind, hits, EPEE, ATTAQUE, MONDE,
                new BlockPos(10, 64, -3), episode);
    }

    @Test
    void laDerniereMiseATerreSeule() {
        List<Trace> toutes = List.of(trace(Kind.DOWNED, 100, 1, 100), trace(Kind.FINISHED, 110, 2, 100),
                trace(Kind.DOWNED, 900, 1, 900));
        List<Trace> dernier = AssaultReports.latestEpisode(toutes);
        assertEquals(1, dernier.size());
        assertEquals(900, dernier.get(0).episode());
    }

    @Test
    void sansMiseATerreRienAConstater() {
        assertTrue(AssaultReports.latestEpisode(List.of()).isEmpty());
        assertTrue(AssaultReports.latestEpisode(List.of(trace(Kind.FINISHED, 5, 1, 5))).isEmpty());
    }

    @Test
    void misATerreAvantAcheve() {
        List<Trace> episode = AssaultReports.latestEpisode(
                List.of(trace(Kind.FINISHED, 120, 3, 100), trace(Kind.DOWNED, 100, 1, 100)));
        assertEquals(Kind.DOWNED, episode.get(0).kind());
        assertEquals(Kind.FINISHED, episode.get(1).kind());
    }

    @Test
    void leConstatNeContientJamaisLAgresseur() {
        List<Trace> episode = List.of(trace(Kind.DOWNED, 100, 1, 100), trace(Kind.FINISHED, 110, 3, 100));
        List<RecordLine> lines = AssaultReports.lines(episode, t -> WoundNature.SLASHING,
                new RecordText.Stamp(500, 6000, 1_700_000_900_000L), UUID.randomUUID(), "Docteur");
        assertEquals(2, lines.size());
        assertTrue(lines.get(0).textKey().endsWith("assault.downed"));
        assertTrue(lines.get(1).textKey().endsWith("assault.finished"));
        assertEquals(List.of("slashing", "minecraft:iron_sword", "10 64 -3", "1700000000100", "1"),
                lines.get(0).args());
        assertEquals("3", lines.get(1).args().get(4));
        for (RecordLine l : lines) {
            assertFalse(l.toString().contains(AGRESSEUR.toString()));
            assertFalse(l.args().stream().anyMatch(a -> a.contains(AGRESSEUR.toString())));
            assertEquals(RecordKind.ASSAULT, l.kind());
        }
    }
}
