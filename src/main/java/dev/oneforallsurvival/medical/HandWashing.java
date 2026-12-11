package dev.oneforallsurvival.medical;

import dev.oneforallsurvival.OneForAllSurvival;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.level.block.Block;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;

/**
 * Se laver les mains (lot M4, feature 43) : clic droit sur un lavabo ou un distributeur de gel (tag de blocs
 * {@code oneforallsurvival:hand_washing}), tout le monde peut le faire. Accroupi, le clic garde son effet ordinaire
 * (poser un bloc contre le lavabo).
 */
public final class HandWashing {

    public static final TagKey<Block> BLOCKS =
            TagKey.create(Registries.BLOCK, new ResourceLocation(OneForAllSurvival.MODID, "hand_washing"));

    private HandWashing() {}

    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (event.getEntity().isShiftKeyDown() || event.getEntity().isSpectator()
                || !event.getLevel().getBlockState(event.getPos()).is(BLOCKS)) {
            return;
        }
        // Les deux mains et les deux côtés : rien d'autre ne se passe avec ce clic.
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);
        if (event.getHand() != InteractionHand.MAIN_HAND || !(event.getEntity() instanceof ServerPlayer player)
                || player instanceof FakePlayer) {
            return;
        }
        player.addEffect(new MobEffectInstance(MedicalRegistry.CLEAN_HANDS.get(),
                MedicalConfig.cleanHandsMinutes() * 1200, 0, false, false, true));
        player.level().playSound(null, event.getPos(), SoundEvents.BUCKET_EMPTY, SoundSource.BLOCKS, 0.5f, 1.6f);
        player.displayClientMessage(Component.translatable("message.oneforallsurvival.hands.washed",
                MedicalConfig.cleanHandsMinutes()), true);
    }
}
