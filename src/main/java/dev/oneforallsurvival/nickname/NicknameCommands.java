package dev.oneforallsurvival.nickname;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import com.mojang.logging.LogUtils;
import dev.oneforallsurvival.OneForAllSurvival;
import dev.oneforallsurvival.nickname.NicknameRules.Refusal;
import dev.oneforallsurvival.nickname.NicknameRules.Verdict;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.slf4j.Logger;

/**
 * {@code /nickname} : ouvert à tous pour son propre surnom ; l'équipe (niveau 2) pose, retire et cherche celui des
 * autres.
 *
 * <pre>
 * /nickname                      affiche ton surnom
 * /nickname &lt;nom&gt;                définit ton surnom
 * /nickname set &lt;nom&gt;            idem (pour qui n'est pas de l'équipe ; l'équipe a « set &lt;joueur&gt; &lt;nom&gt; »)
 * /nickname reset                retire ton surnom
 * /nickname set &lt;joueur&gt; &lt;nom&gt;   (équipe) définit le surnom d'un joueur, sans délai ni règle de ressemblance
 * /nickname reset &lt;joueur&gt;       (équipe) retire le surnom d'un joueur
 * /nickname whois &lt;nom|joueur&gt;   (équipe) le vrai nom derrière un surnom, et inversement ; écrit au journal
 * </pre>
 */
@Mod.EventBusSubscriber(modid = OneForAllSurvival.MODID)
public final class NicknameCommands {

    private static final Logger LOGGER = LogUtils.getLogger();

    public static final String KEY = "command.oneforallsurvival.nickname.";

    private static final SuggestionProvider<CommandSourceStack> ONLINE_NAMES = (ctx, builder) ->
            SharedSuggestionProvider.suggest(ctx.getSource().getServer().getPlayerList().getPlayers().stream()
                    .map(p -> p.getGameProfile().getName()), builder);

