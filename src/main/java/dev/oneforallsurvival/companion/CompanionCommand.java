package dev.oneforallsurvival.companion;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.util.Arrays;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;

/**
 * {@code /compagnon <nom> [joueur]} : réservé à l'équipe (niveau 2, les opérateurs). La même commande fait apparaître
 * puis disparaître le compagnon du joueur visé, soi-même par défaut.
 */
public final class CompanionCommand {

    private static final String K = "command.oneforallsurvival.companion.";

    @SubscribeEvent
    public void onRegisterCommands(RegisterCommandsEvent event) {
        register(event.getDispatcher());
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(command());
    }

    private static LiteralArgumentBuilder<CommandSourceStack> command() {
        return Commands.literal("compagnon")
                .requires(source -> source.hasPermission(2))
                .then(Commands.argument("nom", StringArgumentType.word())
                        .suggests((ctx, builder) -> SharedSuggestionProvider.suggest(
                                Arrays.stream(CompanionKind.values()).map(CompanionKind::id), builder))
                        .executes(ctx -> run(ctx, ctx.getSource().getPlayerOrException()))
                        .then(Commands.argument("joueur", EntityArgument.player())
                                .executes(ctx -> run(ctx, EntityArgument.getPlayer(ctx, "joueur")))));
    }

    private static int run(CommandContext<CommandSourceStack> ctx, ServerPlayer target) throws CommandSyntaxException {
        String name = StringArgumentType.getString(ctx, "nom");
        CompanionKind kind = CompanionKind.byId(name).orElse(null);
        if (kind == null) {
            ctx.getSource().sendFailure(Component.translatable(K + "unknown", name, choices()));
            return 0;
        }
        boolean spawned = CompanionManager.toggle(target, kind);
        ctx.getSource().sendSuccess(() -> Component.translatable(K + (spawned ? "spawned" : "removed"),
                kind.displayName(), target.getDisplayName()), true);
        return 1;
    }

    private static String choices() {
        return String.join(", ", Arrays.stream(CompanionKind.values()).map(CompanionKind::id).toList());
    }
}
