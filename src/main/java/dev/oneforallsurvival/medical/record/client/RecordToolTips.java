package dev.oneforallsurvival.medical.record.client;

import dev.oneforallsurvival.OneForAllSurvival;
import dev.oneforallsurvival.medical.record.RecordService;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.entity.player.ItemTooltipEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * La planchette et la chemise d'Hospitals ne disent pas ce qu'elles font : leur infobulle l'apprend à qui découvre le
 * dossier médical sans lire le wiki (revue du lot M3). Toute pile du tag {@code record_tools}.
 */
@Mod.EventBusSubscriber(modid = OneForAllSurvival.MODID, value = Dist.CLIENT)
public final class RecordToolTips {

    private RecordToolTips() {}

    @SubscribeEvent
    public static void onTooltip(ItemTooltipEvent event) {
        if (event.getItemStack().is(RecordService.TOOLS)) {
            event.getToolTip().add(1, Component.translatable("tooltip.oneforallsurvival.record_tool.use")
                    .withStyle(ChatFormatting.GRAY));
            event.getToolTip().add(2, Component.translatable("tooltip.oneforallsurvival.record_tool.how")
                    .withStyle(ChatFormatting.DARK_GRAY));
        }
    }
}
