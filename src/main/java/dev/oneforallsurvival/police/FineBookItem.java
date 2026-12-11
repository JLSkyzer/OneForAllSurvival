package dev.oneforallsurvival.police;

import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

/** Le carnet de contraventions (feature 60) : l'écran qu'il ouvre sur un joueur arrive avec le lot réseau. */
public final class FineBookItem extends Item {

    public FineBookItem(Properties properties) {
        super(properties);
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.oneforallsurvival.fine_book").withStyle(ChatFormatting.GRAY));
    }
}
