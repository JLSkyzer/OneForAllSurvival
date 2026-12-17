package dev.oneforallsurvival.casino;

import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import dev.oneforallsurvival.casino.fairness.FairBook;
import dev.oneforallsurvival.casino.fairness.FairnessData;
import dev.oneforallsurvival.casino.fairness.FairnessService;
import dev.oneforallsurvival.casino.fairness.RigSetting;
import dev.oneforallsurvival.economy.CoinMath;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.GameProfileArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;

/**
 * Les commandes du casino : {@code /casino creer|coffre|selection|statut|pnj|suivi|registre|alertes|info}. L'équipe (niveau 2)
 * crée les casinos, donne leurs coffres, accorde le statut et pose les PNJ ; un gérant lit le suivi et le registre de son
 * casino ; {@code info} est ouvert à tous (son propre statut). Un nom avec une espace se met entre guillemets.
 */
public final class CasinoCommands {

    private static final String K = "command.oneforallsurvival.casino.";
    private static final DateTimeFormatter TIME =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss").withZone(ZoneId.systemDefault());
    /** Rayon de recherche du PNJ visé par {@code pnj nom|apparence|retirer}, en blocs. */
    private static final double NPC_REACH = 6.0D;

    private static final SuggestionProvider<CommandSourceStack> CASINOS = (ctx, builder) ->
            SharedSuggestionProvider.suggest(CasinoAccounts.get(ctx.getSource().getServer()).names().stream()
                    .map(name -> name.contains(" ") ? "\"" + name + "\"" : name), builder);

    @SubscribeEvent
    public void onRegisterCommands(RegisterCommandsEvent event) {
        register(event.getDispatcher());
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(casino());
    }

    private static com.mojang.brigadier.builder.RequiredArgumentBuilder<CommandSourceStack, String> nameArg() {
        return Commands.argument("casino", StringArgumentType.string()).suggests(CASINOS);
    }

    private static LiteralArgumentBuilder<CommandSourceStack> casino() {
        return Commands.literal("casino")
                .then(Commands.literal("creer").requires(s -> s.hasPermission(2))
                        .then(Commands.argument("nom", StringArgumentType.string()).executes(CasinoCommands::create)))
                .then(Commands.literal("coffre").requires(s -> s.hasPermission(2))
                        .then(nameArg().executes(CasinoCommands::giveVault)))
                .then(Commands.literal("selection").requires(s -> s.hasPermission(2))
                        .then(nameArg().executes(CasinoCommands::select)))
                .then(Commands.literal("statut").requires(s -> s.hasPermission(2))
                        .then(Commands.literal("add").then(Commands.argument("joueur", GameProfileArgument.gameProfile())
                                .then(nameArg().executes(ctx -> status(ctx, true)))))
                        .then(Commands.literal("remove").then(Commands.argument("joueur", GameProfileArgument.gameProfile())
                                .then(nameArg().executes(ctx -> status(ctx, false)))))
                        .then(Commands.literal("list").executes(ctx -> listStatus(ctx, null))
                                .then(nameArg().executes(ctx -> listStatus(ctx, StringArgumentType.getString(ctx, "casino"))))))
                .then(Commands.literal("pnj").requires(s -> s.hasPermission(2))
                        .then(Commands.literal("vendeur").executes(ctx -> spawn(ctx, CasinoNpcEntity.VENDOR, null))
                                .then(nameArg().executes(ctx -> spawn(ctx, CasinoNpcEntity.VENDOR,
                                        StringArgumentType.getString(ctx, "casino")))))
                        .then(Commands.literal("racheteur").executes(ctx -> spawn(ctx, CasinoNpcEntity.BUYER, null))
                                .then(nameArg().executes(ctx -> spawn(ctx, CasinoNpcEntity.BUYER,
                                        StringArgumentType.getString(ctx, "casino")))))
                        .then(Commands.literal("nom").then(Commands.argument("texte", StringArgumentType.greedyString())
                                .executes(CasinoCommands::renameNpc)))
                        .then(Commands.literal("apparence").executes(CasinoCommands::lookNpc))
                        .then(Commands.literal("retirer").executes(CasinoCommands::removeNpc)))
                .then(Commands.literal("suivi").executes(ctx -> follow(ctx, null))
                        .then(nameArg().executes(ctx -> follow(ctx, StringArgumentType.getString(ctx, "casino")))))
                .then(Commands.literal("triche").requires(s -> s.hasPermission(2))
                        .then(Commands.literal("voir").executes(CasinoCommands::rigged))
                        .then(Commands.literal("annuler").then(nameArg().executes(CasinoCommands::cancelRig)))
                        .then(Commands.literal("historique").then(nameArg().executes(CasinoCommands::rigHistory))))
                .then(Commands.literal("registre")
                        .then(nameArg().executes(ctx -> ledger(ctx, StringArgumentType.getString(ctx, "casino"), 1))
                                .then(Commands.argument("page", IntegerArgumentType.integer(1)).executes(ctx -> ledger(ctx,
                                        StringArgumentType.getString(ctx, "casino"),
                                        IntegerArgumentType.getInteger(ctx, "page"))))))
                .then(dev.oneforallsurvival.casino.discord.DiscordCommands.node())
                .then(Commands.literal("info").executes(CasinoCommands::info));
    }

