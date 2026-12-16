package dev.oneforallsurvival.casino.blackjack;

import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;

/** L'objet de la table de blackjack : il ne se fabrique pas, l'équipe le donne ; le casino se choisit à la pose. */
public final class BlackjackTableItem extends BlockItem {

    public BlackjackTableItem(Block block, Properties properties) {
        super(block, properties);
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("item.oneforallsurvival.blackjack_table.tip1").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("item.oneforallsurvival.blackjack_table.tip2").withStyle(ChatFormatting.GRAY));
    }
}
