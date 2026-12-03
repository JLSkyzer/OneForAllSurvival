package dev.oneforallsurvival.identity;

import dev.oneforallsurvival.OneForAllSurvival;
import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

/**
 * La cagoule : un couvre-tête de laine noire, porté à l'emplacement du casque. Il ne protège pas ; il cache le nom de
 * celui qui le porte (tag {@code hides_identity}, voir {@link NameVisibility}).
 */
public class CagouleItem extends ArmorItem {

    /** Aucune protection, aucun enchantement, durabilité d'un casque de cuir. Texture portée : {@code cagoule_layer_1}. */
    public enum Material implements ArmorMaterial {
        CAGOULE;

        public static final int DURABILITY = 55;

        @Override
        public int getDurabilityForType(ArmorItem.Type type) {
            return DURABILITY;
        }

        @Override
        public int getDefenseForType(ArmorItem.Type type) {
            return 0;
        }

        @Override
        public int getEnchantmentValue() {
            return 0;
        }

        @Override
        public SoundEvent getEquipSound() {
            return SoundEvents.ARMOR_EQUIP_LEATHER;
        }

        @Override
        public Ingredient getRepairIngredient() {
            return Ingredient.of(Items.BLACK_WOOL);
        }

        @Override
        public String getName() {
            return OneForAllSurvival.MODID + ":cagoule";
        }

        @Override
        public float getToughness() {
            return 0.0F;
        }

        @Override
        public float getKnockbackResistance() {
            return 0.0F;
        }
    }

    public CagouleItem(Properties properties) {
        super(Material.CAGOULE, ArmorItem.Type.HELMET, properties);
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.oneforallsurvival.cagoule"));
    }
}
