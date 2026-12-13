package dev.oneforallsurvival.medical;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Map;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

class PillFamiliesPacketTest {

    /**
     * Revue M6 : sur serveur dédié, la machine à gélules n'offrait aucune pilule. La liste reçue ne servait qu'aux
     * infobulles ; les écrans qui demandent la famille d'une pilule ({@link PillFamilies#familyOf}) la voyaient vide.
     */
    @Test
    void laListeRecueDitAuClientLaFamilleDeChaquePilule() {
        ResourceLocation pilule = new ResourceLocation("hospitals", "pill_1");
        PillRules.Family famille = PillRules.Family.values()[0];
        new PillFamiliesPacket(Map.of(pilule, famille), false).apply();
        assertEquals(Optional.of(famille), PillFamilies.familyOf(pilule));
    }
}
