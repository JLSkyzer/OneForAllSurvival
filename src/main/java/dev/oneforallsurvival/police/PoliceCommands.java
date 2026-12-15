package dev.oneforallsurvival.police;

import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.LongArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.oneforallsurvival.economy.CoinMath;
import dev.oneforallsurvival.economy.EconomyClock;
import dev.oneforallsurvival.economy.invoice.InvoiceRegistry;
import dev.oneforallsurvival.grid.supplier.PowerPairing;
import dev.oneforallsurvival.phone.message.MessageRules;
import dev.oneforallsurvival.police.cell.CellService;
import dev.oneforallsurvival.police.warrant.WarrantRules;
import dev.oneforallsurvival.police.warrant.WarrantStore;
import dev.oneforallsurvival.police.warrant.Warrants;
import dev.oneforallsurvival.role.RoleGate;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import javax.annotation.Nullable;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.GameProfileArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.RegisterCommandsEvent;

/**
 * {@code /police}. Au métier (ou à l'équipe) : {@code record <joueur> [page]} lit un casier,
 * {@code note <joueur> <texte>} y écrit, {@code extract <joueur>} en remet un extrait (livre écrit). À l'équipe seule
 * (niveau 2) : {@code erase <joueur> <n°>}, {@code journal [joueur] [page]}, {@code release <joueur>}. Au métier aussi :
 * {@code fine list <joueur>} et {@code fine paid <n°>} (contraventions).
 *
 * <p>Un casier se désigne par un pseudo, présent ou non, jamais par un sélecteur : {@code @p} désignerait un masqué.
 */
public final class PoliceCommands {

    private static final String KEY = "command.oneforallsurvival.police.";
    private static final DateTimeFormatter TIME =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss", Locale.ROOT).withZone(ZoneOffset.UTC);
    private static final int RECORD_PAGE = 8;
    private static final int NOTE_MAX = 200;

    private PoliceCommands() {}

    public static void onRegisterCommands(RegisterCommandsEvent event) {
        register(event.getDispatcher());
    }