    private static boolean isStaff(CommandSourceStack source) {
        return source.hasPermission(2);
    }

    private static int fail(CommandContext<CommandSourceStack> ctx, String key, Object... args) {
        ctx.getSource().sendFailure(Component.translatable(K + key, args));
        return 0;
    }

    private static int ok(CommandContext<CommandSourceStack> ctx, String key, Object... args) {
        ctx.getSource().sendSuccess(() -> Component.translatable(K + key, args), false);
        return 1;
    }

    // ---------------------------------------------------------------------------------------------

    private static int create(CommandContext<CommandSourceStack> ctx) {
        String name = StringArgumentType.getString(ctx, "nom");
        CasinoAccounts accounts = CasinoAccounts.get(ctx.getSource().getServer());
        return switch (accounts.create(name)) {
            case OK -> ok(ctx, "created", name);
            case EXISTS -> fail(ctx, "exists", name);
            case BAD_NAME -> fail(ctx, "bad_name", CasinoAccounts.MIN_NAME, CasinoAccounts.MAX_NAME);
        };
    }

    private static Optional<String> known(CommandContext<CommandSourceStack> ctx, String name) {
        Optional<String> display = CasinoAccounts.get(ctx.getSource().getServer()).displayName(name);
        if (display.isEmpty()) {
            fail(ctx, "unknown", name);
        }
        return display;
    }

    private static int giveVault(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        Optional<String> name = known(ctx, StringArgumentType.getString(ctx, "casino"));
        if (name.isEmpty()) {
            return 0;
        }
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        player.getInventory().placeItemBackInInventory(CasinoVaultItem.of(name.get()));
        return ok(ctx, "vault_given", name.get());
    }

    private static int select(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        Optional<String> name = known(ctx, StringArgumentType.getString(ctx, "casino"));
        if (name.isEmpty()) {
            return 0;
        }
        CasinoSelection.select(ctx.getSource().getPlayerOrException().getUUID(), name.get());
        return ok(ctx, "selected", name.get());
    }

