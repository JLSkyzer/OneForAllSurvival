package dev.oneforallsurvival.phone.echo;

import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import dev.oneforallsurvival.grid.supplier.PowerPairing;
import dev.oneforallsurvival.phone.social.ModerationLog;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.UUID;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.UuidArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.common.util.FakePlayer;

/**
 * {@code /phone echo} : la modération d'Écho par l'équipe (lot T5, tâche 3), au niveau de permission 2. Un {@link
 * FakePlayer} est refusé en première ligne, même au nom d'un membre de l'équipe (leçon du 2026-11-20). Les noms de
 * joueurs se résolvent par {@link PowerPairing#knownPlayer} (jamais une requête réseau). Les réponses ne portent jamais
 * un UUID de joueur ; le texte d'une publication n'est lu que par {@code de}, et seulement dans la réponse à l'équipe
 * (jamais au journal du serveur : aucun {@code sendSuccess} ne prévient les autres opérateurs).
 */
public final class EchoCommands {

    private static final String KEY = "command.oneforallsurvival.phone.echo.";
    /** Lignes du journal montrées par défaut, et au plus. */
    static final int DEFAULT_LINES = 10;
    static final int MAX_LINES = 100;
    /** Publications montrées au plus par {@code de}. */
    static final int MAX_LISTED = 20;
    /** Longueur du texte d'une publication montré par {@code de}. */
    static final int PREVIEW = 80;
    /** Plus longue suspension à durée : un an, en heures (la même borne que {@link EchoRules#MAX_SUSPENSION_MILLIS}). */
    static final int MAX_HOURS = (int) (EchoRules.MAX_SUSPENSION_MILLIS / 3_600_000L);

    private EchoCommands() {}

    /** Le nœud {@code echo}, à brancher sous {@code /phone}. */
    public static LiteralArgumentBuilder<CommandSourceStack> node() {
        return Commands.literal("echo")
                .requires(s -> s.hasPermission(2) && !(s.getEntity() instanceof FakePlayer))
                .then(Commands.literal("journal")
                        .executes(ctx -> journal(ctx, DEFAULT_LINES))
                        .then(Commands.argument("n", IntegerArgumentType.integer(1, MAX_LINES))
                                .executes(ctx -> journal(ctx, IntegerArgumentType.getInteger(ctx, "n")))))
                .then(Commands.literal("de")
                        .then(Commands.argument("joueur", StringArgumentType.word())
                                .suggests((ctx, builder) -> {
                                    EchoBook.get(ctx.getSource().getServer()).all().stream()
                                            .map(EchoPost::authorName).filter(n -> !n.isEmpty()).distinct().sorted()
                                            .forEach(builder::suggest);
                                    return builder.buildFuture();
                                })
                                .executes(ctx -> by(ctx, StringArgumentType.getString(ctx, "joueur")))))
                .then(Commands.literal("retirer")
                        .then(Commands.argument("id", UuidArgument.uuid())
                                .executes(ctx -> remove(ctx, UuidArgument.getUuid(ctx, "id")))))
                .then(Commands.literal("suspendre")
                        .then(Commands.argument("joueur", StringArgumentType.word())
                                .suggests((ctx, builder) -> {
                                    ctx.getSource().getServer().getPlayerList().getPlayers()
                                            .forEach(p -> builder.suggest(p.getGameProfile().getName()));
                                    return builder.buildFuture();
                                })
                                .then(Commands.literal("toujours")
                                        .executes(ctx -> suspend(ctx, StringArgumentType.getString(ctx, "joueur"),
                                                OptionalLong.empty())))
                                .then(Commands.argument("heures", IntegerArgumentType.integer(1, MAX_HOURS))
                                        .executes(ctx -> suspend(ctx, StringArgumentType.getString(ctx, "joueur"),
                                                OptionalLong.of(IntegerArgumentType.getInteger(ctx, "heures")))))))
                .then(Commands.literal("lever")
                        .then(Commands.argument("joueur", StringArgumentType.word())
                                .suggests((ctx, builder) -> {
                                    ctx.getSource().getServer().getPlayerList().getPlayers()
                                            .forEach(p -> builder.suggest(p.getGameProfile().getName()));
                                    return builder.buildFuture();
                                })
                                .executes(ctx -> lift(ctx, StringArgumentType.getString(ctx, "joueur")))));
    }

    private static DateTimeFormatter clock() {
        return DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm", Locale.ROOT).withZone(ZoneId.systemDefault());
    }

    /** Le membre de l'équipe qui tape la commande, ou la console. */
    private static UUID staffOf(CommandSourceStack source) {
        ServerPlayer player = source.getPlayer();
        return player != null ? player.getUUID() : EchoService.CONSOLE;
    }

    /** Le nom d'un membre de l'équipe pour le journal : en ligne, sinon au cache des profils (par identifiant, local). */
    private static Component staffName(MinecraftServer server, UUID staff) {
        if (staff == null) {
            return Component.translatable(KEY + "journal.self");
        }
        if (EchoService.CONSOLE.equals(staff)) {
            return Component.translatable(KEY + "journal.console");
        }
        ServerPlayer online = server.getPlayerList().getPlayer(staff);
        if (online != null) {
            return Component.literal(online.getGameProfile().getName());
        }
        if (server.getProfileCache() != null) {
            Optional<GameProfile> cached = server.getProfileCache().get(staff);
            if (cached.isPresent()) {
                return Component.literal(cached.get().getName());
            }
        }
        return Component.translatable(KEY + "journal.unknown_staff");
    }

