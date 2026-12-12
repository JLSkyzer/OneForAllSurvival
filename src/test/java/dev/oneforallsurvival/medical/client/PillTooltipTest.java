package dev.oneforallsurvival.medical.client;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

class PillTooltipTest {

    @Test
    void seulLaLigneDesEffetsDHospitalsEstRetiree() {
        ResourceLocation pilule = new ResourceLocation("hospitals", "pill_1");
        assertTrue(PillTooltip.isOriginalEffectLine(pilule, "item.hospitals.pill_1.description_2"));
        assertFalse(PillTooltip.isOriginalEffectLine(pilule, "item.hospitals.pill_1.description_1"));
        assertFalse(PillTooltip.isOriginalEffectLine(pilule, "item.hospitals.pill_2.description_2"));
        assertFalse(PillTooltip.isOriginalEffectLine(pilule, "tooltip.oneforallsurvival.pill_family"));
    }
}