    private static int status(CommandContext<CommandSourceStack> ctx, boolean add) throws CommandSyntaxException {
        Optional<String> name = known(ctx, StringArgumentType.getString(ctx, "casino"));
        if (name.isEmpty()) {
            return 0;
        }
        Collection<GameProfile> profiles = GameProfileArgument.getGameProfiles(ctx, "joueur");
        MinecraftServer server = ctx.getSource().getServer();
        CasinoAccounts accounts = CasinoAccounts.get(server);
        int done = 0;
        for (GameProfile profile : profiles) {
            String label = profile.getName();
            String actor = ctx.getSource().getTextName();
            UUID actorId = ctx.getSource().getEntity() instanceof Player p ? p.getUUID() : null;
            if (add) {
                CasinoAccounts.AddManager result = accounts.addManager(profile.getId(), name.get());
                if (result instanceof CasinoAccounts.AddManager.Ok) {
                    accounts.note(name.get(), new CasinoLedger.Line(System.currentTimeMillis(), actorId, actor,
                            CasinoLedger.Kind.STATUS_ADDED, 0L, label));
                    ok(ctx, "status_added", label, name.get());
                    done++;
                } else if (result instanceof CasinoAccounts.AddManager.Elsewhere elsewhere) {
                    fail(ctx, "status_elsewhere", label, elsewhere.casino());
                } else {
                    fail(ctx, "status_already", label, name.get());
                }
            } else if (accounts.removeManager(profile.getId(), name.get())) {
                accounts.note(name.get(), new CasinoLedger.Line(System.currentTimeMillis(), actorId, actor,
                        CasinoLedger.Kind.STATUS_REMOVED, 0L, label));
                ok(ctx, "status_removed", label, name.get());
                done++;
            } else {
                fail(ctx, "status_none", label, name.get());
            }
        }
        return done;
    }

    private static String playerName(MinecraftServer server, UUID id) {
        ServerPlayer online = server.getPlayerList().getPlayer(id);
        if (online != null) {
            return online.getGameProfile().getName();
        }
        return server.getProfileCache() == null ? id.toString()
                : server.getProfileCache().get(id).map(GameProfile::getName).orElse(id.toString());
    }

    private static int listStatus(CommandContext<CommandSourceStack> ctx, String only) {
        MinecraftServer server = ctx.getSource().getServer();
        CasinoAccounts accounts = CasinoAccounts.get(server);
        List<String> names = only == null ? accounts.names() : accounts.displayName(only).map(List::of).orElse(List.of());
        if (names.isEmpty()) {
            return fail(ctx, only == null ? "none" : "unknown", only);
        }
        for (String name : names) {
            List<String> who = accounts.managers(name).stream().map(id -> playerName(server, id))
                    .sorted(String.CASE_INSENSITIVE_ORDER).toList();
            ok(ctx, "status_line", name, who.isEmpty() ? Component.translatable(K + "nobody") : String.join(", ", who));
        }
        return names.size();
    }

    // ---------------------------------------------------------------------------------------------

    // --- La triche des jeux (lot C8) : l'équipe la voit et l'annule. ---------------------------------------------

    private static int rigged(CommandContext<CommandSourceStack> ctx) {
        MinecraftServer server = ctx.getSource().getServer();
        int count = 0;
        for (var e : FairnessData.get(server).all()) {
            FairBook book = e.getValue();
            RigSetting s = book.setting();
            if (!book.removed() && s.rigged()) {
                ok(ctx, "rig.line", book.casino, Component.translatable(book.game.nameKey()),
                        e.getKey().pos().toShortString(), e.getKey().dimension().location().toString(),
                        s.mode().name(), s.strength().name(), s.targetName());
                count++;
            }
        }
        if (count == 0) {
            ok(ctx, "rig.none");
        }
        return count;
    }

    private static int cancelRig(CommandContext<CommandSourceStack> ctx) {
        Optional<String> name = known(ctx, StringArgumentType.getString(ctx, "casino"));
        if (name.isEmpty()) {
            return 0;
        }
        CommandSourceStack source = ctx.getSource();
        UUID by = source.getEntity() instanceof Player p ? p.getUUID() : null;
        int count = FairnessService.cancel(source.getServer(), name.get(), by, source.getTextName());
        ok(ctx, "rig.cancelled", count, name.get());
        return count;
    }

