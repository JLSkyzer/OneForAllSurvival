package dev.oneforallsurvival.farm.cellar;

import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;

/**
 * La meule en objet : son âge voyage dans l'objet ({@code BlockEntityTag}, relu à la pose) et son étage s'écrit dans
 * l'infobulle. Une meule neuve, sortie de la presse, n'a pas de données : elle est jeune.
 */
public final class CheeseWheelItem extends BlockItem {

    private static final String BLOCK_ENTITY_TAG = "BlockEntityTag";
    private static final String AGE = "age";

    public CheeseWheelItem(Block block, Properties properties) {
        super(block, properties);
    }

    /** Pose l'âge sur la pile : la meule posée repartira de cet âge. */
    public static void setAge(ItemStack stack, long age) {
        if (age <= 0) {
            return;
        }
        CompoundTag tag = stack.getOrCreateTagElement(BLOCK_ENTITY_TAG);
        tag.putLong(AGE, age);
    }

    public static long age(ItemStack stack) {
        CompoundTag tag = stack.getTagElement(BLOCK_ENTITY_TAG);
        return tag == null ? 0 : tag.getLong(AGE);
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip,
            net.minecraft.world.item.TooltipFlag flag) {
        CheeseStage stage = CellarRules.stage(age(stack), CellarConfig.agedAfterTicks(), CellarConfig.oldAfterTicks());
        tooltip.add(Component.translatable("cheese.oneforallsurvival.stage." + stage.getSerializedName())
                .withStyle(ChatFormatting.GOLD));
        tooltip.add(Component.translatable("cheese.oneforallsurvival.wheel_hint").withStyle(ChatFormatting.GRAY));
    }
}
