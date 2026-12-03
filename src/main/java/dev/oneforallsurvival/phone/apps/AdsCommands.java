package dev.oneforallsurvival.phone.apps;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import dev.oneforallsurvival.phone.echo.EchoService;
import dev.oneforallsurvival.phone.shadow.ShadowService;
import dev.oneforallsurvival.phone.social.ModerationLog;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.UuidArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.common.util.FakePlayer;

/**
 * {@code /phone annonces journal [n] | retirer <id>} : la modération des petites annonces par l'équipe (lot T5, tâche 7),
 * au niveau de permission 2. Un {@link FakePlayer} est refusé en première ligne. Les réponses ne portent jamais l'UUID
 * d'un joueur ({@code <id>} est celui de l'annonce) ; le titre d'une annonce encore là n'est lu que dans la réponse à
 * l'équipe ({@code sendSuccess(…, false)}).
 */
public final class AdsCommands {

    private static final String KEY = "command.oneforallsurvival.phone.annonces.";
    static final int DEFAULT_LINES = 10;
    static final int MAX_LINES = 100;

    private AdsCommands() {}

    /** Le nœud {@code annonces}, à brancher sous {@code /phone}. */
    public static LiteralArgumentBuilder<CommandSourceStack> node() {
        return Commands.literal("annonces")
                .requires(s -> s.hasPermission(2) && !(s.getEntity() instanceof FakePlayer))
                .then(Commands.literal("journal")
                        .executes(ctx -> journal(ctx, DEFAULT_LINES))
                        .then(Commands.argument("n", IntegerArgumentType.integer(1, MAX_LINES))
                                .executes(ctx -> journal(ctx, IntegerArgumentType.getInteger(ctx, "n")))))
                .then(Commands.literal("retirer")
                        .then(Commands.argument("id", UuidArgument.uuid())
                                .executes(ctx -> remove(ctx, UuidArgument.getUuid(ctx, "id")))));
    }

    private static int remove(CommandContext<CommandSourceStack> ctx, UUID id) {
        CommandSourceStack source = ctx.getSource();
        ServerPlayer player = source.getPlayer();
        UUID staff = player != null ? player.getUUID() : EchoService.CONSOLE;
        if (!AdsService.remove(source.getServer(), id, staff)) {
            source.sendFailure(Component.translatable(KEY + "retirer.unknown"));
            return 0;
        }
        source.sendSuccess(() -> Component.translatable(KEY + "retirer.done", id.toString()), false);
        return 1;
    }

    private static int journal(CommandContext<CommandSourceStack> ctx, int n) {
        CommandSourceStack source = ctx.getSource();
        MinecraftServer server = source.getServer();
        List<ModerationLog.Line> lines = ModerationLog.get(server).recent(ModerationLog.Family.ADS, n);
        if (lines.isEmpty()) {
            source.sendSuccess(() -> Component.translatable(KEY + "journal.empty"), false);
            return 0;
        }
        source.sendSuccess(() -> Component.translatable(KEY + "journal.header", lines.size()), false);
        DateTimeFormatter clock = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm", Locale.ROOT)
                .withZone(ZoneId.systemDefault());
        AdsBook book = AdsBook.get(server);
        for (ModerationLog.Line l : lines) {
            Component staff = l.staff() == null ? Component.translatable(KEY + "journal.self")
                    : EchoService.CONSOLE.equals(l.staff()) ? Component.translatable(KEY + "journal.console")
                    : Component.literal(staffName(server, l.staff()));
            String title = book.get(l.target()).map(AdsBook.Ad::title).orElse("-");
            Component line = Component.translatable(KEY + "journal.line", clock.format(Instant.ofEpochMilli(l.at())),
                    Component.translatable(KEY + "kind." + l.kind().name().toLowerCase(Locale.ROOT)),
                    l.target().toString(), l.authorName().isEmpty() ? "-" : l.authorName(), staff, title);
            source.sendSuccess(() -> line, false);
        }
        return lines.size();
    }

    private static String staffName(MinecraftServer server, UUID staff) {
        String name = ShadowService.realName(server, staff);
        return name.isEmpty() ? "?" : name;
    }
}
