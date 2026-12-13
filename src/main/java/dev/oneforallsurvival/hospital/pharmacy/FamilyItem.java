package dev.oneforallsurvival.hospital.pharmacy;

import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

/**
 * La préparation pesée et la substance active : un objet du mod qui porte la famille de sa pilule (NBT {@code family}).
 * Deux familles ne s'empilent jamais (le NBT diffère). Aucune recette ne les produit : les machines seules.
 */
public final class FamilyItem extends Item {

    private static final String TAG_FAMILY = "family";

    /** La clé de l'infobulle qui dit où va cet objet. */
    private final String next;

    public FamilyItem(Properties properties, String next) {
        super(properties);
        this.next = NEXT + next;
    }

    /** Le préfixe des infobulles « la suite de la chaîne ». */
    static final String NEXT = "tooltip.oneforallsurvival.pharmacy.next.";

    /** Une pile de cet objet pour cette famille. */
    public static ItemStack of(Item item, String family, int count) {
        ItemStack stack = new ItemStack(item, count);
        stack.getOrCreateTag().putString(TAG_FAMILY, family);
        return stack;
    }

    /** La famille écrite sur la pile, vide s'il n'y en a pas. */
    public static String familyOf(ItemStack stack) {
        CompoundTag tag = stack.getTag();
        return tag == null ? "" : tag.getString(TAG_FAMILY);
    }

    /** Le nom d'une famille, en toutes lettres. */
    public static Component familyName(String family) {
        return Component.translatable("oneforallsurvival.pharmacy.family." + family);
    }

    @Override
    public Component getName(ItemStack stack) {
        String family = familyOf(stack);
        return family.isEmpty() ? super.getName(stack)
                : Component.translatable(getDescriptionId(stack) + ".named", familyName(family));
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> lines, TooltipFlag flag) {
        String family = familyOf(stack);
        if (!family.isEmpty()) {
            lines.add(Component.translatable("tooltip.oneforallsurvival.pharmacy.family", familyName(family))
                    .withStyle(ChatFormatting.GRAY));
        }
        lines.add(Component.translatable(next).withStyle(ChatFormatting.DARK_GRAY));
    }
}
