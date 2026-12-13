package dev.oneforallsurvival.police.poster;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;

/** L'affiche en main : vierge, ou tirage d'une affaire ouverte (copiée sur une affiche déjà posée). */
public class PosterItem extends BlockItem {

    static final String CASE = "PosterCase";

    public PosterItem(Block block, Properties properties) {
        super(block, properties);
    }

    @Override
    public void appendHoverText(ItemStack stack, Level level, List<Component> lines, TooltipFlag flag) {
        String number = stack.getTag() == null ? "" : stack.getTag().getString(CASE);
        lines.add(number.isEmpty()
                ? Component.translatable("tooltip.oneforallsurvival.wanted_poster.blank").withStyle(ChatFormatting.GRAY)
                : Component.translatable("tooltip.oneforallsurvival.wanted_poster.case", number)
                        .withStyle(ChatFormatting.GOLD));
    }
}