    private NicknameCommands() {}

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        register(event.getDispatcher());
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        LiteralArgumentBuilder<CommandSourceStack> root = Commands.literal("nickname").executes(NicknameCommands::show);
        root.then(Commands.literal("reset").executes(NicknameCommands::resetSelf)
                .then(Commands.argument("player", StringArgumentType.word()).requires(s -> s.hasPermission(2))
                        .suggests(ONLINE_NAMES).executes(NicknameCommands::resetOther)));
        // « set » est visible de tous (sans lui, un joueur ne voit que « reset » en complétant) :
        // l'équipe pose celui d'un autre (« set <joueur> <nom> »), les autres le leur (« set <nom> »).
        // Deux branches exclusives par le droit : à égalité, Brigadier prendrait la première sans repli.
        root.then(Commands.literal("set")
                .then(Commands.argument("player", StringArgumentType.word()).requires(s -> s.hasPermission(2))
                        .suggests(ONLINE_NAMES)
                        .then(Commands.argument("name", StringArgumentType.greedyString())
                                .executes(NicknameCommands::setOther)))
                .then(Commands.argument("self", StringArgumentType.greedyString())
                        .requires(s -> !s.hasPermission(2)).executes(NicknameCommands::setSelfExplicit)));
        root.then(Commands.literal("whois").requires(s -> s.hasPermission(2))
                .then(Commands.argument("who", StringArgumentType.greedyString()).executes(NicknameCommands::whois)));
        root.then(Commands.argument("name", StringArgumentType.greedyString()).executes(NicknameCommands::setSelf));
        dispatcher.register(root);
    }

    // ---------------------------------------------------------------------------------------------
    // Pour soi
    // ---------------------------------------------------------------------------------------------

    private static int show(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        Optional<String> nick = NicknameService.nicknameOf(ctx.getSource().getServer(), player.getUUID());
        if (nick.isPresent()) {
            ctx.getSource().sendSuccess(() -> Component.translatable(KEY + "show", nick.get()), false);
            return 1;
        }
        ctx.getSource().sendSuccess(() -> Component.translatable(KEY + "show.none"), false);
        return 0;
    }

    private static int setSelf(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        return setSelf(ctx, StringArgumentType.getString(ctx, "name"));
    }

    private static int setSelfExplicit(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        return setSelf(ctx, StringArgumentType.getString(ctx, "self"));
    }

    private static int setSelf(CommandContext<CommandSourceStack> ctx, String name) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        Verdict verdict = NicknameService.trySet(ctx.getSource().getServer(), player.getUUID(), name, false);
        if (!verdict.ok()) {
            ctx.getSource().sendFailure(refusal(verdict));
            return 0;
        }
        ctx.getSource().sendSuccess(() -> Component.translatable(KEY + "set", verdict.nickname()), false);
        return 1;
    }

    private static int resetSelf(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        if (!NicknameService.reset(ctx.getSource().getServer(), player.getUUID())) {
            ctx.getSource().sendFailure(Component.translatable(KEY + "reset.none"));
            return 0;
        }
        ctx.getSource().sendSuccess(() -> Component.translatable(KEY + "reset"), false);
        return 1;
    }

    // ---------------------------------------------------------------------------------------------
    // Équipe
    // ---------------------------------------------------------------------------------------------

    private static Optional<UUID> target(CommandContext<CommandSourceStack> ctx) {
        String name = StringArgumentType.getString(ctx, "player");
        Optional<UUID> found = NicknameService.playerByRealName(ctx.getSource().getServer(), name);
        if (found.isEmpty()) {
            ctx.getSource().sendFailure(Component.translatable(KEY + "unknown_player", name));
        }
        return found;
    }

    private static int setOther(CommandContext<CommandSourceStack> ctx) {
        Optional<UUID> who = target(ctx);
        if (who.isEmpty()) {
            return 0;
        }
        MinecraftServer server = ctx.getSource().getServer();
        Verdict verdict = NicknameService.trySet(server, who.get(), StringArgumentType.getString(ctx, "name"), true);
        if (!verdict.ok()) {
            ctx.getSource().sendFailure(refusal(verdict));
            return 0;
        }
        String real = NicknameService.realNameOf(server, who.get());
        LOGGER.info("[surnom] {} a donne le surnom \"{}\" a {} ({})", ctx.getSource().getTextName(), verdict.nickname(),
                real, who.get());
        ServerPlayer online = server.getPlayerList().getPlayer(who.get());
        if (online != null) {
            online.sendSystemMessage(Component.translatable(KEY + "changed_by_staff", verdict.nickname()));
        }
        ctx.getSource().sendSuccess(() -> Component.translatable(KEY + "set.other", real, verdict.nickname()), true);
        return 1;
    }

    private static int resetOther(CommandContext<CommandSourceStack> ctx) {
        Optional<UUID> who = target(ctx);
        if (who.isEmpty()) {
            return 0;
        }
        MinecraftServer server = ctx.getSource().getServer();
        String real = NicknameService.realNameOf(server, who.get());
        if (!NicknameService.reset(server, who.get())) {
            ctx.getSource().sendFailure(Component.translatable(KEY + "reset.none.other", real));
            return 0;
        }
        LOGGER.info("[surnom] {} a retire le surnom de {} ({})", ctx.getSource().getTextName(), real, who.get());
        ServerPlayer online = server.getPlayerList().getPlayer(who.get());
        if (online != null) {
            online.sendSystemMessage(Component.translatable(KEY + "reset_by_staff"));
        }
        ctx.getSource().sendSuccess(() -> Component.translatable(KEY + "reset.other", real), true);
        return 1;
    }

    private static int whois(CommandContext<CommandSourceStack> ctx) {
        MinecraftServer server = ctx.getSource().getServer();
        String query = StringArgumentType.getString(ctx, "who");
        NicknameData data = NicknameSavedData.get(server).data();
        int found = 0;
        StringBuilder log = new StringBuilder();

        Optional<UUID> byReal = NicknameService.playerByRealName(server, query);
        if (byReal.isPresent()) {
            found++;
            String real = NicknameService.realNameOf(server, byReal.get());
            Optional<String> nick = data.nickname(byReal.get());
            if (nick.isPresent()) {
                ctx.getSource().sendSuccess(() -> Component.translatable(KEY + "whois.real", real, nick.get()), false);
            } else {
                ctx.getSource().sendSuccess(() -> Component.translatable(KEY + "whois.real.none", real), false);
            }
            log.append("vrai nom ").append(real).append(" -> surnom ").append(nick.orElse("(aucun)"));
        }
        Optional<UUID> byNick = data.ownerOfNickname(query);
        if (byNick.isPresent()) {
            found++;
            String real = NicknameService.realNameOf(server, byNick.get());
            String nick = data.nickname(byNick.get()).orElse(query);
            ctx.getSource().sendSuccess(() -> Component.translatable(KEY + "whois.nick", nick, real), false);
            if (log.length() > 0) {
                log.append(" ; ");
            }
            log.append("surnom ").append(nick).append(" -> vrai nom ").append(real);
        }
        if (found == 0) {
            ctx.getSource().sendFailure(Component.translatable(KEY + "whois.none", query));
            log.append("aucun resultat");
        }
        // Chaque consultation est écrite au journal du serveur : le vrai nom derrière un surnom n'est pas anodin.
        LOGGER.info("[surnom] whois par {} sur \"{}\" : {}", ctx.getSource().getTextName(), query, log);
        return found;
    }

    // ---------------------------------------------------------------------------------------------
    // Messages
    // ---------------------------------------------------------------------------------------------

    /** Le message précis d'un refus : {@code command.oneforallsurvival.nickname.refused.<raison>}. */
    public static Component refusal(Verdict verdict) {
        String key = KEY + "refused." + verdict.refusal().name().toLowerCase(java.util.Locale.ROOT);
        if (verdict.refusal() == Refusal.COOLDOWN) {
            return Component.translatable(key, duration(Long.parseLong(verdict.argument())));
        }
        if (verdict.argument().isEmpty()) {
            return Component.translatable(key);
        }
        return Component.translatable(key, verdict.argument());
    }

    /** « 9 min 41 s », « 41 s » : le temps restant, arrondi à la seconde supérieure. */
    static String duration(long millis) {
        long seconds = Math.max(1, (millis + 999) / 1000);
        long minutes = seconds / 60;
        return minutes > 0 ? minutes + " min " + (seconds % 60) + " s" : seconds + " s";
    }
}
