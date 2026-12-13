package dev.oneforallsurvival.police.lock;

import java.util.List;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

/** La serrure et la clé : un numéro, et de quoi le lire. La pose se fait par {@link LockProtection}. */
public class LockItem extends Item {

    private final String help;

    public LockItem(Properties properties, String help) {
        super(properties);
        this.help = help;
    }

    @Override
    public void appendHoverText(ItemStack stack, Level level, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable(help).withStyle(ChatFormatting.GRAY));
        UUID id = LockCodes.read(stack);
        if (id != null) {
            lines.add(Component.translatable("tooltip.oneforallsurvival.lock.code", LockCodes.shortCode(id))
                    .withStyle(ChatFormatting.DARK_GRAY));
        }
    }
}
