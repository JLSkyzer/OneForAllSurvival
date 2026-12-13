package dev.oneforallsurvival.hospital.client;

import dev.oneforallsurvival.OneForAllSurvival;
import dev.oneforallsurvival.hospital.pharmacy.FamilyItem;
import dev.oneforallsurvival.hospital.pharmacy.PharmacyRegistry;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterColorHandlersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

/** Branchements côté client de la pharmacie : l'écran des machines et la couleur de famille des préparations. */
@Mod.EventBusSubscriber(modid = OneForAllSurvival.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class PharmacyClientEvents {

    private PharmacyClientEvents() {}

    @SubscribeEvent
    public static void onClientSetup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> MenuScreens.register(PharmacyRegistry.MENU.get(), PharmacyScreen::new));
    }

    /** La couleur de la famille teinte le contenu (deuxième couche de la texture). */
    static int familyColor(String family) {
        return switch (family) {
            case "antalgic" -> 0x4FA3D9;
            case "opioid" -> 0x9B5FC0;
            case "antibiotic" -> 0xE0A33A;
            case "corticoid" -> 0xD9605A;
            default -> 0xC9C3AE;
        };
    }

    @SubscribeEvent
    public static void onItemColors(RegisterColorHandlersEvent.Item event) {
        event.register((stack, layer) -> layer == 1 ? familyColor(FamilyItem.familyOf(stack)) : -1,
                PharmacyRegistry.PREPARATION.get(), PharmacyRegistry.SUBSTANCE.get());
    }
}
