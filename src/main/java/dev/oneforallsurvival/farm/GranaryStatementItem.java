package dev.oneforallsurvival.farm;

import dev.oneforallsurvival.farm.granary.GranaryLedger;
import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import javax.annotation.Nullable;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

/**
 * Le relevé d'un grenier : les dernières lignes du registre recopiées sur une feuille. Un clic droit les lit, comme le
 * relevé de compteur il ne change plus.
 */
public final class GranaryStatementItem extends Item {

    private static final String TAG = "statement";
    private static final String KEY = "tooltip.oneforallsurvival.granary_statement.";
    private static final int TOOLTIP_LINES = 6;
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("dd/MM HH:mm", Locale.ROOT);

    public GranaryStatementItem(Properties properties) {
        super(properties);
    }

    public static ItemStack create(List<GranaryLedger.Line> lines) {
        ItemStack stack = new ItemStack(FarmRegistry.GRANARY_STATEMENT.get());
        ListTag list = new ListTag();
        for (GranaryLedger.Line line : lines) {
            CompoundTag tag = new CompoundTag();
            tag.putLong("t", line.epochMillis());
            tag.putLong("d", line.day());
            tag.putString("name", line.actorName());
            tag.putBoolean("auto", line.automatic());
            tag.putBoolean("out", line.kind() == GranaryLedger.Kind.WITHDRAW);
            tag.putString("item", line.itemId());
            tag.putInt("n", line.count());
            list.add(tag);
        }
        stack.getOrCreateTag().put(TAG, list);
        return stack;
    }

    /** Les lignes recopiées, la plus récente d'abord. */
    public static List<Component> lines(ItemStack stack) {
        List<Component> out = new ArrayList<>();
        CompoundTag root = stack.getTag();
        if (root == null) {
            return out;
        }
        ListTag list = root.getList(TAG, Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag tag = list.getCompound(i);
            ResourceLocation id = ResourceLocation.tryParse(tag.getString("item"));
            Component item = id == null || !BuiltInRegistries.ITEM.containsKey(id)
                    ? Component.literal(tag.getString("item"))
                    : BuiltInRegistries.ITEM.get(id).getDescription();
            Component who = tag.getBoolean("auto") ? Component.translatable(KEY + "automatic")
                    : Component.literal(tag.getString("name"));
            MutableComponent line = Component.translatable(KEY + (tag.getBoolean("out") ? "out" : "in"),
                    TIME.format(Instant.ofEpochMilli(tag.getLong("t")).atZone(java.time.ZoneId.systemDefault())),
                    tag.getLong("d"), who, tag.getInt("n"), item);
            out.add(line.withStyle(tag.getBoolean("out") ? ChatFormatting.GOLD : ChatFormatting.DARK_GREEN));
        }
        return out;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player instanceof ServerPlayer reader) {
            reader.sendSystemMessage(Component.translatable(KEY + "title").withStyle(ChatFormatting.BOLD));
            lines(stack).forEach(reader::sendSystemMessage);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        List<Component> lines = lines(stack);
        lines.stream().limit(TOOLTIP_LINES).forEach(tooltip::add);
        if (lines.size() > TOOLTIP_LINES) {
            tooltip.add(Component.translatable(KEY + "more", lines.size() - TOOLTIP_LINES).withStyle(ChatFormatting.GRAY));
        }
    }
}
