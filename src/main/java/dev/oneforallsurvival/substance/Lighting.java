package dev.oneforallsurvival.substance;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.state.BlockState;

/** Allumer : un briquet dans l'autre main, ou un feu (feu, feu de camp allumé, lave) à deux blocs au plus. */
final class Lighting {

    private static final int REACH = 2;

    private Lighting() {}

    static boolean canLight(Player player, InteractionHand smoking) {
        return lighter(player, smoking).is(Items.FLINT_AND_STEEL) || nearFire(player);
    }

    private static ItemStack lighter(Player player, InteractionHand smoking) {
        return player.getItemInHand(smoking == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND
                : InteractionHand.MAIN_HAND);
    }

    private static boolean nearFire(Player player) {
        BlockPos at = player.blockPosition();
        for (BlockPos pos : BlockPos.betweenClosed(at.offset(-REACH, -1, -REACH), at.offset(REACH, 2, REACH))) {
            BlockState state = player.level().getBlockState(pos);
            if (state.is(BlockTags.FIRE) || CampfireBlock.isLitCampfire(state)
                    || state.getFluidState().is(net.minecraft.tags.FluidTags.LAVA)) {
                return true;
            }
        }
        return false;
    }

    /** Le bruit du briquet, et son usure s'il a servi. */
    static void strike(ServerPlayer player, InteractionHand smoking) {
        ItemStack lighter = lighter(player, smoking);
        if (lighter.is(Items.FLINT_AND_STEEL)) {
            lighter.hurtAndBreak(1, player, p -> {});
        }
        player.level().playSound(null, player.blockPosition(), SoundEvents.FLINTANDSTEEL_USE, SoundSource.PLAYERS,
                0.7F, 1.1F);
    }
}
