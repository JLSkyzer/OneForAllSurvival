package dev.oneforallsurvival.medical.record;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import javax.annotation.Nullable;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;

/**
 * La copie d'un dossier médical (lot M3, tâche 7) : un papier que le médecin remet au patient et que n'importe qui lit,
 * en clic droit. Tout est dans la pile (patient, médecin, date, lignes), sans identifiant de joueur ; elle ne se met pas
 * à jour.
 */
public final class MedicalCopyItem extends Item {

    private static final String ROOT = "record";
    private static final String TIP = "tooltip.oneforallsurvival.medical_copy.";

    public MedicalCopyItem(Properties properties) {
        super(properties);
    }

    public static void write(ItemStack stack, RecordSnapshot snapshot) {
        CompoundTag tag = new CompoundTag();
        tag.putString("patient", snapshot.patient());
        tag.putString("doctor", snapshot.doctor());
        tag.putLong("day", snapshot.dayTime());
        tag.putLong("date", snapshot.epochMillis());
        ListTag lines = new ListTag();
        for (RecordLine l : snapshot.lines()) {
            CompoundTag line = new CompoundTag();
            line.putLong("d", l.dayTime());
            line.putLong("e", l.epochMillis());
            line.putString("k", l.kind().name());
            line.putString("n", l.authorName());
            line.putString("t", l.textKey());
            ListTag args = new ListTag();
            l.args().forEach(a -> args.add(StringTag.valueOf(a)));
            line.put("args", args);
            lines.add(line);
        }
        tag.put("lines", lines);
        stack.getOrCreateTag().put(ROOT, tag);
    }

    /** Vide pour une copie vierge ; une ligne illisible est ignorée, le nombre de lignes est borné. */
    public static Optional<RecordSnapshot> read(ItemStack stack) {
        CompoundTag root = stack.getTag();
        if (root == null || !root.contains(ROOT, Tag.TAG_COMPOUND)) {
            return Optional.empty();
        }
        CompoundTag tag = root.getCompound(ROOT);
        List<RecordLine> lines = new ArrayList<>();
        for (Tag raw : tag.getList("lines", Tag.TAG_COMPOUND)) {
            CompoundTag line = (CompoundTag) raw;
            RecordKind kind = kindOf(line.getString("k"));
            if (kind == null || line.getString("t").isEmpty() || lines.size() >= 200) {
                continue;
            }
            List<String> args = new ArrayList<>();
            for (Tag a : line.getList("args", Tag.TAG_STRING)) {
                args.add(a.getAsString());
            }
            lines.add(RecordPackets.bounded(new RecordLine(0L, line.getLong("d"), line.getLong("e"), kind,
                    RecordLine.NOBODY, line.getString("n"), line.getString("t"), args)));
        }
        return Optional.of(new RecordSnapshot(tag.getString("patient"), tag.getString("doctor"), tag.getLong("day"),
                tag.getLong("date"), lines));
    }

    @Nullable
    private static RecordKind kindOf(String name) {
        for (RecordKind k : RecordKind.values()) {
            if (k.name().equals(name)) {
                return k;
            }
        }
        return null;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        Optional<RecordSnapshot> snapshot = read(stack);
        if (level.isClientSide() && snapshot.isPresent()) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                    () -> () -> dev.oneforallsurvival.medical.record.client.RecordClient.read(snapshot.get()));
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        Optional<RecordSnapshot> snapshot = read(stack);
        if (snapshot.isEmpty()) {
            tooltip.add(Component.translatable(TIP + "blank").withStyle(ChatFormatting.GRAY));
            return;
        }
        RecordSnapshot s = snapshot.get();
        Component patient = s.patient().isEmpty()
                ? dev.oneforallsurvival.identity.NameVisibility.maskedName() : Component.literal(s.patient());
        tooltip.add(Component.translatable(TIP + "patient", patient).withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable(TIP + "date", RecordText.day(s.dayTime()), RecordText.date(s.epochMillis()))
                .withStyle(ChatFormatting.GRAY));
    }
}
