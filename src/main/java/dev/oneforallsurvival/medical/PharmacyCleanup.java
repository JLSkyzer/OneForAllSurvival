package dev.oneforallsurvival.medical;

import java.util.List;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.event.village.VillagerTradesEvent;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * Le pharmacien d'Hospitals ne vend plus rien (lot M3) : les soins passent par le médecin. Sa structure est retirée par
 * des données ({@code data/hospitals/worldgen/structure_set/pharmacy.json}).
 */
public final class PharmacyCleanup {

    private static final ResourceLocation PHARMACIST = new ResourceLocation("hospitals", "pharmacist");

    private PharmacyCleanup() {}

    public static void onVillagerTrades(VillagerTradesEvent event) {
        if (PHARMACIST.equals(ForgeRegistries.VILLAGER_PROFESSIONS.getKey(event.getType()))) {
            event.getTrades().values().forEach(List::clear);
        }
    }
}
