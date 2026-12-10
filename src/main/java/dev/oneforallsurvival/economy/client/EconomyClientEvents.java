package dev.oneforallsurvival.economy.client;

import dev.oneforallsurvival.OneForAllSurvival;
import dev.oneforallsurvival.economy.EconomyRegistry;
import dev.oneforallsurvival.townhall.client.TownHallScreen;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

/** Branchements côté client seulement : le rendu de la pièce au sol et les écrans du coffre-fort, de la bourse, de l'échange, de l'étal et du trésor. */
public final class EconomyClientEvents {

    private EconomyClientEvents() {}

    @Mod.EventBusSubscriber(modid = OneForAllSurvival.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class ModBus {
        private ModBus() {}

        @SubscribeEvent
        public static void onRegisterRenderers(EntityRenderersEvent.RegisterRenderers event) {
            event.registerEntityRenderer(EconomyRegistry.COIN_DROP.get(), CoinDropRenderer::new);
            event.registerBlockEntityRenderer(EconomyRegistry.MARKET_STALL_BE.get(), StallRenderer::new);
            event.registerBlockEntityRenderer(EconomyRegistry.TOWN_BOARD_BE.get(), TownBoardRenderer::new);
        }

        @SubscribeEvent
        public static void onClientSetup(FMLClientSetupEvent event) {
            event.enqueueWork(() -> {
                MenuScreens.register(EconomyRegistry.SAFE_MENU.get(), SafeScreen::new);
                MenuScreens.register(EconomyRegistry.PURSE_MENU.get(), PurseScreen::new);
                MenuScreens.register(EconomyRegistry.TRADE_MENU.get(), TradeScreen::new);
                MenuScreens.register(EconomyRegistry.STALL_OWNER_MENU.get(), StallOwnerScreen::new);
                MenuScreens.register(EconomyRegistry.STALL_CASH_MENU.get(), StallCashScreen::new);
                MenuScreens.register(EconomyRegistry.STALL_SHOP_MENU.get(), StallShopScreen::new);
                MenuScreens.register(EconomyRegistry.TREASURY_MENU.get(), TownHallScreen::new);
            });
        }
    }

    /** Sur le bus de Forge : les comptes de la ville d'un serveur ne passent pas à un autre. */
    @Mod.EventBusSubscriber(modid = OneForAllSurvival.MODID, value = Dist.CLIENT)
    public static final class ForgeBus {
        private ForgeBus() {}

        @SubscribeEvent
        public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
            TownFinancesCache.clear();
        }
    }
}
