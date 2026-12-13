package dev.oneforallsurvival.townhall;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.LongArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import dev.oneforallsurvival.economy.CoinMath;
import dev.oneforallsurvival.economy.EconomyCalendar;
import dev.oneforallsurvival.economy.EconomyClock;
import dev.oneforallsurvival.economy.EconomyConfig;
import dev.oneforallsurvival.economy.TreasuryAccount;
import dev.oneforallsurvival.economy.town.TreasuryActionPacket;
import dev.oneforallsurvival.farm.granary.GranaryMarket;
import dev.oneforallsurvival.farm.granary.GranaryTrade;
import dev.oneforallsurvival.grid.supplier.PowerCommands;
import dev.oneforallsurvival.grid.supplier.PowerSuppliers;
import dev.oneforallsurvival.phone.net.PhoneOperators;
import dev.oneforallsurvival.role.RoleCommands;
import dev.oneforallsurvival.role.RoleSavedData;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;

/**
 * {@code /townhall} : la ville en quelques lignes (tout le monde : maire, taxes en vigueur et du lendemain, solde du
 * trésor), {@code /townhall log [page]} (tout le monde : le registre public, la plus récente d'abord) et
 * {@code /townhall correct <numéro> <motif>} (l'équipe, niveau 2, seule : ajoute une ligne de correction, n'en efface
 * aucune), {@code /townhall tax sales|wealth <pourcent> [motif]} (le maire ou l'équipe : taxe des étals, impôt sur les
 * coffres-forts ; au lendemain),
 * {@code /townhall fines} (tout le monde : le barème des amendes), {@code /townhall fine <motif> <montant> [raison]}
 * (le maire ou l'équipe : au lendemain),
 * {@code /townhall announce <titre> | <texte>} (le maire ou l'équipe : annonce officielle) et
 * {@code /townhall announcements} (tout le monde : les dernières annonces).
 */
public final class TownHallCommands {

    private static final String KEY = "command.oneforallsurvival.townhall.";
    /** Annonces montrées par {@code /townhall announcements}. */
    private static final int ANNOUNCEMENTS_SHOWN = 10;

