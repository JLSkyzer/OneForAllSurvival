package dev.oneforallsurvival.police.evidence;

import dev.oneforallsurvival.machine.ItemBattery;
import dev.oneforallsurvival.police.PoliceConfig;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraftforge.common.capabilities.ICapabilityProvider;

/**
 * La lampe UV (lot P4, feature 55) : une batterie FE, fabriquée à l'établi d'ingénieur. Tenue en main avec de la charge,
 * elle révèle à son porteur seul les taches de sang à moins de {@code uvLampRadius} blocs ({@link UvLampService}). Aucun
 * rôle n'est exigé : seul le prélèvement est réservé à la police. Accroupi, un clic droit sur une source la recharge.
 */
public final class UvLampItem extends Item {

    static final String MESSAGE_PREFIX = "message.oneforallsurvival.uv_lamp";
    private static final int BAR_COLOR = 0x9660FF;

    public UvLampItem(Properties properties) {
        super(properties);
    }

    public static int stored(ItemStack stack) {
        return ItemBattery.stored(stack, PoliceConfig.uvLampCapacity());
    }

    /** Une lampe qui a de quoi éclairer une seconde. */
    public static boolean lit(ItemStack stack) {
        return stack.getItem() instanceof UvLampItem && stored(stack) > 0;
    }

    @Override
    public InteractionResult onItemUseFirst(ItemStack stack, UseOnContext context) {
        return ItemBattery.useOnSource(stack, context, PoliceConfig.uvLampCapacity(), MESSAGE_PREFIX);
    }

    @Override
    public ICapabilityProvider initCapabilities(ItemStack stack, @Nullable CompoundTag nbt) {
        return new ItemBattery.Provider(stack, PoliceConfig::uvLampCapacity);
    }

    @Override
    public boolean shouldCauseReequipAnimation(ItemStack oldStack, ItemStack newStack, boolean slotChanged) {
        return ItemBattery.reequip(oldStack, newStack, slotChanged);
    }

    @Override
    public boolean isBarVisible(ItemStack stack) {
        return true;
    }

    @Override
    public int getBarWidth(ItemStack stack) {
        return ItemBattery.barWidth(stack, PoliceConfig.uvLampCapacity());
    }

    @Override
    public int getBarColor(ItemStack stack) {
        return BAR_COLOR;
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.oneforallsurvival.uv_lamp.energy", stored(stack),
                PoliceConfig.uvLampCapacity()).withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("tooltip.oneforallsurvival.uv_lamp.usage", PoliceConfig.uvLampRadius())
                .withStyle(ChatFormatting.GRAY));
    }
}
