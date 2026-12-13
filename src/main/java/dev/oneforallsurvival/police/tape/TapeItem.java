package dev.oneforallsurvival.police.tape;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

/** Le rouleau de bande : un clic sur un bloc l'attache, un second clic à 16 blocs au plus la tend. */
public class TapeItem extends Item {

    public TapeItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        if (context.getPlayer() instanceof ServerPlayer player) {
            TapeService.attach(player, context.getItemInHand(), context.getClickLocation(),
                    context.getClickedFace());
        }
        return InteractionResult.sidedSuccess(context.getLevel().isClientSide());
    }

    @Override
    public void appendHoverText(ItemStack stack, Level level, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("tooltip.oneforallsurvival.crime_tape.use").withStyle(ChatFormatting.GRAY));
    }
}
