package dev.oneforallsurvival.casino.discord;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import java.util.stream.Collectors;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;

/**
 * {@code /casino alertes test|recharger} (équipe, niveau 2) : envoie un message d'essai sur le salon Discord, et relit le
 * fichier des alertes sans redémarrer. Aucune réponse ne cite l'adresse du webhook.
 */
public final class DiscordCommands {

    private static final String K = "command.oneforallsurvival.casino.alertes_";

    private DiscordCommands() {}

    /** Le nœud {@code alertes}, à brancher sous {@code /casino}. */
    public static LiteralArgumentBuilder<CommandSourceStack> node() {
        return Commands.literal("alertes").requires(s -> s.hasPermission(2))
                .then(Commands.literal("test").executes(DiscordCommands::test))
                .then(Commands.literal("recharger").executes(DiscordCommands::reload));
    }

    private static int reload(CommandContext<CommandSourceStack> ctx) {
        DiscordAlerts.Loaded result = DiscordAlerts.reload();
        CommandSourceStack source = ctx.getSource();
        for (String warning : result.warnings()) {
            source.sendFailure(Component.translatable(K + "warning", warning));
        }
        if (result.created()) {
            source.sendSuccess(() -> Component.translatable(K + "created"), false);
            return 1;
        }
        if (!result.readable()) {
            source.sendFailure(Component.translatable(K + "unreadable"));
            return 0;
        }
        switch (result.state()) {
            case ON -> source.sendSuccess(() -> Component.translatable(K + "on", result.settings().events().stream()
                    .map(DiscordSettings.Event::key).collect(Collectors.joining(", "))), false);
            case DISABLED -> source.sendSuccess(() -> Component.translatable(K + "disabled"), false);
            case NO_URL -> source.sendSuccess(() -> Component.translatable(K + "no_url"), false);
            case BAD_URL -> source.sendFailure(Component.translatable(K + "bad_url"));
        }
        return 1;
    }

    private static int test(CommandContext<CommandSourceStack> ctx) {
        CommandSourceStack source = ctx.getSource();
        boolean queued = DiscordAlerts.sendTest(outcome -> source.getServer().execute(() -> {
            if (outcome.success()) {
                source.sendSuccess(() -> Component.translatable(K + "test_ok", outcome.status()), false);
            } else {
                source.sendFailure(Component.translatable(K + "test_failed", outcome.failure().label()
                        + (outcome.status() > 0 ? ", code " + outcome.status() : "")));
            }
        }));
        if (!queued) {
            if (!DiscordAlerts.settings().sendable()) {
                source.sendFailure(Component.translatable(K + "test_off"));
            }
            return 0; // file pleine : le retour de l'envoi le dit
        }
        source.sendSuccess(() -> Component.translatable(K + "test_queued"), false);
        return 1;
    }
}
