package dev.oneforallsurvival.medical.client;

import dev.oneforallsurvival.OneForAllSurvival;
import dev.oneforallsurvival.medical.CareClientState;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.entity.player.ItemTooltipEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * L'infobulle d'une pilule utile (lot M4, tâche 8) : sa famille, d'après la liste que le serveur envoie, jamais la
 * posologie (cahier, 34). Une pilule sans effet ne dit rien.
 */
@Mod.EventBusSubscriber(modid = OneForAllSurvival.MODID, value = Dist.CLIENT)
public final class PillTooltip {

    private PillTooltip() {}

    @SubscribeEvent
    public static void onPillTooltip(ItemTooltipEvent event) {
        if (event.getItemStack().isEmpty()) {
            return;
        }
        CareClientState.family(ForgeRegistries.ITEMS.getKey(event.getItemStack().getItem())).ifPresent(family -> event
                .getToolTip().add(1, Component.translatable("tooltip.oneforallsurvival.pill_family",
                        Component.translatable("tooltip.oneforallsurvival.pill_family." + family.id()))
                        .withStyle(ChatFormatting.AQUA)));
    }
}