    private static int rigHistory(CommandContext<CommandSourceStack> ctx) {
        Optional<String> name = known(ctx, StringArgumentType.getString(ctx, "casino"));
        if (name.isEmpty()) {
            return 0;
        }
        record Entry(FairBook book, net.minecraft.core.GlobalPos pos, FairBook.Change change) {}
        java.util.List<Entry> entries = new java.util.ArrayList<>();
        for (var e : FairnessData.get(ctx.getSource().getServer()).all()) {
            if (e.getValue().casino.equalsIgnoreCase(name.get())) {
                e.getValue().changes().forEach(c -> entries.add(new Entry(e.getValue(), e.getKey(), c)));
            }
        }
        entries.sort(Comparator.comparingLong((Entry e) -> e.change().time()).reversed());
        if (entries.isEmpty()) {
            ok(ctx, "rig.history_none", name.get());
            return 0;
        }
        entries.stream().limit(200).forEach(e -> ok(ctx, "rig.history_line",
                TIME.format(java.time.Instant.ofEpochMilli(e.change().time())),
                Component.translatable(e.book().game.nameKey()), e.pos().pos().toShortString(),
                e.change().setting().mode().name(), e.change().setting().strength().name(),
                e.change().setting().targetName(), e.change().whoName()));
        return entries.size();
    }

