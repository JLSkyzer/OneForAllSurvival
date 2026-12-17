package dev.oneforallsurvival.casino.client;

import dev.oneforallsurvival.OneForAllSurvival;
import dev.oneforallsurvival.casino.CasinoRegistry;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.event.ModelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

/** Branchements du casino côté client seulement : les deux écrans et le rendu du PNJ. */
@Mod.EventBusSubscriber(modid = OneForAllSurvival.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class CasinoClientEvents {

    private CasinoClientEvents() {}

    @SubscribeEvent
    public static void onRegisterRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(CasinoRegistry.NPC.get(), CasinoNpcRenderer::new);
        event.registerBlockEntityRenderer(CasinoRegistry.ROULETTE_TABLE_BE.get(), RouletteWheelRenderer::new);
    }

    /** La roue et la bille ne sont le modèle d'aucun bloc : on les fait charger à part. */
    @SubscribeEvent
    public static void onRegisterModels(ModelEvent.RegisterAdditional event) {
        event.register(RouletteWheelRenderer.WHEEL);
        event.register(RouletteWheelRenderer.BALL);
    }

    @SubscribeEvent
    public static void onClientSetup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> {
            MenuScreens.register(CasinoRegistry.VAULT_MENU.get(), CasinoVaultScreen::new);
            MenuScreens.register(CasinoRegistry.SHOP_MENU.get(), CasinoShopScreen::new);
            MenuScreens.register(CasinoRegistry.ROULETTE_MENU.get(), RouletteScreen::new);
            MenuScreens.register(CasinoRegistry.BLACKJACK_MENU.get(), BlackjackScreen::new);
            MenuScreens.register(CasinoRegistry.SLOT_MENU.get(), SlotScreen::new);
            MenuScreens.register(CasinoRegistry.DICE_MENU.get(), DiceScreen::new);
        });
    }
}
