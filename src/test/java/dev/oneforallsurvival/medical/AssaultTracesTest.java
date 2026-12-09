package dev.oneforallsurvival.medical;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

/** Le registre caché des mises à terre et des achèvements : plafond, ordre, une ligne par agresseur et par mise à terre. */
class AssaultTracesTest {

    private static final UUID VICTIM = UUID.fromString("00000000-0000-0000-0000-0000000000a1");
    private static final UUID OTHER_VICTIM = UUID.fromString("00000000-0000-0000-0000-0000000000a2");
    private static final UUID BOB = UUID.fromString("00000000-0000-0000-0000-0000000000b1");
    private static final UUID EVE = UUID.fromString("00000000-0000-0000-0000-0000000000b2");
    private static final ResourceLocation DIMENSION = new ResourceLocation("minecraft", "overworld");
    private static final BlockPos POS = new BlockPos(12, 64, -7);

    private static AssaultTraces.Trace trace(AssaultTraces.Kind kind, UUID victim, UUID aggressor, long episode,
            long time) {
        return new AssaultTraces.Trace(time, 1_000L + time, victim, aggressor, kind, 1,
                new ResourceLocation("minecraft", "iron_sword"), new ResourceLocation("minecraft", "player_attack"),
                DIMENSION, POS, episode);
    }

    @Test
    void lePlafondFaitPartirLesPlusAnciennes() {
        AssaultTraces traces = new AssaultTraces();
        for (int i = 0; i < 7; i++) {
            traces.record(trace(AssaultTraces.Kind.DOWNED, VICTIM, BOB, i, i), 5);
        }
        assertEquals(5, traces.all().size());
        assertEquals(2L, traces.all().get(0).gameTime(), "les deux premières sont parties");
        assertEquals(6L, traces.all().get(4).gameTime(), "la plus récente est en dernier");
    }

    @Test
    void unePlafondDeUnGardeLaDerniereSeule() {
        AssaultTraces traces = new AssaultTraces();
        traces.record(trace(AssaultTraces.Kind.DOWNED, VICTIM, BOB, 1, 1), 1);
        traces.record(trace(AssaultTraces.Kind.DOWNED, VICTIM, BOB, 2, 2), 1);
        assertEquals(1, traces.all().size());
        assertEquals(2L, traces.all().get(0).gameTime());
    }

    @Test
    void dixCoupsDuMemeAgresseurNeFontQuUneLigne() {
        AssaultTraces traces = new AssaultTraces();
        traces.record(trace(AssaultTraces.Kind.DOWNED, VICTIM, BOB, 100, 100), 50);
        for (int i = 0; i < 10; i++) {
            traces.finish(trace(AssaultTraces.Kind.FINISHED, VICTIM, BOB, 100, 101 + i), 50);
        }
        assertEquals(2, traces.all().size(), "la mise à terre et une seule ligne d'achèvement");
        AssaultTraces.Trace finished = traces.all().get(1);
        assertEquals(AssaultTraces.Kind.FINISHED, finished.kind());
        assertEquals(10, finished.hits());
        assertEquals(101L, finished.gameTime(), "la ligne garde l'instant du premier coup");
    }

    @Test
    void unAutreAgresseurOuUneAutreMiseATerreOuvreUneAutreLigne() {
        AssaultTraces traces = new AssaultTraces();
        traces.finish(trace(AssaultTraces.Kind.FINISHED, VICTIM, BOB, 100, 101), 50);
        traces.finish(trace(AssaultTraces.Kind.FINISHED, VICTIM, EVE, 100, 102), 50);
        traces.finish(trace(AssaultTraces.Kind.FINISHED, VICTIM, BOB, 200, 103), 50);
        traces.finish(trace(AssaultTraces.Kind.FINISHED, OTHER_VICTIM, BOB, 100, 104), 50);
        assertEquals(4, traces.all().size());
        traces.finish(trace(AssaultTraces.Kind.FINISHED, VICTIM, BOB, 100, 105), 50);
        assertEquals(4, traces.all().size());
        assertEquals(2, traces.all().get(0).hits());
    }

    @Test
    void ofNeRendQueLesLignesDeLaVictime() {
        AssaultTraces traces = new AssaultTraces();
        traces.record(trace(AssaultTraces.Kind.DOWNED, VICTIM, BOB, 1, 1), 50);
        traces.record(trace(AssaultTraces.Kind.DOWNED, OTHER_VICTIM, EVE, 2, 2), 50);
        traces.finish(trace(AssaultTraces.Kind.FINISHED, VICTIM, EVE, 1, 3), 50);
        assertEquals(2, traces.of(VICTIM).size());
        assertEquals(1, traces.of(OTHER_VICTIM).size());
        assertTrue(traces.of(UUID.randomUUID()).isEmpty());
    }

    @Test
    void laRelectureNbtRendLesMemesLignes() {
        AssaultTraces traces = new AssaultTraces();
        traces.record(trace(AssaultTraces.Kind.DOWNED, VICTIM, BOB, 100, 100), 50);
        traces.finish(trace(AssaultTraces.Kind.FINISHED, VICTIM, BOB, 100, 101), 50);
        traces.finish(trace(AssaultTraces.Kind.FINISHED, VICTIM, BOB, 100, 102), 50);
        AssaultTraces back = AssaultTraces.load(traces.save(new CompoundTag()));
        assertEquals(traces.all(), back.all());
        assertEquals(2, back.all().get(1).hits());
        assertEquals(DIMENSION, back.all().get(0).dimension());
        assertEquals(POS, back.all().get(0).pos());
    }

    @Test
    void uneLigneIllisibleEstOublieeSansPerdreLesAutres() {
        AssaultTraces traces = new AssaultTraces();
        traces.record(trace(AssaultTraces.Kind.DOWNED, VICTIM, BOB, 1, 1), 50);
        CompoundTag tag = traces.save(new CompoundTag());
        CompoundTag broken = new CompoundTag();
        broken.putString("k", "NIMPORTEQUOI");
        tag.getList("lines", 10).add(broken);
        assertEquals(1, AssaultTraces.load(tag).all().size());
    }

    @Test
    void leToStringMasqueLesIdentifiants() {
        String text = trace(AssaultTraces.Kind.FINISHED, VICTIM, BOB, 1, 1).toString();
        assertFalse(text.contains(VICTIM.toString()));
        assertFalse(text.contains(BOB.toString()));
    }
}