    static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        var root = Commands.literal("police");
        root.then(Commands.literal("journal").requires(s -> s.hasPermission(2))
                .executes(ctx -> journal(ctx, null, 1))
                .then(Commands.argument("joueur", GameProfileArgument.gameProfile())
                        .executes(ctx -> journal(ctx, GameProfileArgument.getGameProfiles(ctx, "joueur"), 1))
                        .then(Commands.argument("page", IntegerArgumentType.integer(1))
                                .executes(ctx -> journal(ctx, GameProfileArgument.getGameProfiles(ctx, "joueur"),
                                        IntegerArgumentType.getInteger(ctx, "page"))))));
        root.then(Commands.literal("record").then(name()
                .executes(ctx -> read(ctx, 1))
                .then(Commands.argument("page", IntegerArgumentType.integer(1))
                        .executes(ctx -> read(ctx, IntegerArgumentType.getInteger(ctx, "page"))))));
        root.then(Commands.literal("note").then(name()
                .then(Commands.argument("texte", StringArgumentType.greedyString()).executes(PoliceCommands::note))));
        root.then(Commands.literal("extract").then(name().executes(PoliceCommands::extract)));
        root.then(Commands.literal("erase").requires(s -> s.hasPermission(2)).then(name()
                .then(Commands.argument("numero", LongArgumentType.longArg(1)).executes(PoliceCommands::erase))));
        root.then(Commands.literal("surrender").requires(s -> s.getEntity() instanceof ServerPlayer)
                .then(Commands.argument("code", StringArgumentType.word()).executes(PoliceCommands::surrender)));
        root.then(Commands.literal("release").requires(s -> s.hasPermission(2))
                .then(Commands.argument("joueur", EntityArgument.player()).executes(PoliceCommands::release)));
        root.then(Commands.literal("fine")
                .then(Commands.literal("list").then(name().executes(PoliceCommands::fineList)))
                .then(Commands.literal("paid").then(Commands.argument("numero", StringArgumentType.word())
                        .executes(PoliceCommands::finePaid))));
        root.then(Commands.literal("warrant").requires(s -> s.hasPermission(2))
                .then(Commands.literal("player").then(name()
                        .then(Commands.argument("motif", StringArgumentType.greedyString())
                                .executes(PoliceCommands::warrantPlayer))))
                .then(Commands.literal("zone").then(Commands.argument("rayon", IntegerArgumentType.integer(1, 32))
                        .then(Commands.argument("motif", StringArgumentType.greedyString())
                                .executes(PoliceCommands::warrantZone))))
                .then(Commands.literal("revoke").then(Commands.argument("numero", IntegerArgumentType.integer(1))
                        .executes(PoliceCommands::warrantRevoke)))
                .then(Commands.literal("list").executes(PoliceCommands::warrantList)));
        root.then(Commands.literal("alert").requires(s -> s.getEntity() instanceof ServerPlayer)
                .then(Commands.literal("respond")
                        .executes(ctx -> alertRespond(ctx, 0))
                        .then(Commands.argument("numero", IntegerArgumentType.integer(1))
                                .executes(ctx -> alertRespond(ctx, IntegerArgumentType.getInteger(ctx, "numero"))))));
        dispatcher.register(root);
    }

    // --- Les alertes -----------------------------------------------------------------------------------------------

    private static int alertRespond(CommandContext<CommandSourceStack> ctx, int id) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        switch (dev.oneforallsurvival.police.alert.RoleAlerts.respond(player, id)) {
            case RESPONDED:
                return 1;
            case NOT_ALLOWED:
                ctx.getSource().sendFailure(Component.translatable(
                        dev.oneforallsurvival.police.alert.RoleAlerts.MESSAGE + "not_allowed"));
                return 0;
            default:
                ctx.getSource().sendFailure(Component.translatable(
                        dev.oneforallsurvival.police.alert.RoleAlerts.MESSAGE + "none"));
                return 0;
        }
    }

    // --- Les mandats -----------------------------------------------------------------------------------------------

    private static int warrantPlayer(CommandContext<CommandSourceStack> ctx) {
        CommandSourceStack source = ctx.getSource();
        String wanted = StringArgumentType.getString(ctx, "joueur");
        var who = Warrants.person(source.getServer(), wanted);
        if (who.isEmpty()) {
            source.sendFailure(Component.translatable(KEY + "warrant.unknown", wanted));
            return 0;
        }
        return issued(source, Warrants.issueForPlayer(source, who.get().getKey(), who.get().getValue(),
                StringArgumentType.getString(ctx, "motif")));
    }

    private static int warrantZone(CommandContext<CommandSourceStack> ctx) {
        CommandSourceStack source = ctx.getSource();
        return issued(source, Warrants.issueForZone(source, (int) Math.floor(source.getPosition().x),
                (int) Math.floor(source.getPosition().z), IntegerArgumentType.getInteger(ctx, "rayon"),
                StringArgumentType.getString(ctx, "motif")));
    }

    private static int issued(CommandSourceStack source, java.util.Optional<WarrantStore.Warrant> warrant) {
        if (warrant.isEmpty()) {
            source.sendFailure(Component.translatable(KEY + "warrant.full"));
            return 0;
        }
        if (source.getPlayer() != null) {
            Warrants.give(source.getPlayer(), warrant.get().id());
        }
        source.sendSuccess(() -> Component.translatable(KEY + "warrant.issued", warrant.get().id(),
                warrant.get().label()), false);
        return 1;
    }

    private static int warrantRevoke(CommandContext<CommandSourceStack> ctx) {
        int id = IntegerArgumentType.getInteger(ctx, "numero");
        if (!Warrants.revoke(ctx.getSource(), id, "")) {
            ctx.getSource().sendFailure(Component.translatable(KEY + "warrant.none", id));
            return 0;
        }
        ctx.getSource().sendSuccess(() -> Component.translatable(KEY + "warrant.revoked", id), false);
        return 1;
    }

    private static int warrantList(CommandContext<CommandSourceStack> ctx) {
        CommandSourceStack source = ctx.getSource();
        long now = source.getServer().overworld().getGameTime();
        var all = Warrants.active(source.getServer());
        if (all.isEmpty()) {
            source.sendSuccess(() -> Component.translatable(KEY + "warrant.empty"), false);
        }
        for (WarrantStore.Warrant w : all) {
            source.sendSuccess(() -> Component.translatable(KEY + "warrant.line", w.id(), w.label(),
                    WarrantRules.minutesLeft(w.expires(), now), w.reason()), false);
        }
        return all.size();
    }

    // --- Le casier -------------------------------------------------------------------------------------------------

    private static RequiredArgumentBuilder<CommandSourceStack, String> name() {
        return Commands.argument("joueur", StringArgumentType.word())
                .suggests((ctx, builder) -> SharedSuggestionProvider.suggest(
                        ctx.getSource().getOnlinePlayerNames(), builder));
    }

    /** Le métier ou l'équipe ; un refus est dit au joueur. Sans joueur (console), le niveau 2. */
    private static boolean allowed(CommandSourceStack source) {
        ServerPlayer player = source.getPlayer();
        return player != null ? RoleGate.requirePolice(player) : source.hasPermission(2);
    }

    /** La personne de ce pseudo : connectée, au cache des profils, ou retenue par le casier. Aucune requête réseau. */
    @Nullable
    private static GameProfile subject(CommandContext<CommandSourceStack> ctx) {
        String name = StringArgumentType.getString(ctx, "joueur");
        MinecraftServer server = ctx.getSource().getServer();
        GameProfile found = PowerPairing.knownPlayer(server, name)
                .or(() -> CriminalRecords.get(server).find(name)).orElse(null);
        if (found == null) {
            ctx.getSource().sendFailure(Component.translatable(KEY + "unknown", name));
        }
        return found;
    }

    private static int read(CommandContext<CommandSourceStack> ctx, int page) {
        CommandSourceStack source = ctx.getSource();
        if (!allowed(source)) {
            return 0;
        }
        GameProfile who = subject(ctx);
        if (who == null) {
            return 0;
        }
        List<CriminalRecords.Line> lines = new ArrayList<>(
                CriminalRecords.get(source.getServer()).lines(who.getId()));
        Collections.reverse(lines);
        int total = lines.size();
        int pages = Math.max(1, (total + RECORD_PAGE - 1) / RECORD_PAGE);
        PoliceJournal.record(source, who.getId(), who.getName(), PoliceAction.RECORD_READ, "page " + page);
        if (page > pages || total == 0) {
            source.sendSuccess(() -> Component.translatable(KEY + "record.none", who.getName()), false);
            return 1;
        }
        source.sendSuccess(() -> Component.translatable(KEY + "record.header", who.getName(), total, page, pages), false);
        int from = (page - 1) * RECORD_PAGE;
        for (CriminalRecords.Line l : lines.subList(from, Math.min(total, from + RECORD_PAGE))) {
            String key = PoliceText.endedByItself(l, who.getName()) ? "record.line_self" : "record.line";
            Component line = Component.translatable(KEY + key, l.seq(),
                    TIME.format(Instant.ofEpochMilli(l.time())), PoliceText.detail(l.action(), l.text()),
                    PoliceText.author(l));
            source.sendSuccess(() -> line, false);
        }
        return 1;
    }

    private static int note(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        CommandSourceStack source = ctx.getSource();
        ServerPlayer police = source.getPlayerOrException();
        if (!allowed(source)) {
            return 0;
        }
        GameProfile who = subject(ctx);
        if (who == null) {
            return 0;
        }
        String text = MessageRules.clean(StringArgumentType.getString(ctx, "texte"), NOTE_MAX).orElse("");
        if (text.isEmpty()) {
            source.sendFailure(Component.translatable(KEY + "note.bad", NOTE_MAX));
            return 0;
        }
        // Désigné par son pseudo, masqué ou non : refuser dirait au policier qu'il porte une cagoule en ce moment.
        CriminalRecords records = CriminalRecords.get(source.getServer());
        records.remember(who.getId(), who.getName());
        records.add(who.getId(), CriminalRecords.draft(police, PoliceAction.RECORD_NOTE, text));
        PoliceJournal.record(source, who.getId(), who.getName(), PoliceAction.RECORD_NOTE, text);
        source.sendSuccess(() -> Component.translatable(KEY + "note.done", who.getName()), false);
        return 1;
    }

    private static int extract(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        CommandSourceStack source = ctx.getSource();
        ServerPlayer police = source.getPlayerOrException();
        if (!allowed(source)) {
            return 0;
        }
        GameProfile who = subject(ctx);
        if (who == null) {
            return 0;
        }
        ItemStack book = extract(who.getName(), CriminalRecords.get(source.getServer()).lines(who.getId()),
                EconomyClock.now());
        EvidenceBagItem.giveOrDrop(police, book);
        PoliceJournal.record(source, who.getId(), who.getName(), PoliceAction.RECORD_EXTRACT, "extrait remis");
        source.sendSuccess(() -> Component.translatable(KEY + "extract.done", who.getName()), false);
        return 1;
    }

    /** Le livre écrit « Extrait de casier » de ces lignes ({@link RecordExtract}), les plus récentes d'abord. */
    public static ItemStack extract(String name, List<CriminalRecords.Line> lines, long now) {
        return RecordExtract.book(name, lines, now);
    }

    private static int erase(CommandContext<CommandSourceStack> ctx) {
        CommandSourceStack source = ctx.getSource();
        GameProfile who = subject(ctx);
        if (who == null) {
            return 0;
        }
        long seq = LongArgumentType.getLong(ctx, "numero");
        CriminalRecords records = CriminalRecords.get(source.getServer());
        CriminalRecords.Line line = records.lines(who.getId()).stream().filter(l -> l.seq() == seq).findFirst()
                .orElse(null);
        if (line == null || !records.erase(who.getId(), seq)) {
            source.sendFailure(Component.translatable(KEY + "erase.none", seq, who.getName()));
            return 0;
        }
        PoliceJournal.record(source, who.getId(), who.getName(), PoliceAction.RECORD_ERASE,
                "ligne #" + seq + " (" + line.action().name().toLowerCase(Locale.ROOT) + ")");
        source.sendSuccess(() -> Component.translatable(KEY + "erase.done", seq, who.getName()), true);
        return 1;
    }

    // --- Les contraventions ----------------------------------------------------------------------------------------

    /** Les contraventions d'une personne, la plus récente d'abord. */
    private static int fineList(CommandContext<CommandSourceStack> ctx) {
        CommandSourceStack source = ctx.getSource();
        if (!allowed(source)) {
            return 0;
        }
        GameProfile who = subject(ctx);
        if (who == null) {
            return 0;
        }
        List<InvoiceRegistry.Invoice> fines = new ArrayList<>(InvoiceRegistry.get(source.getServer())
                .owedBy(who.getId()).stream().filter(i -> FinePayee.KIND.equals(i.payeeKind())).toList());
        Collections.reverse(fines);
        if (fines.isEmpty()) {
            source.sendSuccess(() -> Component.translatable(KEY + "fine.none", who.getName()), false);
            return 1;
        }
        source.sendSuccess(() -> Component.translatable(KEY + "fine.header", who.getName(), fines.size()), false);
        for (InvoiceRegistry.Invoice fine : fines.subList(0, Math.min(fines.size(), RECORD_PAGE))) {
            Component line = Component.translatable(KEY + "fine.line", fine.shortId(),
                    FineRules.label(fine.reason()), CoinMath.format(fine.amount()), Component.translatable(
                            KEY + "fine.status." + fine.status().name().toLowerCase(Locale.ROOT)));
            source.sendSuccess(() -> line, false);
        }
        return fines.size();
    }

    private static int finePaid(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        CommandSourceStack source = ctx.getSource();
        ServerPlayer police = source.getPlayerOrException();
        if (!allowed(source)) {
            return 0;
        }
        String number = StringArgumentType.getString(ctx, "numero");
        if (!FineService.settleByHand(police, number)) {
            source.sendFailure(Component.translatable(KEY + "fine.paid.unknown", number));
            return 0;
        }
        source.sendSuccess(() -> Component.translatable(KEY + "fine.paid.done", number), false);
        return 1;
    }

    // --- Le journal ------------------------------------------------------------------------------------------------

    private static int journal(CommandContext<CommandSourceStack> ctx, @Nullable Collection<GameProfile> who,
            int page) {
        CommandSourceStack source = ctx.getSource();
        PoliceJournal journal = PoliceJournal.get(source.getServer());
        GameProfile about = who == null || who.isEmpty() ? null : who.iterator().next();
        var aboutId = about == null ? null : about.getId();
        List<PoliceJournal.Entry> lines = journal.latest(page, aboutId);
        if (lines.isEmpty()) {
            source.sendSuccess(() -> Component.translatable(KEY + "journal.none"), false);
            return 0;
        }
        int total = journal.count(aboutId);
        int pages = (total + PoliceJournal.PAGE_SIZE - 1) / PoliceJournal.PAGE_SIZE;
        source.sendSuccess(() -> Component.translatable(KEY + "journal.header", total, page, pages), false);
        for (PoliceJournal.Entry e : lines) {
            Component line = Component.translatable(KEY + "journal.line", e.seq(), TIME.format(Instant.ofEpochMilli(e.time())),
                    e.action().name().toLowerCase(Locale.ROOT), e.authorName(),
                    e.targetName().isEmpty() ? "-" : e.targetName(), e.dimension(), e.x(), e.y(), e.z(),
                    PoliceText.detail(e.action(), e.detail()));
            source.sendSuccess(() -> line, false);
        }
        return lines.size();
    }

    private static int release(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer target = EntityArgument.getPlayer(ctx, "joueur");
        ServerPlayer by = ctx.getSource().getPlayer();
        boolean cuffed = RestraintService.release(target, RestraintService.Reason.STAFF, by);
        boolean jailed = CellService.release(target, CellService.CellRelease.STAFF, by);
        if (!cuffed && !jailed) {
            ctx.getSource().sendFailure(Component.translatable(KEY + "release.not_cuffed", target.getDisplayName()));
            return 0;
        }
        ctx.getSource().sendSuccess(() -> Component.translatable(KEY + (jailed ? "release.done_cell" : "release.done"),
                target.getDisplayName()), true);
        return 1;
    }

    private static int surrender(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        return RestraintService.surrender(player, StringArgumentType.getString(ctx, "code")) ? 1 : 0;
    }
}
