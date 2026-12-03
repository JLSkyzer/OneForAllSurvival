package dev.oneforallsurvival.phone.shadow;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import dev.oneforallsurvival.phone.echo.EchoRules;
import dev.oneforallsurvival.phone.echo.EchoService;
import dev.oneforallsurvival.phone.social.ModerationLog;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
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
 * {@code /phone ombre} : la modération d'Ombre par l'équipe (lot T5, tâche 5), au niveau de permission 2 ; seule l'équipe
 * lève l'anonymat, ni le maire ni la police. Un {@link FakePlayer} est refusé en première ligne, même au nom d'un membre
 * de l'équipe (leçon du 2026-11-20) ; le nœud est absent de l'arbre de commandes de qui n'a pas le droit (fait F4).
 *
 * <p>{@code qui} et {@code canal} lèvent l'anonymat : chaque consultation est notée au journal de modération (qui a
 * regardé quoi). Aucune réponse ne porte l'UUID d'un joueur ; {@code sendSuccess(…, false)} partout : rien au journal du
 * serveur ni chez les autres opérateurs. Les noms de joueurs se résolvent par {@code PowerPairing.knownPlayer} (F5).
 */
public final class ShadowCommands {

    private static final String KEY = "command.oneforallsurvival.phone.ombre.";
    static final int DEFAULT_LINES = 10;
    static final int MAX_LINES = 100;
    static final int DEFAULT_MESSAGES = 20;
    static final int MAX_HOURS = (int) (EchoRules.MAX_SUSPENSION_MILLIS / 3_600_000L);

    private ShadowCommands() {}

    /** Le nœud {@code ombre}, à brancher sous {@code /phone}. */
    public static LiteralArgumentBuilder<CommandSourceStack> node() {
        return Commands.literal("ombre")
                .requires(s -> s.hasPermission(2) && !(s.getEntity() instanceof FakePlayer))
                .then(Commands.literal("qui")
                        .then(Commands.argument("pseudo", StringArgumentType.word())
                                .executes(ctx -> who(ctx, StringArgumentType.getString(ctx, "pseudo")))))
                .then(Commands.literal("canal")
                        .then(Commands.argument("nom", StringArgumentType.string())
                                .executes(ctx -> channel(ctx, StringArgumentType.getString(ctx, "nom"), DEFAULT_MESSAGES))
                                .then(Commands.argument("n", IntegerArgumentType.integer(1, ShadowService.PAGE_MAX))
                                        .executes(ctx -> channel(ctx, StringArgumentType.getString(ctx, "nom"),
                                                IntegerArgumentType.getInteger(ctx, "n"))))))
                .then(Commands.literal("retirer")
                        .then(Commands.argument("message", UuidArgument.uuid())
                                .executes(ctx -> remove(ctx, UuidArgument.getUuid(ctx, "message")))))
                .then(Commands.literal("bannir")
                        .then(Commands.argument("pseudo", StringArgumentType.word())
                                .then(Commands.literal("toujours")
                                        .executes(ctx -> ban(ctx, StringArgumentType.getString(ctx, "pseudo"),
                                                OptionalLong.empty())))
                                .then(Commands.argument("heures", IntegerArgumentType.integer(1, MAX_HOURS))
                                        .executes(ctx -> ban(ctx, StringArgumentType.getString(ctx, "pseudo"),
                                                OptionalLong.of(IntegerArgumentType.getInteger(ctx, "heures")))))))
                .then(Commands.literal("lever")
                        .then(Commands.argument("pseudo", StringArgumentType.word())
                                .executes(ctx -> lift(ctx, StringArgumentType.getString(ctx, "pseudo")))))
                .then(Commands.literal("fermer")
                        .then(Commands.argument("canal", StringArgumentType.greedyString())
                                .executes(ctx -> close(ctx, StringArgumentType.getString(ctx, "canal")))))
                .then(Commands.literal("journal")
                        .executes(ctx -> journal(ctx, DEFAULT_LINES))
                        .then(Commands.argument("n", IntegerArgumentType.integer(1, MAX_LINES))
                                .executes(ctx -> journal(ctx, IntegerArgumentType.getInteger(ctx, "n")))));
    }

    private static DateTimeFormatter clock() {
        return DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm", Locale.ROOT).withZone(ZoneId.systemDefault());
    }

    private static String when(long at) {
        return clock().format(Instant.ofEpochMilli(at));
    }

    /** Huit caractères d'un identifiant : de quoi le reconnaître, pas de quoi le rejouer. */
    private static String shortId(UUID id) {
        return id.toString().substring(0, 8);
    }

    private static UUID staffOf(CommandSourceStack source) {
        ServerPlayer player = source.getPlayer();
        return player != null ? player.getUUID() : EchoService.CONSOLE;
    }

    private static Component staffName(MinecraftServer server, UUID staff) {
        if (staff == null) {
            return Component.translatable(KEY + "journal.self");
        }
        if (EchoService.CONSOLE.equals(staff)) {
            return Component.translatable(KEY + "journal.console");
        }
        String name = ShadowService.realName(server, staff);
        return name.isEmpty() ? Component.translatable(KEY + "journal.unknown_staff") : Component.literal(name);
    }

