package dev.oneforallsurvival.police.client;

import dev.oneforallsurvival.OneForAllSurvival;
import dev.oneforallsurvival.police.EvidenceBag;
import dev.oneforallsurvival.police.PoliceRegistry;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

/**
 * Inscriptions du client de la police : le dessin du sac de preuves selon son état, neuf (0), scellé (0,5), descellé (1)
 * (voir son modèle), et l'écran de la fouille.
 */
@Mod.EventBusSubscriber(modid = OneForAllSurvival.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class EvidenceBagClient {

    private EvidenceBagClient() {}

    @SubscribeEvent
    public static void onClientSetup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> MenuScreens.register(PoliceRegistry.SEARCH_MENU.get(), SearchScreen::new));
        event.enqueueWork(() -> ItemProperties.register(PoliceRegistry.EVIDENCE_BAG.get(),
                new ResourceLocation(OneForAllSurvival.MODID, "bag_state"),
                (stack, level, entity, seed) -> EvidenceBag.isSealed(stack) ? 0.5F
                        : EvidenceBag.isUnsealed(stack) ? 1.0F : 0.0F));
    }
}
