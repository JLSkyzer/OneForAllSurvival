package dev.oneforallsurvival.hospital.sterile;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.oneforallsurvival.hospital.sterile.Sterility.DirtyLevel;
import java.util.List;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;

class SterilityTest {

    @Test
    void sansNbtOnEstSterile() {
        assertFalse(Sterility.dirtyIn(null));
        assertFalse(Sterility.dirtyIn(new CompoundTag()));
    }

    @Test
    void uneAutreMarqueNeSalitPas() {
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("autre", true);
        assertFalse(Sterility.dirtyIn(tag));
    }

    @Test
    void marquerSalitEtLaMarqueEstCelleDuPlan() {
        CompoundTag tag = new CompoundTag();
        Sterility.markDirtyIn(tag);
        assertTrue(Sterility.dirtyIn(tag));
        assertEquals("oneforallsurvival_dirty", Sterility.DIRTY_KEY);
        assertTrue(tag.getBoolean("oneforallsurvival_dirty"));
    }

    @Test
    void sterilisantLaMarqueDisparaitEtLeNbtVideAussi() {
        CompoundTag tag = new CompoundTag();
        Sterility.markDirtyIn(tag);
        assertTrue(Sterility.cleanIn(tag), "rien d'autre : le NBT est vide, la pile doit le perdre");
        assertFalse(Sterility.dirtyIn(tag));
    }

    @Test
    void sterilisantOnGardeLeResteDuNbt() {
        CompoundTag tag = new CompoundTag();
        tag.putInt("Damage", 3);
        Sterility.markDirtyIn(tag);
        assertFalse(Sterility.cleanIn(tag), "un autre champ reste : le NBT n'est pas vide");
        assertEquals(3, tag.getInt("Damage"));
        assertFalse(Sterility.dirtyIn(tag));
    }

    @Test
    void unSeulInstrumentSaleSalitLeLot() {
        assertEquals(DirtyLevel.CLEAN, DirtyLevel.worst(List.of()));
        assertEquals(DirtyLevel.CLEAN, DirtyLevel.worst(List.of(DirtyLevel.CLEAN, DirtyLevel.CLEAN)));
        assertEquals(DirtyLevel.DIRTY, DirtyLevel.worst(List.of(DirtyLevel.CLEAN, DirtyLevel.DIRTY)));
        assertTrue(DirtyLevel.DIRTY.isDirty());
        assertFalse(DirtyLevel.CLEAN.isDirty());
    }
}
