package dev.oneforallsurvival.medical;

import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

/**
 * Le bandage de fortune (cahier du médecin, 38 bis) : premiers secours libres à tous, fabriqués sur la table. L'objet
 * ne fait rien seul : son soin (1 cœur, plafond du réglage {@code firstAidCeiling} : la moitié d'une partie, 3 s) vient des données {@code medical_items}
 * et passe par le soin ciblé du mod ({@link CareGate}, {@link TreatmentService}).
 */
public final class MakeshiftBandageItem extends Item {

    public MakeshiftBandageItem(Properties properties) {
        super(properties.stacksTo(16));
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.oneforallsurvival.makeshift_bandage").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("tooltip.oneforallsurvival.makeshift_bandage.use")
                .withStyle(ChatFormatting.GRAY));
    }
}
