package dev.oneforallsurvival.hospital.sterile;

import dev.oneforallsurvival.OneForAllSurvival;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraftforge.event.entity.player.ItemTooltipEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * L'infobulle d'un instrument chirurgical dit s'il est sale ou stérile (lot M5, tâche 6). Les deux états ne
 * s'empilent pas : la marque est dans le NBT, que {@code ItemStack.isSameItemSameTags} compare ; aucun code d'empilement
 * n'est nécessaire, un essai le prouve. L'écouteur est sur les deux côtés : l'événement n'est tiré que par le client,
 * sauf dans les essais, qui l'appellent à la main.
 */
@Mod.EventBusSubscriber(modid = OneForAllSurvival.MODID)
public final class SterilityEvents {

    static final String DIRTY = "tooltip.oneforallsurvival.sterility.dirty";
    static final String CLEAN = "tooltip.oneforallsurvival.sterility.clean";

    private SterilityEvents() {}

    @SubscribeEvent
    public static void onTooltip(ItemTooltipEvent event) {
        if (!Sterility.isInstrument(event.getItemStack())) {
            return;
        }
        boolean dirty = Sterility.isDirty(event.getItemStack());
        event.getToolTip().add(Math.min(1, event.getToolTip().size()), Component.translatable(dirty ? DIRTY : CLEAN)
                .withStyle(dirty ? ChatFormatting.RED : ChatFormatting.GREEN));
    }
}
