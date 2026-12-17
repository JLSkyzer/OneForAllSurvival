package dev.oneforallsurvival.smoking.hookah;

import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;

/** Une chicha en objet : elle garde sa couleur et son contenu, et les annonce dans son infobulle. */
public final class HookahItem extends BlockItem {

    public HookahItem(Block block, Properties properties) {
        super(block, properties);
    }

    @Nullable
    public static DyeColor color(ItemStack stack) {
        CompoundTag tag = getBlockEntityData(stack);
        return tag == null ? null : DyeColor.byName(tag.getString("color"), null);
    }

    static void setColor(ItemStack stack, @Nullable DyeColor color) {
        if (color != null) {
            CompoundTag tag = new CompoundTag();
            tag.putString("color", color.getName());
            stack.addTagElement("BlockEntityTag", tag);
        }
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> lines, TooltipFlag flag) {
        CompoundTag tag = getBlockEntityData(stack);
        if (tag != null && tag.getInt("puffs") > 0) {
            lines.add(Component.translatable("tooltip.oneforallsurvival.hookah.puffs", tag.getInt("puffs")));
        } else if (tag != null && tag.getInt("tobacco") > 0) {
            lines.add(Component.translatable("tooltip.oneforallsurvival.hookah.tobacco", tag.getInt("tobacco")));
        }
    }
}
