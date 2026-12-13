package dev.oneforallsurvival.police.warrant;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

/**
 * Le papier d'un mandat : le policier l'a sur lui pour ouvrir ce qu'il vise. Le papier ne fait pas foi : le serveur
 * relit son numéro dans les mandats en cours.
 */
public class WarrantItem extends Item {

    private static final String ID = "Warrant";

    public WarrantItem(Properties properties) {
        super(properties);
    }

    static void write(ItemStack stack, WarrantStore.Warrant warrant) {
        CompoundTag tag = stack.getOrCreateTag();
        tag.putInt(ID, warrant.id());
        tag.putBoolean("Zone", warrant.zone());
        tag.putString("Target", warrant.label());
        tag.putString("Reason", warrant.reason());
    }

    /** Le numéro du mandat de ce papier, 0 pour un papier vierge. */
    public static int id(ItemStack stack) {
        CompoundTag tag = stack.getTag();
        return tag == null ? 0 : tag.getInt(ID);
    }

    @Override
    public void appendHoverText(ItemStack stack, Level level, List<Component> lines, TooltipFlag flag) {
        CompoundTag tag = stack.getTag();
        if (tag == null) {
            return;
        }
        lines.add(Component.translatable("tooltip.oneforallsurvival.warrant.number", tag.getInt(ID))
                .withStyle(ChatFormatting.GOLD));
        lines.add(Component.translatable(tag.getBoolean("Zone") ? "tooltip.oneforallsurvival.warrant.zone"
                : "tooltip.oneforallsurvival.warrant.player", tag.getString("Target"))
                .withStyle(ChatFormatting.GRAY));
        lines.add(Component.literal(tag.getString("Reason")).withStyle(ChatFormatting.DARK_GRAY));
    }
}