    private static int journal(CommandContext<CommandSourceStack> ctx, int n) {
        CommandSourceStack source = ctx.getSource();
        List<ModerationLog.Line> lines = ModerationLog.get(source.getServer()).recent(ModerationLog.Family.ECHO, n);
        if (lines.isEmpty()) {
            source.sendSuccess(() -> Component.translatable(KEY + "journal.empty"), false);
            return 0;
        }
        source.sendSuccess(() -> Component.translatable(KEY + "journal.header", lines.size()), false);
        DateTimeFormatter clock = clock();
        for (ModerationLog.Line l : lines) {
            Component line = Component.translatable(KEY + "journal.line", clock.format(Instant.ofEpochMilli(l.at())),
                    Component.translatable(KEY + "kind." + l.kind().name().toLowerCase(Locale.ROOT)),
                    l.target().toString(), l.authorName().isEmpty() ? "-" : l.authorName(),
                    staffName(source.getServer(), l.staff()));
            source.sendSuccess(() -> line, false);
        }
        return lines.size();
    }

    private static int by(CommandContext<CommandSourceStack> ctx, String name) {
        CommandSourceStack source = ctx.getSource();
        MinecraftServer server = source.getServer();
        EchoBook book = EchoBook.get(server);
        List<EchoPost> found = new ArrayList<>();
        for (EchoPost p : book.all()) {
            if (!p.authorName().isEmpty() && p.authorName().equalsIgnoreCase(name)) {
                found.add(p);
            }
        }
        if (found.isEmpty()) {
            source.sendSuccess(() -> Component.translatable(KEY + "de.empty", name), false);
            return 0;
        }
        java.util.Collections.reverse(found);
        int shown = Math.min(found.size(), MAX_LISTED);
        source.sendSuccess(() -> Component.translatable(KEY + "de.header", found.size(), name, shown), false);
        DateTimeFormatter clock = clock();
        for (EchoPost p : found.subList(0, shown)) {
            String state = p.removed() ? "state.removed" : p.official() ? "state.official" : "state.visible";
            String text = p.text().length() > PREVIEW ? p.text().substring(0, PREVIEW) + "…" : p.text();
            Component line = Component.translatable(KEY + "de.line", clock.format(Instant.ofEpochMilli(p.at())),
                    p.id().toString(), Component.translatable(KEY + state), text);
            source.sendSuccess(() -> line, false);
        }
        Optional<GameProfile> profile = PowerPairing.knownPlayer(server, name);
        Optional<Long> until = profile.flatMap(g -> book.suspensionOf(g.getId()));
        if (until.isPresent() && book.suspended(profile.get().getId(), dev.oneforallsurvival.economy.EconomyClock.now())) {
            source.sendSuccess(() -> until.get() == EchoRules.FOREVER
                    ? Component.translatable(KEY + "de.suspended_forever")
                    : Component.translatable(KEY + "de.suspended_until",
                            clock.format(Instant.ofEpochMilli(until.get()))), false);
        }
        return found.size();
    }

    private static int remove(CommandContext<CommandSourceStack> ctx, UUID id) {
        CommandSourceStack source = ctx.getSource();
        if (!EchoService.remove(source.getServer(), id, staffOf(source))) {
            source.sendFailure(Component.translatable(KEY + "retirer.unknown"));
            return 0;
        }
        source.sendSuccess(() -> Component.translatable(KEY + "retirer.done", id.toString()), false);
        return 1;
    }

    private static int suspend(CommandContext<CommandSourceStack> ctx, String name, OptionalLong hours) {
        CommandSourceStack source = ctx.getSource();
        Optional<GameProfile> target = PowerPairing.knownPlayer(source.getServer(), name);
        if (target.isEmpty()) {
            source.sendFailure(Component.translatable(KEY + "unknown_player", name));
            return 0;
        }
        String real = target.get().getName();
        long until = EchoService.suspend(source.getServer(), target.get().getId(), real, hours, staffOf(source));
        source.sendSuccess(() -> until == EchoRules.FOREVER
                ? Component.translatable(KEY + "suspendre.forever", real)
                : Component.translatable(KEY + "suspendre.until", real, clock().format(Instant.ofEpochMilli(until))),
                false);
        return 1;
    }

    private static int lift(CommandContext<CommandSourceStack> ctx, String name) {
        CommandSourceStack source = ctx.getSource();
        Optional<GameProfile> target = PowerPairing.knownPlayer(source.getServer(), name);
        if (target.isEmpty()) {
            source.sendFailure(Component.translatable(KEY + "unknown_player", name));
            return 0;
        }
        String real = target.get().getName();
        if (!EchoService.lift(source.getServer(), target.get().getId(), real, staffOf(source))) {
            source.sendFailure(Component.translatable(KEY + "lever.not_suspended", real));
            return 0;
        }
        source.sendSuccess(() -> Component.translatable(KEY + "lever.done", real), false);
        return 1;
    }
}
