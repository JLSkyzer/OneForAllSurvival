package dev.oneforallsurvival.casino.fairness;

import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

/** Le contrôleur d'équité (feature 123) : un clic droit sur un jeu du casino lance le contrôle, avant l'écran du jeu. */
public final class FairnessTesterItem extends Item {

    public FairnessTesterItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult onItemUseFirst(ItemStack stack, UseOnContext context) {
        Level level = context.getLevel();
        if (!isGame(level, context)) {
            return InteractionResult.PASS;
        }
        if (level instanceof ServerLevel server && context.getPlayer() instanceof ServerPlayer player) {
            FairnessService.resolve(server, context.getClickedPos())
                    .ifPresent(ref -> FairnessControl.start(player, ref, context.getHand()));
        }
        return InteractionResult.sidedSuccess(level.isClientSide());
    }

    private static boolean isGame(Level level, UseOnContext context) {
        return level.getBlockState(context.getClickedPos()).getBlock().builtInRegistryHolder().key().location()
                .getPath().matches("(roulette_table|blackjack_table|slot_machine|dice_table)(_part)?");
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.oneforallsurvival.fairness_tester.use")
                .withStyle(ChatFormatting.GRAY));
    }
}
