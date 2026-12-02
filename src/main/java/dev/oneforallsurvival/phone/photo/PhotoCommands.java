package dev.oneforallsurvival.phone.photo;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.UuidArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.common.util.FakePlayer;

/**
 * {@code /phone photos} : les commandes de l'équipe (niveau 2) pour les photos du téléphone. Un {@link FakePlayer} est
 * refusé en première ligne, même au nom d'un membre de l'équipe (leçon du 2026-11-20). Aucune image n'est jamais écrite
 * dans la réponse : identifiants, noms et tailles seulement.
 */
public final class PhotoCommands {

    private static final String KEY = "command.oneforallsurvival.phone.photos.";
    /** Lignes du journal montrées par défaut, et au plus. */
    static final int DEFAULT_LINES = 10;
    static final int MAX_LINES = 100;
    /** Photos montrées au plus par {@code de}. */
    static final int MAX_LISTED = 50;
    /** L'équipe sans joueur (console, RCON) : une valeur fixe, jamais une identité. */
    static final UUID CONSOLE = new UUID(0L, 0L);

    private PhotoCommands() {}

    /** Le nœud {@code photos}, à brancher sous {@code /phone}. */
    public static LiteralArgumentBuilder<CommandSourceStack> node() {
        return Commands.literal("photos")
                .requires(s -> s.hasPermission(2) && !(s.getEntity() instanceof FakePlayer))
                .then(Commands.literal("journal")
                        .executes(ctx -> journal(ctx, DEFAULT_LINES))
                        .then(Commands.argument("n", IntegerArgumentType.integer(1, MAX_LINES))
                                .executes(ctx -> journal(ctx, IntegerArgumentType.getInteger(ctx, "n")))))
                .then(Commands.literal("de")
                        .then(Commands.argument("joueur", StringArgumentType.word())
                                .suggests((ctx, builder) -> {
                                    PhotoStore.engine(ctx.getSource().getServer()).index().all().stream()
                                            .map(PhotoIndex.Entry::authorName).distinct().sorted()
                                            .forEach(builder::suggest);
                                    return builder.buildFuture();
                                })
                                .executes(ctx -> by(ctx, StringArgumentType.getString(ctx, "joueur")))))
                .then(Commands.literal("voir")
                        .then(Commands.argument("id", UuidArgument.uuid())
                                .executes(ctx -> view(ctx, UuidArgument.getUuid(ctx, "id")))))
                .then(Commands.literal("retirer")
                        .then(Commands.argument("id", UuidArgument.uuid())
                                .executes(ctx -> remove(ctx, UuidArgument.getUuid(ctx, "id")))));
    }

    private static DateTimeFormatter clock() {
        return DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm", Locale.ROOT).withZone(ZoneId.systemDefault());
    }

    private static int journal(CommandContext<CommandSourceStack> ctx, int n) {
        CommandSourceStack source = ctx.getSource();
        List<PhotoLog.Line> lines = PhotoStore.engine(source.getServer()).log().latest(n);
        if (lines.isEmpty()) {
            source.sendSuccess(() -> Component.translatable(KEY + "journal.empty"), false);
            return 0;
        }
        source.sendSuccess(() -> Component.translatable(KEY + "journal.header", lines.size()), false);
        DateTimeFormatter clock = clock();
        for (PhotoLog.Line l : lines) {
            Component line = Component.translatable(KEY + "journal.line", clock.format(Instant.ofEpochMilli(l.atMillis())),
                    Component.translatable(KEY + "kind." + l.kind().name().toLowerCase(Locale.ROOT)), l.photo().toString(),
                    l.authorName(), l.bytes());
            source.sendSuccess(() -> line, false);
        }
        return lines.size();
    }

    private static int by(CommandContext<CommandSourceStack> ctx, String name) {
        CommandSourceStack source = ctx.getSource();
        List<PhotoIndex.Entry> found = PhotoStore.engine(source.getServer()).index().all().stream()
                .filter(e -> e.authorName().equalsIgnoreCase(name))
                .sorted(java.util.Comparator.comparingLong(PhotoIndex.Entry::atMillis).reversed()).toList();
        if (found.isEmpty()) {
            source.sendSuccess(() -> Component.translatable(KEY + "de.empty", name), false);
            return 0;
        }
        int shown = Math.min(found.size(), MAX_LISTED);
        source.sendSuccess(() -> Component.translatable(KEY + "de.header", found.size(), name, shown), false);
        DateTimeFormatter clock = clock();
        for (PhotoIndex.Entry e : found.subList(0, shown)) {
            Component line = Component.translatable(KEY + "de.line", clock.format(Instant.ofEpochMilli(e.atMillis())),
                    e.id().toString(), e.bytes(), Component.translatable(KEY + (e.live() ? "state.kept" : "state.removed")));
            source.sendSuccess(() -> line, false);
        }
        return found.size();
    }

    /**
     * Dit ce que le serveur sait de la photo, et envoie l'image au client du membre de l'équipe qui tape la commande
     * (sans contrôle de galerie : le droit est celui de l'équipe), par le chemin de lecture des galeries. Depuis la
     * console, il n'y a pas de client : la fiche seule.
     */
    private static int view(CommandContext<CommandSourceStack> ctx, UUID id) {
        CommandSourceStack source = ctx.getSource();
        Optional<PhotoIndex.Entry> entry = PhotoStore.engine(source.getServer()).index().get(id);
        if (entry.isEmpty()) {
            source.sendFailure(Component.translatable(KEY + "unknown"));
            return 0;
        }
        PhotoIndex.Entry e = entry.get();
        source.sendSuccess(() -> Component.translatable(KEY + "voir.line", e.id().toString(), e.authorName(),
                clock().format(Instant.ofEpochMilli(e.atMillis())), e.bytes(),
                Component.translatable(KEY + (e.live() ? "state.kept" : "state.removed"))), false);
        ServerPlayer staff = source.getPlayer();
        if (staff != null && PhotoAccess.staffMaySee(source.getServer(), id)) {
            if (PhotoActions.serve(staff, id)) {
                source.sendSuccess(() -> Component.translatable(KEY + "voir.sent"), false);
            } else {
                source.sendFailure(Component.translatable(KEY + "voir.busy"));
            }
        }
        return 1;
    }

    private static int remove(CommandContext<CommandSourceStack> ctx, UUID id) {
        CommandSourceStack source = ctx.getSource();
        ServerPlayer staff = source.getPlayer();
        Optional<PhotoIndex.Entry> removed = staff != null ? PhotoStore.remove(source.getServer(), id, staff)
                : PhotoStore.remove(source.getServer(), id, CONSOLE);
        if (removed.isEmpty()) {
            source.sendFailure(Component.translatable(KEY + "retirer.unknown"));
            return 0;
        }
        source.sendSuccess(() -> Component.translatable(KEY + "retirer.done", id.toString(),
                removed.get().authorName()), true);
        return 1;
    }
}
