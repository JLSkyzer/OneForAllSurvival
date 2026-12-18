package dev.oneforallsurvival.smoking.hookah.client;

import dev.oneforallsurvival.OneForAllSurvival;
import dev.oneforallsurvival.smoking.hookah.HookahBlock;
import dev.oneforallsurvival.smoking.hookah.HookahBlockEntity;
import dev.oneforallsurvival.smoking.hookah.HookahColors;
import dev.oneforallsurvival.smoking.hookah.HookahHoseItem;
import dev.oneforallsurvival.smoking.hookah.HookahItem;
import dev.oneforallsurvival.smoking.hookah.HookahRegistry;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.DyeColor;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.event.RegisterColorHandlersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

/** La chicha côté client : le fil, et les teintes du verre, du cuir et de la braise. */
@Mod.EventBusSubscriber(modid = OneForAllSurvival.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class HookahClientEvents {

    private HookahClientEvents() {}

    /** Le modèle du bec change de tenue pendant l'aspiration. */
    @SubscribeEvent
    public static void onClientSetup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> ItemProperties.register(HookahRegistry.HOSE.get(),
                new ResourceLocation(OneForAllSurvival.MODID, "drawing"),
                (stack, level, entity, seed) ->
                        entity != null && entity.isUsingItem() && entity.getUseItem() == stack ? 1.0F : 0.0F));
    }

    @SubscribeEvent
    public static void onRegisterRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(HookahRegistry.BLOCK_ENTITY.get(), HookahRenderer::new);
    }

    @SubscribeEvent
    public static void onBlockColors(RegisterColorHandlersEvent.Block event) {
        event.register((state, level, pos, index) -> {
            DyeColor color = level != null && pos != null && level.getBlockEntity(pos) instanceof HookahBlockEntity hookah
                    ? hookah.color() : null;
            if (index == HookahColors.COAL_TINT) {
                return state.getValue(HookahBlock.DRAWING) ? HookahColors.COAL_DRAWING : HookahColors.COAL_IDLE;
            }
            if (index == HookahColors.HOSE_TINT) {
                return HookahColors.hose(color);
            }
            return index == HookahColors.GLASS_TINT ? HookahColors.glass(color) : -1;
        }, HookahRegistry.SINGLE.get(), HookahRegistry.DOUBLE.get(), HookahRegistry.GRAND.get());
    }

    @SubscribeEvent
    public static void onItemColors(RegisterColorHandlersEvent.Item event) {
        event.register((stack, index) -> 0xFF000000 | (index == HookahColors.HOSE_TINT
                        ? HookahColors.hose(HookahItem.color(stack)) : HookahColors.glass(HookahItem.color(stack))),
                HookahRegistry.SINGLE_ITEM.get(), HookahRegistry.DOUBLE_ITEM.get(), HookahRegistry.GRAND_ITEM.get());
        event.register((stack, index) -> index == HookahColors.HOSE_TINT
                        ? 0xFF000000 | HookahColors.hose(HookahHoseItem.color(stack)) : -1,
                HookahRegistry.HOSE.get());
    }
}