    private static int spawn(CommandContext<CommandSourceStack> ctx, int kind, String named) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        CasinoAccounts accounts = CasinoAccounts.get(ctx.getSource().getServer());
        Optional<String> casino;
        if (named != null) {
            casino = known(ctx, named);
            if (casino.isEmpty()) {
                return 0;
            }
        } else {
            casino = CasinoSelection.of(player.getUUID()).flatMap(accounts::displayName);
            if (casino.isEmpty()) {
                casino = accounts.casinoOf(player.getUUID());
            }
            if (casino.isEmpty()) {
                return fail(ctx, "npc_select_first");
            }
        }
        if (!CasinoVaultBlock.hasLive(ctx.getSource().getServer(), casino.get())) {
            return fail(ctx, "npc_no_vault", casino.get());
        }
        CasinoNpcEntity.spawn(player.serverLevel(), player.position(), player.getYRot() + 180.0F, kind, casino.get());
        return ok(ctx, kind == CasinoNpcEntity.BUYER ? "npc_buyer" : "npc_vendor", casino.get());
    }

    private static Optional<CasinoNpcEntity> nearestNpc(ServerPlayer player) {
        AABB box = player.getBoundingBox().inflate(NPC_REACH);
        return player.level().getEntitiesOfClass(CasinoNpcEntity.class, box).stream()
                .min(Comparator.comparingDouble(npc -> npc.distanceToSqr(player)));
    }

    private static int renameNpc(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        String text = StringArgumentType.getString(ctx, "texte").strip();
        if (text.isEmpty() || text.length() > 32 || text.chars().anyMatch(c -> Character.isISOControl(c) || c == 0xA7)) {
            return fail(ctx, "npc_bad_name");
        }
        Optional<CasinoNpcEntity> npc = nearestNpc(player);
        if (npc.isEmpty()) {
            return fail(ctx, "npc_none_near");
        }
        npc.get().setCustomName(Component.literal(text));
        return ok(ctx, "npc_renamed", text);
    }

    private static int lookNpc(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        Optional<CasinoNpcEntity> npc = nearestNpc(ctx.getSource().getPlayerOrException());
        if (npc.isEmpty()) {
            return fail(ctx, "npc_none_near");
        }
        npc.get().setLook(npc.get().look() + 1);
        return ok(ctx, "npc_look", npc.get().look() + 1);
    }

    private static int removeNpc(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        Optional<CasinoNpcEntity> npc = nearestNpc(ctx.getSource().getPlayerOrException());
        if (npc.isEmpty()) {
            return fail(ctx, "npc_none_near");
        }
        npc.get().discard();
        return ok(ctx, "npc_removed");
    }

    // ---------------------------------------------------------------------------------------------

    /** Le casino visé : celui donné, sinon le statut du joueur, sinon sa sélection. Les droits : équipe ou gérant du casino. */
    private static Optional<String> allowed(CommandContext<CommandSourceStack> ctx, String named) {
        CasinoAccounts accounts = CasinoAccounts.get(ctx.getSource().getServer());
        ServerPlayer player = ctx.getSource().getEntity() instanceof ServerPlayer p ? p : null;
        Optional<String> casino;
        if (named != null) {
            casino = known(ctx, named);
        } else if (player != null) {
            casino = accounts.casinoOf(player.getUUID());
            if (casino.isEmpty()) {
                casino = CasinoSelection.of(player.getUUID()).flatMap(accounts::displayName);
            }
            if (casino.isEmpty()) {
                fail(ctx, isStaff(ctx.getSource()) ? "npc_select_first" : "no_status");
            }
        } else {
            fail(ctx, "npc_select_first");
            casino = Optional.empty();
        }
        if (casino.isPresent() && !isStaff(ctx.getSource())
                && (player == null || !accounts.isManager(casino.get(), player.getUUID()))) {
            fail(ctx, "denied", casino.get());
            return Optional.empty();
        }
        return casino;
    }

    private static int follow(CommandContext<CommandSourceStack> ctx, String named) {
        Optional<String> casino = allowed(ctx, named);
        if (casino.isEmpty()) {
            return 0;
        }
        CasinoAccounts a = CasinoAccounts.get(ctx.getSource().getServer());
        String c = casino.get();
        ok(ctx, "follow_head", c, a.position(c).map(p -> p.pos().toShortString())
                .orElse(Component.translatable(K + "no_vault").getString()));
        ok(ctx, "follow_vault", CoinMath.format(a.total(c)));
        ok(ctx, "follow_chips", a.sold(c), a.redeemed(c), a.staked(c), a.paid(c));
        ok(ctx, "follow_rounds", a.rounds(c), a.staked(c), a.paid(c), a.staked(c) - a.paid(c));
        ok(ctx, "follow_circulation", a.circulationUnits(c), CoinMath.format(a.circulationValue(c)));
        int slots = dev.oneforallsurvival.casino.slots.SlotMachines.count(ctx.getSource().getServer(), c);
        if (slots > 0) {
            ok(ctx, "follow_slots", slots, dev.oneforallsurvival.casino.slots.SlotMachines.jackpotUnits(
                    ctx.getSource().getServer(), c));
        }
        ok(ctx, a.alert(c).isShort() ? "follow_short" : "follow_ok");
        return 1;
    }

    private static int ledger(CommandContext<CommandSourceStack> ctx, String named, int page) {
        Optional<String> casino = allowed(ctx, named);
        if (casino.isEmpty()) {
            return 0;
        }
        CasinoLedger ledger = CasinoAccounts.get(ctx.getSource().getServer()).ledger(casino.get());
        List<CasinoLedger.Line> lines = ledger.page(page - 1);
        ok(ctx, "ledger_head", casino.get(), page, ledger.pageCount());
        if (lines.isEmpty()) {
            return ok(ctx, "ledger_empty");
        }
        for (CasinoLedger.Line line : lines) {
            ctx.getSource().sendSuccess(() -> Component.translatable(K + "ledger_line", TIME.format(
                    java.time.Instant.ofEpochMilli(line.epochMillis())),
                    Component.translatable("casino.ledger.kind." + line.kind().name().toLowerCase(java.util.Locale.ROOT)),
                    line.actorName().isEmpty() ? "-" : line.actorName(), CoinMath.format(line.amount()), line.detail()),
                    false);
        }
        return lines.size();
    }

    private static int info(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        Optional<String> casino = CasinoAccounts.get(ctx.getSource().getServer()).casinoOf(player.getUUID());
        return casino.isPresent() ? ok(ctx, "info_status", casino.get()) : ok(ctx, "info_none");
    }
}