    /** Issue d'une correction ou d'un réglage de taxe. */
    public enum Result { DONE, NOT_ALLOWED, OUT_OF_RANGE, BAD_REASON, NO_SUCH_LINE, UNKNOWN_MOTIF }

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
                                        .executes(TownHallCommands::correct))))
                .then(Commands.literal("announce")
                        .then(Commands.argument("annonce", StringArgumentType.greedyString())
                                .executes(TownHallCommands::announce)))
                .then(Commands.literal("announcements").executes(TownHallCommands::announcements))
                .then(Commands.literal("fines").executes(TownHallCommands::fines))
                .then(Commands.literal("fine")
                        .then(Commands.argument("infraction", StringArgumentType.word())
                                .suggests((ctx, builder) -> SharedSuggestionProvider.suggest(
                                        TownFines.get(ctx.getSource().getServer()).motifs().stream()
                                                .map(TownFines.Motif::id), builder))
                                .then(Commands.argument("montant", LongArgumentType.longArg())
                                        .executes(ctx -> fine(ctx, ""))
                                        .then(Commands.argument("motif", StringArgumentType.greedyString())
                                                .executes(ctx -> fine(ctx,
                                                        StringArgumentType.getString(ctx, "motif")))))))
                .then(Commands.literal("granary")
                        .executes(TownHallCommands::granary)
                        .then(Commands.literal("price")
                                .then(Commands.argument("objet",
                                                net.minecraft.commands.arguments.ResourceLocationArgument.id())
                                        .suggests((ctx, builder) -> SharedSuggestionProvider.suggestResource(
                                                net.minecraft.core.registries.BuiltInRegistries.ITEM.keySet(), builder))
                                        .then(Commands.argument("prix",
                                                        LongArgumentType.longArg(1L, GranaryMarket.MAX_PRICE))
                                                .then(Commands.argument("quantite",
                                                                IntegerArgumentType.integer(1, GranaryMarket.MAX_QUANTITY))
                                                        .executes(TownHallCommands::granaryPrice)))))
                        .then(Commands.literal("remove")
                                .then(Commands.argument("objet",
                                                net.minecraft.commands.arguments.ResourceLocationArgument.id())
                                        .suggests((ctx, builder) -> SharedSuggestionProvider.suggest(
                                                GranaryMarket.get(ctx.getSource().getServer()).offers().keySet(),
                                                builder))
                                        .executes(TownHallCommands::granaryRemove))))
                .then(Commands.literal("tax")
                        .then(Commands.literal("sales")
                                .then(Commands.argument("pourcent", IntegerArgumentType.integer())
                                        .executes(ctx -> salesTax(ctx, ""))
                                        .then(Commands.argument("motif", StringArgumentType.greedyString())
                                                .executes(ctx -> salesTax(ctx,
                                                        StringArgumentType.getString(ctx, "motif"))))))
                        .then(Commands.literal("wealth")
                                .then(Commands.argument("pourcent", IntegerArgumentType.integer())
                                        .executes(ctx -> wealthTax(ctx, ""))
                                        .then(Commands.argument("motif", StringArgumentType.greedyString())
                                                .executes(ctx -> wealthTax(ctx,
                                                        StringArgumentType.getString(ctx, "motif"))))))));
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
        TownTaxes taxes = TownTaxes.get(server);
        out.append("\n").append(tax("sales", taxes.salesPercent(),
                taxes.nextSalesPercent().orElse(taxes.salesPercent())));
        out.append("\n").append(tax("wealth", taxes.wealthPercent(),
                taxes.nextWealthPercent().orElse(taxes.wealthPercent())));
        out.append("\n").append(tax("power", power.taxPercent(), power.nextTaxPercent().orElse(power.taxPercent())));
        out.append("\n").append(tax("phone", phone.taxPercent(), phone.nextTaxPercent().orElse(phone.taxPercent())));
        out.append("\n").append(Component.translatable(KEY + "treasury",
                CoinMath.format(TreasuryAccount.get(server).total())));
        Announcements.get(server).latest().ifPresent(a -> out.append("\n").append(Component.translatable(
                KEY + "last_announcement", Component.literal(a.title()), Component.literal(a.text()))));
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

    // --- /townhall tax sales ---------------------------------------------------------------------------------------

    private static int salesTax(CommandContext<CommandSourceStack> ctx, String reason) {
        CommandSourceStack source = ctx.getSource();
        Result result = setSalesTax(source, TownTaxes.get(source.getServer()),
                IntegerArgumentType.getInteger(ctx, "pourcent"), reason);
        return result == Result.DONE ? 1 : 0;
    }

    /**
     * Fixe la taxe des étals du lendemain ({@code taxes}) et l'inscrit au registre. Le maire ou l'équipe
     * ({@link PowerCommands#mayGovern}), de 0 à {@code salesTaxMaxPercent}, motif facultatif. Un refus n'écrit rien.
     */
    public static Result setSalesTax(CommandSourceStack source, TownTaxes taxes, int percent, String rawReason) {
        if (!PowerCommands.mayGovern(source)) {
            source.sendFailure(Component.translatable(KEY + "sales_tax.denied"));
            return Result.NOT_ALLOWED;
        }
        Optional<String> reason = TownHall.reasonOrRefuse(source, rawReason);
        if (reason.isEmpty()) {
            return Result.BAD_REASON;
        }
        int max = EconomyConfig.salesTaxMaxPercent();
        if (percent < 0 || percent > max) {
            source.sendFailure(Component.translatable(KEY + "sales_tax.range", max));
            return Result.OUT_OF_RANGE;
        }
        int before = taxes.nextSalesPercent().orElse(taxes.salesPercent());
        taxes.setNextSalesPercent(percent);
        TownHall.decided(source, RecordSubject.SALES_TAX, "", Integer.toString(before), Integer.toString(percent), 0L,
                reason.get());
        source.sendSuccess(() -> Component.translatable(KEY + "sales_tax.set", percent), true);
        return Result.DONE;
    }

    // --- /townhall tax wealth --------------------------------------------------------------------------------------

    private static int wealthTax(CommandContext<CommandSourceStack> ctx, String reason) {
        CommandSourceStack source = ctx.getSource();
        Result result = setWealthTax(source, TownTaxes.get(source.getServer()),
                IntegerArgumentType.getInteger(ctx, "pourcent"), reason);
        return result == Result.DONE ? 1 : 0;
    }

    /**
     * Fixe le taux du lendemain de l'impôt sur les coffres-forts et les pièces portées et l'inscrit au registre. Le maire
     * ou l'équipe, de 0 à {@code wealthTaxMaxPercent}, motif facultatif. Un refus n'écrit rien.
     */
    public static Result setWealthTax(CommandSourceStack source, TownTaxes taxes, int percent, String rawReason) {
        if (!PowerCommands.mayGovern(source)) {
            source.sendFailure(Component.translatable(KEY + "wealth_tax.denied"));
            return Result.NOT_ALLOWED;
        }
        Optional<String> reason = TownHall.reasonOrRefuse(source, rawReason);
        if (reason.isEmpty()) {
            return Result.BAD_REASON;
        }
        int max = EconomyConfig.wealthTaxMaxPercent();
        if (percent < 0 || percent > max) {
            source.sendFailure(Component.translatable(KEY + "wealth_tax.range", max));
            return Result.OUT_OF_RANGE;
        }
        int before = taxes.nextWealthPercent().orElse(taxes.wealthPercent());
        taxes.setNextWealthPercent(percent);
        TownHall.decided(source, RecordSubject.WEALTH_TAX, "", Integer.toString(before), Integer.toString(percent), 0L,
                reason.get());
        source.sendSuccess(() -> Component.translatable(KEY + "wealth_tax.set", percent), true);
        return Result.DONE;
    }

    // --- /townhall fines, /townhall fine ---------------------------------------------------------------------------

    private static int fines(CommandContext<CommandSourceStack> ctx) {
        CommandSourceStack source = ctx.getSource();
        List<TownFines.Motif> motifs = TownFines.get(source.getServer()).motifs();
        if (motifs.isEmpty()) {
            source.sendSuccess(() -> Component.translatable(KEY + "fines.empty"), false);
            return 1;
        }
        MutableComponent out = Component.translatable(KEY + "fines.header");
        for (TownFines.Motif m : motifs) {
            Component label = Component.literal(m.label());
            out.append("\n").append(m.next().isEmpty() || m.next().getAsLong() == m.amount()
                    ? Component.translatable(KEY + "fines.line", label, CoinMath.format(m.amount()), m.id())
                    : Component.translatable(KEY + "fines.line_next", label, CoinMath.format(m.amount()),
                            CoinMath.format(m.next().getAsLong()), m.id()));
        }
        source.sendSuccess(() -> out, false);
        return motifs.size();
    }

    private static int fine(CommandContext<CommandSourceStack> ctx, String reason) {
        CommandSourceStack source = ctx.getSource();
        Result result = setFine(source, TownFines.get(source.getServer()),
                StringArgumentType.getString(ctx, "infraction"), LongArgumentType.getLong(ctx, "montant"), reason);
        return result == Result.DONE ? 1 : 0;
    }

    /**
     * Fixe le montant du lendemain d'un motif du barème et l'inscrit au registre. Le maire ou l'équipe, de 0 à
     * {@code fineMaxAmount}, motif facultatif. Un refus n'écrit rien.
     */
    public static Result setFine(CommandSourceStack source, TownFines fines, String id, long amount,
            String rawReason) {
        if (!PowerCommands.mayGovern(source)) {
            source.sendFailure(Component.translatable(KEY + "fine.denied"));
            return Result.NOT_ALLOWED;
        }
        Optional<String> reason = TownHall.reasonOrRefuse(source, rawReason);
        if (reason.isEmpty()) {
            return Result.BAD_REASON;
        }
        Optional<TownFines.Motif> motif = fines.motif(id);
        if (motif.isEmpty()) {
            source.sendFailure(Component.translatable(KEY + "fine.unknown", id));
            return Result.UNKNOWN_MOTIF;
        }
        long max = EconomyConfig.fineMaxAmount();
        if (amount < 0L || amount > max) {
            source.sendFailure(Component.translatable(KEY + "fine.range", CoinMath.format(max)));
            return Result.OUT_OF_RANGE;
        }
        long before = motif.get().next().orElse(motif.get().amount());
        fines.setNext(id, amount);
        TownHall.decided(source, RecordSubject.FINE_SCALE, motif.get().label(), Long.toString(before),
                Long.toString(amount), 0L, reason.get());
        source.sendSuccess(() -> Component.translatable(KEY + "fine.set", Component.literal(motif.get().label()),
                CoinMath.format(amount)), true);
        return Result.DONE;
    }

    // --- /townhall announce ----------------------------------------------------------------------------------------

    private static int announce(CommandContext<CommandSourceStack> ctx) {
        CommandSourceStack source = ctx.getSource();
        Announcements.Outcome outcome = announce(source, Announcements.get(source.getServer()),
                StringArgumentType.getString(ctx, "annonce"));
        return outcome == Announcements.Outcome.PUBLISHED ? 1 : 0;
    }

    /**
     * Publie « titre | texte » : le maire ou l'équipe ({@link PowerCommands#mayGovern}), au plafond du jour. Une annonce
     * publiée s'inscrit au registre, puis part au chat et sur Écho. Un refus dit pourquoi à la source et n'écrit rien.
     */
    public static Announcements.Outcome announce(CommandSourceStack source, Announcements store, String raw) {
        if (!PowerCommands.mayGovern(source)) {
            return refuse(source, Announcements.Outcome.NOT_ALLOWED, Component.translatable(KEY + "announce.denied"));
        }
        Optional<String[]> parts = AnnouncementRules.split(raw);
        if (parts.isEmpty()) {
            return refuse(source, Announcements.Outcome.NO_SEPARATOR,
                    Component.translatable(KEY + "announce.no_separator"));
        }
        return announce(source, store, parts.get()[0], parts.get()[1]);
    }

    /** Comme {@link #announce(CommandSourceStack, Announcements, String)}, titre et texte déjà séparés (bureau). */
    public static Announcements.Outcome announce(CommandSourceStack source, Announcements store, String title,
            String text) {
        if (!PowerCommands.mayGovern(source)) {
            return refuse(source, Announcements.Outcome.NOT_ALLOWED, Component.translatable(KEY + "announce.denied"));
        }
        long now = EconomyClock.now();
        Announcements.Published published = store.publish(RecordAuthor.of(source), title, text, now);
        if (published.announcement() == null) {
            Component why = switch (published.outcome()) {
                case EMPTY -> Component.translatable(KEY + "announce.empty");
                case TOO_LONG -> Component.translatable(KEY + "announce.too_long",
                        EconomyConfig.announcementTitleMax(), EconomyConfig.announcementTextMax());
                case DAILY_LIMIT -> Component.translatable(KEY + "announce.daily_limit",
                        EconomyConfig.mayorAnnouncementsPerDay());
                default -> Component.translatable(KEY + "announce.denied");
            };
            return refuse(source, published.outcome(), why);
        }
        Announcements.Announcement a = published.announcement();
        TownHall.decided(source, RecordSubject.ANNOUNCEMENT, a.title(), "", "", 0L, a.text());
        AnnouncementDelivery.deliver(source.getServer(), store, a);
        source.sendSuccess(() -> Component.translatable(KEY + "announce.done", store.manualToday(now),
                EconomyConfig.mayorAnnouncementsPerDay()), true);
        return Announcements.Outcome.PUBLISHED;
    }

    private static Announcements.Outcome refuse(CommandSourceStack source, Announcements.Outcome outcome,
            Component why) {
        source.sendFailure(why);
        return outcome;
    }

    private static int announcements(CommandContext<CommandSourceStack> ctx) {
        CommandSourceStack source = ctx.getSource();
        List<Announcements.Announcement> recent = Announcements.get(source.getServer()).recent(ANNOUNCEMENTS_SHOWN);
        if (recent.isEmpty()) {
            source.sendSuccess(() -> Component.translatable(KEY + "announcements.empty"), false);
            return 1;
        }
        MutableComponent out = Component.translatable(KEY + "announcements.header");
        for (Announcements.Announcement a : recent) {
            out.append("\n").append(Component.literal(AnnouncementTexts.line(a, EconomyCalendar.configuredZone())));
        }
        source.sendSuccess(() -> out, false);
        return recent.size();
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

    // --- /townhall granary -----------------------------------------------------------------------------------------

    /** Les offres de la ville, à tous. */
    private static int granary(CommandContext<CommandSourceStack> ctx) {
        CommandSourceStack source = ctx.getSource();
        Map<String, GranaryMarket.Offer> offers = GranaryMarket.get(source.getServer()).offers();
        MutableComponent out = Component.translatable(KEY + (offers.isEmpty() ? "granary.empty" : "granary.title"));
        offers.forEach((item, offer) -> out.append("\n").append(Component.translatable(KEY + "granary.line",
                net.minecraft.core.registries.BuiltInRegistries.ITEM.get(new ResourceLocation(item)).getDescription(),
                CoinMath.format(offer.price()), offer.remaining())));
        source.sendSuccess(() -> out, false);
        return 1;
    }

    private static int granaryPrice(CommandContext<CommandSourceStack> ctx) {
        CommandSourceStack source = ctx.getSource();
        if (!PowerCommands.mayGovern(source)) {
            source.sendFailure(Component.translatable(KEY + "granary.denied"));
            return 0;
        }
        ResourceLocation id = net.minecraft.commands.arguments.ResourceLocationArgument.getId(ctx, "objet");
        var item = net.minecraft.core.registries.BuiltInRegistries.ITEM.getOptional(id);
        if (item.isEmpty() || !GranaryTrade.setOffer(source.getServer(), RecordAuthor.of(source), item.get(),
                LongArgumentType.getLong(ctx, "prix"), IntegerArgumentType.getInteger(ctx, "quantite"), "")) {
            source.sendFailure(Component.translatable(KEY + "granary.refused_item", id.toString()));
            return 0;
        }
        source.sendSuccess(() -> Component.translatable(KEY + "granary.set", item.get().getDescription()), true);
        return 1;
    }

    private static int granaryRemove(CommandContext<CommandSourceStack> ctx) {
        CommandSourceStack source = ctx.getSource();
        if (!PowerCommands.mayGovern(source)) {
            source.sendFailure(Component.translatable(KEY + "granary.denied"));
            return 0;
        }
        String id = net.minecraft.commands.arguments.ResourceLocationArgument.getId(ctx, "objet").toString();
        if (!GranaryTrade.removeOffer(source.getServer(), RecordAuthor.of(source), id, "")) {
            source.sendFailure(Component.translatable(KEY + "granary.no_offer", id));
            return 0;
        }
        source.sendSuccess(() -> Component.translatable(KEY + "granary.removed", id), true);
        return 1;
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
