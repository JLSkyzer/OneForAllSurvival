package dev.oneforallsurvival.medical.record;

import java.util.List;
import java.util.Optional;
import javax.annotation.Nullable;
import net.minecraft.ChatFormatting;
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
 * Le constat d'agression remis par un médecin (lot P4, feature 57) : un papier que n'importe qui lit, en clic droit, avec
 * la nature de la blessure, l'objet tenu, le lieu et la date des faits. Même contenu qu'une copie de dossier
 * ({@link MedicalCopyItem}) ; il ne porte jamais le nom de l'agresseur, que le serveur ne lui donne pas.
 */
public final class AssaultReportItem extends Item {

    private static final String TIP = "tooltip.oneforallsurvival.assault_report.";

    public AssaultReportItem(Properties properties) {
        super(properties);
    }

    public static void write(ItemStack stack, RecordSnapshot snapshot) {
        MedicalCopyItem.write(stack, snapshot);
    }

    public static Optional<RecordSnapshot> read(ItemStack stack) {
        return MedicalCopyItem.read(stack);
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
        tooltip.add(Component.translatable(TIP + "victim", patient).withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable(TIP + "date", RecordText.date(s.epochMillis())).withStyle(ChatFormatting.GRAY));
        for (RecordLine l : s.lines()) {
            tooltip.add(RecordText.text(l).copy().withStyle(ChatFormatting.DARK_GRAY));
        }
    }
}
