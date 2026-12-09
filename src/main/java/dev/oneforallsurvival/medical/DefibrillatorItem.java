package dev.oneforallsurvival.medical;

import dev.oneforallsurvival.machine.ItemBattery;
import java.util.List;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraftforge.common.capabilities.ICapabilityProvider;
import org.jetbrains.annotations.Nullable;

/**
 * Le défibrillateur (cahier du médecin, 39) : une batterie que le choc vide ({@link MedicalConfig#defibCost()} par
 * choc). Le geste, qui relève un joueur à terre, vit dans {@link TreatmentService#startDefibrillation} : l'objet n'a
 * pas d'usage propre, il est dans le tag des soins médicaux (le médecin seul s'en sert, {@link CareGate}). Accroupi,
 * un clic droit sur une source le recharge, comme le poste à souder.
 */
public class DefibrillatorItem extends Item {

    private static final int BAR_COLOR = 0xD04030;
    static final String MESSAGE_PREFIX = "message.oneforallsurvival.defibrillator";

    public DefibrillatorItem(Properties properties) {
        super(properties);
    }

    static int capacity() {
        return MedicalConfig.defibCapacity();
    }

    /** FE contenus dans la batterie de cette pile. */
    public static int stored(ItemStack stack) {
        return ItemBattery.stored(stack, capacity());
    }

    /** Dépense un choc si la batterie le couvre ; sinon ne touche à rien et renvoie faux. */
    static boolean spendShock(ItemStack stack) {
        return ItemBattery.spend(stack, MedicalConfig.defibCost(), capacity());
    }

    @Override
    public InteractionResult onItemUseFirst(ItemStack stack, UseOnContext context) {
        return ItemBattery.useOnSource(stack, context, capacity(), MESSAGE_PREFIX);
    }

    @Override
    public ICapabilityProvider initCapabilities(ItemStack stack, @Nullable CompoundTag nbt) {
        return new ItemBattery.Provider(stack, DefibrillatorItem::capacity);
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
        return ItemBattery.barWidth(stack, capacity());
    }

    @Override
    public int getBarColor(ItemStack stack) {
        return BAR_COLOR;
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.oneforallsurvival.defibrillator.energy", stored(stack),
                capacity()));
        tooltip.add(Component.translatable("tooltip.oneforallsurvival.defibrillator.usage"));
    }
}
