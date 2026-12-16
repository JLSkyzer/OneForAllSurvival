package dev.oneforallsurvival.casino;

import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;

/** Le coffre de casino en objet : il porte le nom de son casino ({@code /casino coffre}), dit dans son infobulle. */
public final class CasinoVaultItem extends BlockItem {

    public static final String TAG = "Casino";

    public CasinoVaultItem(Block block, Properties properties) {
        super(block, properties);
    }

    /** Le coffre de ce casino, prêt à poser. */
    public static ItemStack of(String casino) {
        ItemStack stack = new ItemStack(CasinoRegistry.VAULT_ITEM.get());
        stack.getOrCreateTag().putString(TAG, casino);
        return stack;
    }

    @Nullable
    public static String casinoOf(ItemStack stack) {
        return stack.hasTag() && stack.getTag().contains(TAG) ? stack.getTag().getString(TAG) : null;
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        String casino = casinoOf(stack);
        tooltip.add(casino == null
                ? Component.translatable("item.oneforallsurvival.casino_vault.unlinked").withStyle(ChatFormatting.GRAY)
                : Component.translatable("item.oneforallsurvival.casino_vault.of", casino).withStyle(ChatFormatting.GRAY));
    }
}
