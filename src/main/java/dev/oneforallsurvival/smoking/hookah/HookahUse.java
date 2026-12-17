package dev.oneforallsurvival.smoking.hookah;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DyeItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraftforge.items.ItemHandlerHelper;

/** Le clic droit sur une chicha : charger, vider, teindre, prendre ou rendre un tuyau. Ouvert à tous les joueurs. */
final class HookahUse {

    private static final String PREFIX = "message.oneforallsurvival.hookah.";

    private HookahUse() {}

    static InteractionResult use(Level level, BlockPos pos, Player player) {
        ItemStack held = player.getMainHandItem();
        boolean sneaking = player.isSecondaryUseActive();
        boolean tobacco = held.is(HookahRegistry.TOBACCO);
        boolean charcoal = held.is(Items.CHARCOAL);
        boolean dye = held.getItem() instanceof DyeItem;
        boolean hose = held.is(HookahRegistry.HOSE.get());
        // Avec le tuyau, seul accroupi le rend ; debout, le clic sert à aspirer.
        if (!(held.isEmpty() || tobacco || charcoal || dye || hose && sneaking)) {
            return InteractionResult.PASS;
        }
        if (level.isClientSide) {
            return InteractionResult.SUCCESS;
        }
        if (!(level.getBlockEntity(pos) instanceof HookahBlockEntity hookah) || !(player instanceof ServerPlayer server)) {
            return InteractionResult.PASS;
        }
        HookahKind kind = hookah.kind();
        HookahCharge charge = hookah.charge();
        if (hose) {
            HookahHoses.release(server);
        } else if (tobacco) {
            if (!charge.wantsTobacco(kind)) {
                say(server, "full");
            } else {
                HookahCharge next = charge.addTobacco(kind);
                take(server, held);
                hookah.setCharge(next);
                level.playSound(null, pos, SoundEvents.CROP_PLANTED, SoundSource.BLOCKS, 1.0F, 1.0F);
                say(server, next.wantsTobacco(kind) ? "more_tobacco" : "need_charcoal", next.tobacco(), kind.tobacco());
            }
        } else if (charcoal) {
            if (charge.wantsTobacco(kind)) {
                say(server, "need_tobacco", charge.tobacco(), kind.tobacco());
            } else if (!charge.wantsCharcoal(kind)) {
                say(server, "full");
            } else {
                take(server, held);
                hookah.setCharge(charge.addCharcoal(kind));
                level.playSound(null, pos, SoundEvents.FLINTANDSTEEL_USE, SoundSource.BLOCKS, 0.8F, 1.0F);
                say(server, "lit", kind.puffs());
            }
        } else if (dye) {
            DyeItem item = (DyeItem) held.getItem();
            if (hookah.color() != item.getDyeColor()) {
                hookah.setColor(item.getDyeColor());
                take(server, held);
                level.playSound(null, pos, SoundEvents.DYE_USE, SoundSource.BLOCKS, 1.0F, 1.0F);
            }
        } else if (sneaking) {
            empty(server, hookah);
        } else {
            HookahHoses.take(server, hookah);
        }
        return InteractionResult.CONSUME;
    }

    /** Accroupi, main vide : la chicha rend tabac et charbon tant qu'aucune bouffée n'a été prise. */
    private static void empty(ServerPlayer player, HookahBlockEntity hookah) {
        HookahCharge charge = hookah.charge();
        if (charge.empty()) {
            say(player, "nothing");
            return;
        }
        if (!charge.returnable(hookah.kind())) {
            say(player, "started", charge.puffs());
            return;
        }
        hookah.setCharge(HookahCharge.EMPTY);
        if (charge.tobacco() > 0) {
            HookahRegistry.tobaccoItem().ifPresent(item ->
                    ItemHandlerHelper.giveItemToPlayer(player, new ItemStack(item, charge.tobacco())));
        }
        if (charge.charcoal()) {
            ItemHandlerHelper.giveItemToPlayer(player, new ItemStack(Items.CHARCOAL));
        }
    }

    private static void take(ServerPlayer player, ItemStack held) {
        if (!player.getAbilities().instabuild) {
            held.shrink(1);
        }
    }

    static void say(ServerPlayer player, String key, Object... args) {
        player.displayClientMessage(Component.translatable(PREFIX + key, args), true);
    }
}
