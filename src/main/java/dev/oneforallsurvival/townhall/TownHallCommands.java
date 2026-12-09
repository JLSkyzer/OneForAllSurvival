package dev.oneforallsurvival.townhall;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.LongArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import dev.oneforallsurvival.economy.CoinMath;
import dev.oneforallsurvival.economy.EconomyClock;
import dev.oneforallsurvival.economy.EconomyConfig;
import dev.oneforallsurvival.economy.TreasuryAccount;
import dev.oneforallsurvival.economy.town.TreasuryActionPacket;
import dev.oneforallsurvival.grid.supplier.PowerSuppliers;
import dev.oneforallsurvival.phone.net.PhoneOperators;
import dev.oneforallsurvival.role.RoleCommands;
import dev.oneforallsurvival.role.RoleSavedData;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;

/**
 * {@code /townhall} : la ville en quelques lignes (tout le monde : maire, taxes en vigueur et du lendemain, solde du
 * trésor), {@code /townhall log [page]} (tout le monde : le registre public, la plus récente d'abord) et
 * {@code /townhall correct <numéro> <motif>} (l'équipe, niveau 2, seule : ajoute une ligne de correction, n'en efface
 * aucune).
 */
public final class TownHallCommands {

    private static final String KEY = "command.oneforallsurvival.townhall.";

    /** Issue d'une correction. */
    public enum Result { DONE, NOT_ALLOWED, BAD_REASON, NO_SUCH_LINE }

    @SubscribeEvent
    public void onRegisterCommands(RegisterCommandsEvent event) {
        register(event.getDispatcher());
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("townhall")
                .executes(TownHallCommands::summary)
                .then(Commands.literal("log")
                        .executes(ctx -> log(ctx, 1))
                        .then(Commands.argument("page", IntegerArgumentType.integer(1))
                                .executes(ctx -> log(ctx, IntegerArgumentType.getInteger(ctx, "page")))))
                .then(Commands.literal("correct")
                        .then(Commands.argument("numero", LongArgumentType.longArg(1L))
                                .then(Commands.argument("motif", StringArgumentType.greedyString())
                                        .executes(TownHallCommands::correct)))));
    }

    // --- /townhall -------------------------------------------------------------------------------------------------

    private static int summary(CommandContext<CommandSourceStack> ctx) {
        CommandSourceStack source = ctx.getSource();
        MinecraftServer server = source.getServer();
        Optional<UUID> mayor = RoleSavedData.get(server).book().mayor();
        MutableComponent out = Component.translatable(KEY + "title").withStyle(ChatFormatting.BOLD);
        out.append("\n").append(mayor.isPresent()
                ? Component.translatable(KEY + "mayor", RoleCommands.playerName(server, mayor.get()))
                : Component.translatable(KEY + "no_mayor"));
        PowerSuppliers power = PowerSuppliers.get(server);
        PhoneOperators phone = PhoneOperators.get(server);
        int sales = EconomyConfig.salesTaxPercent();
        out.append("\n").append(tax("sales", sales, sales));
        out.append("\n").append(tax("power", power.taxPercent(), power.nextTaxPercent().orElse(power.taxPercent())));
        out.append("\n").append(tax("phone", phone.taxPercent(), phone.nextTaxPercent().orElse(phone.taxPercent())));
        out.append("\n").append(Component.translatable(KEY + "treasury",
                CoinMath.format(TreasuryAccount.get(server).total())));
        out.append("\n").append(Component.translatable(KEY + "read_log").withStyle(Style.EMPTY
                .withColor(ChatFormatting.AQUA).withUnderlined(true)
                .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/townhall log"))));
        source.sendSuccess(() -> out, false);
        return 1;
    }

    private static Component tax(String which, int now, int tomorrow) {
        Component name = Component.translatable(KEY + "tax." + which);
        return now == tomorrow
                ? Component.translatable(KEY + "tax", name, now)
                : Component.translatable(KEY + "tax_next", name, now, tomorrow);
    }

    // --- /townhall log ---------------------------------------------------------------------------------------------

    private static int log(CommandContext<CommandSourceStack> ctx, int page) {
        CommandSourceStack source = ctx.getSource();
        TownRecord record = TownRecord.get(source.getServer());
        int pages = record.pageCount();
        if (page > pages) {
            source.sendFailure(Component.translatable(KEY + "log.no_page", page, pages));
            return 0;
        }
        List<TownRecord.Entry> lines = record.page(page - 1);
        if (lines.isEmpty()) {
            source.sendSuccess(() -> Component.translatable(KEY + "log.empty"), false);
            return 1;
        }
        MutableComponent out = Component.translatable(KEY + "log.header", page, pages, record.lastSeq());
        for (TownRecord.Entry e : lines) {
            out.append("\n").append(Component.literal(RecordText.line(e)));
        }
        if (page < pages) {
            out.append("\n").append(Component.translatable(KEY + "log.next").withStyle(Style.EMPTY
                    .withColor(ChatFormatting.AQUA).withUnderlined(true)
                    .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/townhall log " + (page + 1)))));
        }
        source.sendSuccess(() -> out, false);
        return lines.size();
    }

    // --- /townhall correct -----------------------------------------------------------------------------------------

    private static int correct(CommandContext<CommandSourceStack> ctx) {
        CommandSourceStack source = ctx.getSource();
        Result result = correct(source, TownRecord.get(source.getServer()), LongArgumentType.getLong(ctx, "numero"),
                StringArgumentType.getString(ctx, "motif"));
        return result == Result.DONE ? 1 : 0;
    }

    /** L'équipe seule : un joueur de niveau 2 (jamais un faux joueur), la console ou le RCON. */
    public static boolean mayCorrect(CommandSourceStack source) {
        if (source.getEntity() instanceof ServerPlayer player) {
            return !(player instanceof FakePlayer) && player.hasPermissions(2);
        }
        return source.getEntity() == null && source.hasPermission(2);
    }

    /**
     * Ajoute à {@code record} une ligne de correction de la ligne {@code seq}, au motif donné (obligatoire). Un refus
     * dit pourquoi à la source et n'écrit rien.
     */
    public static Result correct(CommandSourceStack source, TownRecord record, long seq, String rawReason) {
        if (!mayCorrect(source)) {
            source.sendFailure(Component.translatable(KEY + "correct.denied"));
            return Result.NOT_ALLOWED;
        }
        Optional<String> reason = TreasuryActionPacket.validReason(rawReason);
        if (reason.isEmpty()) {
            source.sendFailure(Component.translatable(KEY + "bad_reason", EconomyConfig.treasuryReasonMax()));
            return Result.BAD_REASON;
        }
        if (record.bySeq(seq).isEmpty()) {
            source.sendFailure(Component.translatable(KEY + "correct.no_such_line", seq));
            return Result.NO_SUCH_LINE;
        }
        TownRecord.Entry line = record.correct(RecordAuthor.staff(source), seq, reason.get(), EconomyClock.now());
        source.sendSuccess(() -> Component.translatable(KEY + "correct.done", line.seq(), seq), true);
        return Result.DONE;
    }
}
