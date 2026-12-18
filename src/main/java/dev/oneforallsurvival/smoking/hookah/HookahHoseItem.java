package dev.oneforallsurvival.smoking.hookah;

import dev.oneforallsurvival.smoking.SmokingItem;
import dev.oneforallsurvival.smoking.hookah.client.HookahArmPose;
import java.util.UUID;
import java.util.function.Consumer;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;

/**
 * Le tuyau d'une chicha, dans la main de celui qui fume. Il n'existe que le temps de la prise ({@link HookahHoses}) : ni
 * fabriqué, ni donné, ni rangé. Il ne porte que le jeton de sa prise et la couleur de sa chicha.
 */
public final class HookahHoseItem extends SmokingItem {

    private static final String TOKEN = "token";
    private static final String COLOR = "color";

    public HookahHoseItem(Properties properties) {
        super(properties);
    }

    @Override
    public void initializeClient(Consumer<IClientItemExtensions> consumer) {
        consumer.accept(new HookahArmPose());
    }

    static ItemStack create(UUID token, @Nullable DyeColor color) {
        ItemStack stack = new ItemStack(HookahRegistry.HOSE.get());
        CompoundTag tag = stack.getOrCreateTag();
        tag.putUUID(TOKEN, token);
        if (color != null) {
            tag.putString(COLOR, color.getName());
        }
        return stack;
    }

    @Nullable
    static UUID token(ItemStack stack) {
        CompoundTag tag = stack.getTag();
        return stack.getItem() instanceof HookahHoseItem && tag != null && tag.hasUUID(TOKEN) ? tag.getUUID(TOKEN) : null;
    }

    @Nullable
    public static DyeColor color(ItemStack stack) {
        CompoundTag tag = stack.getTag();
        return tag == null ? null : DyeColor.byName(tag.getString(COLOR), null);
    }

    @Override
    protected boolean canPuff(ServerPlayer player, ItemStack stack) {
        HookahBlockEntity hookah = HookahHoses.hookahOf(player);
        return hookah != null && HookahHoses.owns(player, stack) && hookah.charge().lit();
    }

    @Override
    protected void puff(ServerPlayer player, ItemStack stack) {
        HookahBlockEntity hookah = HookahHoses.hookahOf(player);
        if (hookah == null) {
            return;
        }
        HookahCharge next = hookah.charge().smoke();
        hookah.setCharge(next);
        if (next.lit()) {
            HookahUse.say(player, "puffs", next.puffs());
        } else {
            HookahUse.say(player, "burnt_out");
        }
    }

    @Override
    protected void onDrawing(ServerPlayer player, ItemStack stack, boolean drawing) {
        HookahBlockEntity hookah = HookahHoses.hookahOf(player);
        if (hookah != null && HookahHoses.owns(player, stack)) {
            hookah.setDrawing(HookahHoses.outletOf(player), drawing);
        }
    }

    @Override
    protected void onDrawTick(ServerPlayer player, ItemStack stack, int drawnTicks) {
        HookahBlockEntity hookah = HookahHoses.hookahOf(player);
        if (hookah != null && hookah.charge().lit() && drawnTicks % 5 == 0) {
            BlockPos pos = hookah.getBlockPos();
            player.serverLevel().sendParticles(ParticleTypes.SMALL_FLAME, pos.getX() + 0.5D,
                    pos.getY() + hookah.kind().coalHeight(), pos.getZ() + 0.5D, 2, 0.04D, 0.01D, 0.04D, 0.0D);
        }
    }

    /** L'eau qui bouillonne. */
    @Override
    public SoundEvent getDrinkingSound() {
        return SoundEvents.BUBBLE_COLUMN_UPWARDS_INSIDE;
    }

    @Override
    public void inventoryTick(ItemStack stack, Level level, Entity entity, int slot, boolean selected) {
        // Un tuyau sans prise en cours (arrêt brutal, copie en créatif) disparaît.
        if (entity instanceof ServerPlayer player && !HookahHoses.owns(player, stack)) {
            stack.setCount(0);
        }
    }

    @Override
    public boolean canFitInsideContainerItems() {
        return false;
    }

    /** Accroupi, le clic sur la chicha atteint le bloc : c'est ainsi qu'on rend le tuyau. */
    @Override
    public boolean doesSneakBypassUse(ItemStack stack, LevelReader level, BlockPos pos, Player player) {
        return true;
    }

    @Override
    public boolean shouldCauseReequipAnimation(ItemStack oldStack, ItemStack newStack, boolean slotChanged) {
        return slotChanged || !oldStack.is(newStack.getItem());
    }
}
