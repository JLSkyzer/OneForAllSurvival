package dev.oneforallsurvival.police.evidence;

import dev.oneforallsurvival.medical.record.RecordText;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

/**
 * Un échantillon de sang prélevé à l'écouvillon (lot P4, feature 55). Il dit <b>l'heure approximative des faits</b> (arrondie
 * à {@code bloodSampleRoundMinutes}) et le lieu du prélèvement. Jamais un nom, jamais un groupe sanguin (décision de Killian
 * du 11/11) : le lien avec une personne passe par l'enquête.
 */
public final class BloodSampleItem extends Item {

    private static final String ROOT = "sample";

    public BloodSampleItem(Properties properties) {
        super(properties);
    }

    public static void write(ItemStack stack, long approxEpochMillis, BlockPos place) {
        CompoundTag tag = new CompoundTag();
        tag.putLong("when", approxEpochMillis);
        tag.putLong("pos", place.asLong());
        stack.getOrCreateTag().put(ROOT, tag);
    }

    @Nullable
    public static Long when(ItemStack stack) {
        CompoundTag root = stack.getTag();
        return root != null && root.contains(ROOT) ? root.getCompound(ROOT).getLong("when") : null;
    }

    @Nullable
    public static BlockPos place(ItemStack stack) {
        CompoundTag root = stack.getTag();
        return root != null && root.contains(ROOT) ? BlockPos.of(root.getCompound(ROOT).getLong("pos")) : null;
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        Long when = when(stack);
        if (when == null) {
            tooltip.add(Component.translatable("tooltip.oneforallsurvival.blood_sample.blank")
                    .withStyle(ChatFormatting.GRAY));
            return;
        }
        BlockPos at = place(stack);
        tooltip.add(Component.translatable("tooltip.oneforallsurvival.blood_sample.when", RecordText.date(when))
                .withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("tooltip.oneforallsurvival.blood_sample.place", at.getX(), at.getY(),
                at.getZ()).withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("tooltip.oneforallsurvival.blood_sample.note")
                .withStyle(ChatFormatting.DARK_GRAY));
    }
}