    private static int who(CommandContext<CommandSourceStack> ctx, String pseudo) {
        CommandSourceStack source = ctx.getSource();
        Optional<ShadowService.Unmasked> found = ShadowService.unmask(source.getServer(), pseudo, staffOf(source));
        if (found.isEmpty()) {
            source.sendFailure(Component.translatable(KEY + "unknown_pseudo", pseudo));
            return 0;
        }
        ShadowService.Unmasked u = found.get();
        source.sendSuccess(() -> Component.translatable(KEY + "qui", u.pseudo(), u.ownerName(), shortId(u.phone()),
                when(u.at())), false);
        return 1;
    }

    private static int channel(CommandContext<CommandSourceStack> ctx, String name, int n) {
        CommandSourceStack source = ctx.getSource();
        Optional<List<ShadowService.Revealed>> read = ShadowService.readChannel(source.getServer(), name, n,
                staffOf(source));
        if (read.isEmpty()) {
            source.sendFailure(Component.translatable(KEY + "unknown_channel"));
            return 0;
        }
        List<ShadowService.Revealed> messages = read.get();
        if (messages.isEmpty()) {
            source.sendSuccess(() -> Component.translatable(KEY + "canal.empty"), false);
            return 0;
        }
        source.sendSuccess(() -> Component.translatable(KEY + "canal.header", messages.size()), false);
        for (ShadowService.Revealed m : messages) {
            Component author = m.authorName().isEmpty() ? Component.translatable(KEY + "unknown_author")
                    : Component.literal(m.authorName());
            Component line = Component.translatable(KEY + "canal.line", when(m.at()), m.id().toString(), m.pseudo(),
                    author, m.text());
            source.sendSuccess(() -> line, false);
        }
        return messages.size();
    }

    private static int remove(CommandContext<CommandSourceStack> ctx, UUID id) {
        CommandSourceStack source = ctx.getSource();
        if (!ShadowService.removeMessage(source.getServer(), id, staffOf(source))) {
            source.sendFailure(Component.translatable(KEY + "retirer.unknown"));
            return 0;
        }
        source.sendSuccess(() -> Component.translatable(KEY + "retirer.done", shortId(id)), false);
        return 1;
    }

    private static int ban(CommandContext<CommandSourceStack> ctx, String name, OptionalLong hours) {
        CommandSourceStack source = ctx.getSource();
        Optional<ShadowService.Target> target = ShadowService.resolve(source.getServer(), name);
        if (target.isEmpty()) {
            source.sendFailure(Component.translatable(KEY + "unknown_target", name));
            return 0;
        }
        long until = ShadowService.ban(source.getServer(), target.get(), hours, staffOf(source));
        String real = target.get().name();
        source.sendSuccess(() -> until == EchoRules.FOREVER
                ? Component.translatable(KEY + "bannir.forever", real)
                : Component.translatable(KEY + "bannir.until", real, when(until)), false);
        return 1;
    }

    private static int lift(CommandContext<CommandSourceStack> ctx, String name) {
        CommandSourceStack source = ctx.getSource();
        Optional<ShadowService.Target> target = ShadowService.resolve(source.getServer(), name);
        if (target.isEmpty()) {
            source.sendFailure(Component.translatable(KEY + "unknown_target", name));
            return 0;
        }
        if (!ShadowService.unban(source.getServer(), target.get(), staffOf(source))) {
            source.sendFailure(Component.translatable(KEY + "lever.not_banned", target.get().name()));
            return 0;
        }
        source.sendSuccess(() -> Component.translatable(KEY + "lever.done", target.get().name()), false);
        return 1;
    }

    private static int close(CommandContext<CommandSourceStack> ctx, String name) {
        CommandSourceStack source = ctx.getSource();
        if (!ShadowService.closeChannel(source.getServer(), name, staffOf(source))) {
            source.sendFailure(Component.translatable(KEY + "unknown_channel"));
            return 0;
        }
        source.sendSuccess(() -> Component.translatable(KEY + "fermer.done"), false);
        return 1;
    }

    private static int journal(CommandContext<CommandSourceStack> ctx, int n) {
        CommandSourceStack source = ctx.getSource();
        MinecraftServer server = source.getServer();
        List<ModerationLog.Line> lines = ModerationLog.get(server).recent(ModerationLog.Family.SHADOW, n);
        if (lines.isEmpty()) {
            source.sendSuccess(() -> Component.translatable(KEY + "journal.empty"), false);
            return 0;
        }
        source.sendSuccess(() -> Component.translatable(KEY + "journal.header", lines.size()), false);
        ShadowBook book = ShadowBook.get(server);
        for (ModerationLog.Line l : lines) {
            String target = switch (l.kind()) {
                case CHANNEL_READ, CHANNEL_CLOSED -> ShadowService.channelNameOf(server, l.target()).orElse("-");
                case UNMASKED, BANNED, UNBANNED -> book.pseudoOf(l.target()).map(ShadowBook.Pseudo::name).orElse("-");
                default -> shortId(l.target());
            };
            Component line = Component.translatable(KEY + "journal.line", when(l.at()),
                    Component.translatable(KEY + "kind." + l.kind().name().toLowerCase(Locale.ROOT)), target,
                    l.authorName().isEmpty() ? "-" : l.authorName(), staffName(server, l.staff()));
            source.sendSuccess(() -> line, false);
        }
        return lines.size();
    }
}
