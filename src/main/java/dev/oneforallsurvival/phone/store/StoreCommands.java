package dev.oneforallsurvival.phone.store;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.LongArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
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
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.common.util.FakePlayer;

/**
 * {@code /phone store} : le catalogue de l'App Store par l'équipe (lot T5, tâche 6), niveau de permission 2. Un
 * {@link FakePlayer} est refusé en première ligne ; le nœud est absent de l'arbre de qui n'a pas le droit. Aucune réponse
 * ne porte l'UUID d'un joueur ; {@code sendSuccess(…, false)} partout. Le prix est contrôlé (1 à
 * {@link StoreCatalog#MAX_PRICE} cuivres) ; l'appli doit être connue du code ({@link StoreApp}).
 */
public final class StoreCommands {

    private static final String KEY = "command.oneforallsurvival.phone.store.";
    static final int DEFAULT_LINES = 10;
    static final int MAX_LINES = 100;

    private StoreCommands() {}

    public static LiteralArgumentBuilder<CommandSourceStack> node() {
        return Commands.literal("store")
                .requires(s -> s.hasPermission(2) && !(s.getEntity() instanceof FakePlayer))
                .then(Commands.literal("liste").executes(StoreCommands::list))
                .then(Commands.literal("publier")
                        .then(Commands.argument("appli", StringArgumentType.word())
                                .then(Commands.argument("prix", LongArgumentType.longArg())
                                        .executes(ctx -> publish(ctx, StringArgumentType.getString(ctx, "appli"),
                                                LongArgumentType.getLong(ctx, "prix"))))))
                .then(Commands.literal("retirer")
                        .then(Commands.argument("appli", StringArgumentType.word())
                                .executes(ctx -> withdraw(ctx, StringArgumentType.getString(ctx, "appli")))))
                .then(Commands.literal("journal")
                        .executes(ctx -> journal(ctx, DEFAULT_LINES))
                        .then(Commands.argument("n", IntegerArgumentType.integer(1, MAX_LINES))
                                .executes(ctx -> journal(ctx, IntegerArgumentType.getInteger(ctx, "n")))));
    }

    private static UUID staffOf(CommandSourceStack source) {
        ServerPlayer player = source.getPlayer();
        return player != null ? player.getUUID() : EchoService.CONSOLE;
    }

    private static int list(CommandContext<CommandSourceStack> ctx) {
        CommandSourceStack source = ctx.getSource();
        StoreCatalog catalog = StoreCatalog.get(source.getServer());
        if (catalog.size() == 0) {
            source.sendSuccess(() -> Component.translatable(KEY + "liste.empty"), false);
            return 0;
        }
        for (StoreApp app : catalog.apps()) {
            OptionalLong price = catalog.price(app);
            source.sendSuccess(() -> Component.translatable(KEY + "liste.line", Component.translatable(app.langKey()),
                    app.id(), price.orElse(0L)), false);
        }
        return catalog.size();
    }

    private static int publish(CommandContext<CommandSourceStack> ctx, String id, long price) {
        CommandSourceStack source = ctx.getSource();
        Optional<StoreApp> app = StoreApp.fromId(id);
        if (app.isEmpty()) {
            source.sendFailure(Component.translatable(KEY + "unknown_app"));
            return 0;
        }
        StoreService.Publish result = StoreService.publish(source.getServer(), app.get(), price, staffOf(source));
        switch (result) {
            case BAD_PRICE -> {
                source.sendFailure(Component.translatable(KEY + "bad_price", StoreCatalog.minPrice(app.get()),
                        StoreCatalog.MAX_PRICE));
                return 0;
            }
            case SAME -> {
                source.sendSuccess(() -> Component.translatable(KEY + "publier.same", app.get().id(), price), false);
                return 0;
            }
            default -> {
                source.sendSuccess(() -> Component.translatable(KEY + "publier.done", app.get().id(), price), false);
                return 1;
            }
        }
    }

    private static int withdraw(CommandContext<CommandSourceStack> ctx, String id) {
        CommandSourceStack source = ctx.getSource();
        Optional<StoreApp> app = StoreApp.fromId(id);
        if (app.isEmpty()) {
            source.sendFailure(Component.translatable(KEY + "unknown_app"));
            return 0;
        }
        if (!StoreService.withdraw(source.getServer(), app.get(), staffOf(source))) {
            source.sendFailure(Component.translatable(KEY + "retirer.not_published", app.get().id()));
            return 0;
        }
        source.sendSuccess(() -> Component.translatable(KEY + "retirer.done", app.get().id()), false);
        return 1;
    }

    private static int journal(CommandContext<CommandSourceStack> ctx, int n) {
        CommandSourceStack source = ctx.getSource();
        MinecraftServer server = source.getServer();
        List<ModerationLog.Line> lines = ModerationLog.get(server).recent(ModerationLog.Family.STORE, n);
        if (lines.isEmpty()) {
            source.sendSuccess(() -> Component.translatable(KEY + "journal.empty"), false);
            return 0;
        }
        source.sendSuccess(() -> Component.translatable(KEY + "journal.header", lines.size()), false);
        DateTimeFormatter clock = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm", Locale.ROOT)
                .withZone(ZoneId.systemDefault());
        for (ModerationLog.Line l : lines) {
            String app = "-";
            for (StoreApp a : StoreApp.values()) {
                if (StoreService.targetOf(a).equals(l.target())) {
                    app = a.id();
                }
            }
            Component staff = l.staff() == null ? Component.translatable(KEY + "journal.self")
                    : EchoService.CONSOLE.equals(l.staff()) ? Component.translatable(KEY + "journal.console")
                    : Component.literal(staffName(server, l.staff()));
            Component line = Component.translatable(KEY + "journal.line", clock.format(Instant.ofEpochMilli(l.at())),
                    Component.translatable(KEY + "kind." + l.kind().name().toLowerCase(Locale.ROOT)), app,
                    l.authorName().isEmpty() ? "-" : l.authorName(), staff);
            source.sendSuccess(() -> line, false);
        }
        return lines.size();
    }

    private static String staffName(MinecraftServer server, UUID staff) {
        String name = dev.oneforallsurvival.phone.shadow.ShadowService.realName(server, staff);
        return name.isEmpty() ? "?" : name;
    }
}
