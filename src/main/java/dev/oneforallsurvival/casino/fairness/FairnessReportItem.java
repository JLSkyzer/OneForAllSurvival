package dev.oneforallsurvival.casino.fairness;

import dev.oneforallsurvival.casino.CasinoRegistry;
import dev.oneforallsurvival.identity.NameVisibility;
import dev.oneforallsurvival.police.PoliceAction;
import dev.oneforallsurvival.police.PoliceLog;
import dev.oneforallsurvival.role.RoleGate;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

/**
 * Le procès-verbal d'équité (feature 123) : la preuve qui se range au dossier (sac de preuves) et se joint au casier. Un clic
 * droit le relit ; un policier qui clique droit sur une personne le joint à son casier.
 */
public final class FairnessReportItem extends Item {

    private static final String KEY = "report";
    private static final DateTimeFormatter TIME =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").withZone(ZoneOffset.UTC);

    public FairnessReportItem(Properties properties) {
        super(properties);
    }

    public static ItemStack of(FairReport report) {
        ItemStack stack = new ItemStack(CasinoRegistry.FAIRNESS_REPORT.get());
        stack.getOrCreateTag().put(KEY, report.toTag());
        return stack;
    }

    @Nullable
    public static FairReport read(ItemStack stack) {
        CompoundTag tag = stack.getTag();
        return tag != null && tag.contains(KEY, Tag.TAG_COMPOUND) ? FairReport.fromTag(tag.getCompound(KEY)) : null;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack held = player.getItemInHand(hand);
        FairReport report = read(held);
        if (report == null) {
            return InteractionResultHolder.pass(held);
        }
        if (player instanceof ServerPlayer server) {
            FairnessControl.send(server, report, false);
        }
        return InteractionResultHolder.sidedSuccess(held, level.isClientSide());
    }

    @Override
    public InteractionResult interactLivingEntity(ItemStack stack, Player player, LivingEntity target,
            InteractionHand hand) {
        if (!(target instanceof Player)) {
            return InteractionResult.PASS;
        }
        if (player instanceof ServerPlayer police && target instanceof ServerPlayer person) {
            join(police, person, stack);
        }
        return InteractionResult.sidedSuccess(player.level().isClientSide());
    }

    /** Joint le PV au casier de {@code person} ; faux (et rien n'est écrit) sans droit, sans PV ou sur un masqué. */
    public static boolean join(ServerPlayer police, ServerPlayer person, ItemStack stack) {
        FairReport report = read(stack);
        if (report == null || !RoleGate.requirePolice(police)) {
            return false;
        }
        String text = "PV d'équité " + report.caseNumber() + " (casino " + report.casino() + ", "
                + report.game().id() + ") : " + report.verdict() + ", réglage " + report.setting().mode();
        if (NameVisibility.hidesName(person)) {
            police.displayClientMessage(
                    Component.translatable("message.oneforallsurvival.casino.fair.masked"), true);
            return false;
        }
        // Une seule ligne : le geste écrit au journal et au casier.
        PoliceLog.gesture(police, person, PoliceAction.FAIRNESS_NOTE, text);
        police.displayClientMessage(Component.translatable("message.oneforallsurvival.casino.fair.joined",
                report.caseNumber(), person.getDisplayName()), true);
        return true;
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        FairReport report = read(stack);
        if (report == null) {
            tooltip.add(Component.translatable("tooltip.oneforallsurvival.fairness_report.blank")
                    .withStyle(ChatFormatting.DARK_GRAY));
            return;
        }
        tooltip.add(Component.translatable("tooltip.oneforallsurvival.fairness_report.case", report.caseNumber(),
                TIME.format(Instant.ofEpochMilli(report.time()))).withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("tooltip.oneforallsurvival.fairness_report.game", report.casino(),
                Component.translatable(report.game().nameKey())).withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("gui.oneforallsurvival.casino.fair.verdict."
                + report.verdict().name().toLowerCase(java.util.Locale.ROOT)).withStyle(ChatFormatting.WHITE));
        tooltip.add(Component.translatable("tooltip.oneforallsurvival.fairness_report.hint")
                .withStyle(ChatFormatting.DARK_GRAY));
    }
}
