package dev.oneforallsurvival.police.evidence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

class BloodStainsTest {

    private static final ResourceLocation OVERWORLD = new ResourceLocation("minecraft", "overworld");

    @Test
    void lePlafondChasseLesPlusAnciennes() {
        BloodStains s = new BloodStains();
        for (int i = 0; i < 12; i++) {
            s.add(OVERWORLD, new BlockPos(i, 64, 0), i, i, i, 10, 120);
        }
        assertEquals(10, s.size());
        assertTrue(s.at(OVERWORLD, new BlockPos(0, 64, 0), 20).isEmpty());
        assertTrue(s.at(OVERWORLD, new BlockPos(11, 64, 0), 20).isPresent());
    }

    @Test
    void uneTachePerimeeNEstPlusRendue() {
        BloodStains s = new BloodStains();
        s.add(OVERWORLD, new BlockPos(1, 64, 1), 0, 0, 0, 100, 120);
        assertTrue(s.at(OVERWORLD, new BlockPos(1, 64, 1), 120 * 60 * 20).isPresent());
        assertTrue(s.at(OVERWORLD, new BlockPos(1, 64, 1), 120 * 60 * 20 + 1).isEmpty());
        assertTrue(s.near(OVERWORLD, 1, 65, 1, 12, 120 * 60 * 20 + 1).isEmpty());
    }

    @Test
    void leRayonEtLaDimension() {
        BloodStains s = new BloodStains();
        s.add(OVERWORLD, new BlockPos(0, 64, 0), 0, 0, 0, 100, 120);
        s.add(OVERWORLD, new BlockPos(30, 64, 0), 0, 0, 0, 100, 120);
        assertEquals(1, s.near(OVERWORLD, 0.5, 65, 0.5, 12, 10).size());
        assertTrue(s.near(new ResourceLocation("minecraft", "the_nether"), 0.5, 65, 0.5, 12, 10).isEmpty());
    }

    @Test
    void preleverUneFoisSeulement() {
        BloodStains s = new BloodStains();
        s.add(OVERWORLD, new BlockPos(2, 64, 2), 0, 0, 0, 100, 120);
        assertTrue(s.markSampled(OVERWORLD, new BlockPos(2, 64, 2), 5));
        assertFalse(s.markSampled(OVERWORLD, new BlockPos(2, 64, 2), 6));
        assertFalse(s.markSampled(OVERWORLD, new BlockPos(9, 64, 9), 6));
        // du sang frais sur le même bloc se prélève de nouveau
        s.add(OVERWORLD, new BlockPos(2, 64, 2), 10, 10, 10, 100, 120);
        assertTrue(s.markSampled(OVERWORLD, new BlockPos(2, 64, 2), 11));
    }

    @Test
    void sauvegardeRelueEtSansAucunJoueur() {
        BloodStains s = new BloodStains();
        s.add(OVERWORLD, new BlockPos(3, 70, -4), 42, 4242, 42, 100, 120);
        s.markSampled(OVERWORLD, new BlockPos(3, 70, -4), 43);
        CompoundTag tag = s.save(new CompoundTag());
        assertFalse(tag.toString().toLowerCase().contains("uuid"), "aucun identifiant de joueur");
        BloodStains back = BloodStains.load(tag);
        var stain = back.at(OVERWORLD, new BlockPos(3, 70, -4), 50).orElseThrow();
        assertEquals(42, stain.gameTime());
        assertEquals(4242, stain.epochMillis());
        assertTrue(stain.sampled());
    }
}
