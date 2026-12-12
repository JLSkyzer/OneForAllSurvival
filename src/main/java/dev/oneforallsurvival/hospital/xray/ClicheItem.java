package dev.oneforallsurvival.hospital.xray;

import dev.oneforallsurvival.identity.NameVisibility;
import dev.oneforallsurvival.medical.record.RecordText;
import java.util.List;
import java.util.Optional;
import javax.annotation.Nullable;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

/**
 * Le cliché d'une radiographie (lot M5, tâche 4) : un objet par radiographie, pile de 1, qui garde tout ce qu'il montre
 * ({@link ClicheData}). L'infobulle le dit en clair : le nom affiché, la date, et une ligne par fracture marquée,
 * cachées comprises. Le poser sur un négatoscope l'affiche en image (tâche 5).
 */
public final class ClicheItem extends Item {

    static final String TIP = "tooltip.oneforallsurvival.cliche.";
    private static final String PART_KEY = "oneforallsurvival.care.part.";

    public ClicheItem(Properties properties) {
        super(properties);
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        Optional<ClicheData> data = ClicheData.of(stack);
        if (data.isEmpty()) {
            tooltip.add(Component.translatable(TIP + "blank").withStyle(ChatFormatting.GRAY));
            return;
        }
        tooltip.addAll(lines(data.get()));
    }

    /** Les lignes de l'infobulle d'un cliché : nom, date, puis une ligne par marque (ou « aucune fracture »). */
    public static List<Component> lines(ClicheData data) {
        List<Component> lines = new java.util.ArrayList<>();
        Component name = data.patientName().isEmpty()
                ? NameVisibility.maskedName() : Component.literal(data.patientName());
        lines.add(Component.translatable(TIP + "patient", name).withStyle(ChatFormatting.GRAY));
        lines.add(Component.translatable(TIP + "date", RecordText.day(data.dayTime()), RecordText.date(data.epochMillis()))
                .withStyle(ChatFormatting.GRAY));
        if (data.marks().isEmpty()) {
            lines.add(Component.translatable(TIP + "none").withStyle(ChatFormatting.GREEN));
        }
        for (XrayRules.Mark mark : data.marks()) {
            String key = switch (mark.kind()) {
                case OPEN_FRACTURE -> "open_fracture";
                case FRACTURE -> mark.hidden() ? "hidden_fracture" : "fracture";
            };
            lines.add(Component.translatable(TIP + key, Component.translatable(PART_KEY + mark.part()))
                    .withStyle(mark.hidden() ? ChatFormatting.RED : ChatFormatting.GOLD));
        }
        return lines;
    }
}
