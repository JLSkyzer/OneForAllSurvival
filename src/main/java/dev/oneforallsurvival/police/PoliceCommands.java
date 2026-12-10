package dev.oneforallsurvival.police;

import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import javax.annotation.Nullable;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.GameProfileArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.RegisterCommandsEvent;

/**
 * {@code /police} : {@code journal [joueur] [page]} lit le journal de la police (niveau 2, l'équipe seule),
 * {@code release <joueur>} ouvre les menottes d'un joueur.
 */
public final class PoliceCommands {

    private static final String KEY = "command.oneforallsurvival.police.";
    private static final DateTimeFormatter TIME =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss", Locale.ROOT).withZone(ZoneOffset.UTC);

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
        root.then(Commands.literal("surrender").requires(s -> s.getEntity() instanceof ServerPlayer)
                .then(Commands.argument("code", StringArgumentType.word()).executes(PoliceCommands::surrender)));
        root.then(Commands.literal("release").requires(s -> s.hasPermission(2))
                .then(Commands.argument("joueur", EntityArgument.player()).executes(PoliceCommands::release)));
        dispatcher.register(root);
    }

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
                    e.targetName().isEmpty() ? "-" : e.targetName(), e.dimension(), e.x(), e.y(), e.z(), e.detail());
            source.sendSuccess(() -> line, false);
        }
        return lines.size();
    }

    private static int release(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer target = EntityArgument.getPlayer(ctx, "joueur");
        ServerPlayer by = ctx.getSource().getPlayer();
        if (!RestraintService.release(target, RestraintService.Reason.STAFF, by)) {
            ctx.getSource().sendFailure(Component.translatable(KEY + "release.not_cuffed", target.getDisplayName()));
            return 0;
        }
        ctx.getSource().sendSuccess(() -> Component.translatable(KEY + "release.done", target.getDisplayName()), true);
        return 1;
    }

    private static int surrender(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        return RestraintService.surrender(player, StringArgumentType.getString(ctx, "code")) ? 1 : 0;
    }
}
