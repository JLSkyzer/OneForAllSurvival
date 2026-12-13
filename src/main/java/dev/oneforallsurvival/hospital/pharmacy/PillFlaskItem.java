package dev.oneforallsurvival.hospital.pharmacy;

import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraftforge.items.ItemHandlerHelper;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * Le flacon plein : une sorte de pilule et son nombre (NBT). Accroupi, clic droit : les pilules vont à l'inventaire (le
 * surplus tombe aux pieds) et le flacon vide reste en main. Tout le monde peut verser un flacon reçu.
 */
public final class PillFlaskItem extends Item {

    private static final String TAG_PILL = "pill";
    private static final String TAG_COUNT = "count";

    public PillFlaskItem(Properties properties) {
        super(properties);
    }

    /** Un flacon de {@code count} pilules de cette sorte. */
    public static ItemStack of(ResourceLocation pill, int count) {
        ItemStack stack = new ItemStack(PharmacyRegistry.FLASK.get());
        CompoundTag tag = stack.getOrCreateTag();
        tag.putString(TAG_PILL, pill.toString());
        tag.putInt(TAG_COUNT, Math.max(1, count));
        return stack;
    }

    /** La pilule du flacon, ou {@code null} (flacon sans contenu, pilule disparue du jeu). */
    @Nullable
    public static Item pillOf(ItemStack stack) {
        CompoundTag tag = stack.getTag();
        ResourceLocation id = tag == null ? null : ResourceLocation.tryParse(tag.getString(TAG_PILL));
        return id != null && ForgeRegistries.ITEMS.containsKey(id) ? ForgeRegistries.ITEMS.getValue(id) : null;
    }

    public static int countOf(ItemStack stack) {
        CompoundTag tag = stack.getTag();
        return tag == null ? 0 : tag.getInt(TAG_COUNT);
    }

    /**
     * Verse ce flacon, tenu dans cette main : le flacon vide prend sa place <b>avant</b> que les pilules partent (elles
     * ne peuvent pas atterrir dans la case du flacon), puis les pilules vont à l'inventaire. Faux, sans rien changer,
     * pour un flacon sans contenu ou qui n'est plus dans la main.
     */
    public static boolean pour(ItemStack flask, Player player, InteractionHand hand) {
        Item pill = pillOf(flask);
        int count = countOf(flask);
        if (pill == null || count <= 0 || player.getItemInHand(hand) != flask) {
            return false;
        }
        player.setItemInHand(hand, new ItemStack(PharmacyRegistry.EMPTY_FLASK.get()));
        ItemStack template = new ItemStack(pill);
        int poured = count;
        while (count > 0) {
            int n = Math.min(count, template.getMaxStackSize());
            ItemHandlerHelper.giveItemToPlayer(player, template.copyWithCount(n));
            count -= n;
        }
        player.level().playSound(null, player.blockPosition(), SoundEvents.BOTTLE_EMPTY, SoundSource.PLAYERS, 0.5f, 1.6f);
        player.displayClientMessage(Component.translatable("message.oneforallsurvival.pharmacy.poured", poured,
                pill.getDescription()), true);
        return true;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!player.isShiftKeyDown() || pillOf(stack) == null) {
            return InteractionResultHolder.pass(stack);
        }
        if (!level.isClientSide) {
            pour(stack, player, hand);
        }
        return InteractionResultHolder.sidedSuccess(player.getItemInHand(hand), level.isClientSide);
    }

    @Override
    public Component getName(ItemStack stack) {
        Item pill = pillOf(stack);
        return pill == null ? super.getName(stack)
                : Component.translatable(getDescriptionId(stack) + ".named", pill.getDescription());
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> lines, TooltipFlag flag) {
        if (pillOf(stack) != null) {
            lines.add(Component.translatable("tooltip.oneforallsurvival.pharmacy.flask", countOf(stack))
                    .withStyle(ChatFormatting.GRAY));
            lines.add(Component.translatable("tooltip.oneforallsurvival.pharmacy.pour")
                    .withStyle(ChatFormatting.DARK_GRAY));
        }
    }
}
