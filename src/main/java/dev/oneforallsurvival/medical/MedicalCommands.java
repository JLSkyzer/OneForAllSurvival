package dev.oneforallsurvival.medical;

import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.GameProfileArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.RegisterCommandsEvent;

/**
 * {@code /medical} (niveau 2, l'équipe seule) : {@code traces [joueur]} lit le registre caché des mises à terre et des
 * achèvements ({@link AssaultTraces}), {@code revive <joueur>} relève un joueur à terre comme le garde-fou.
 */
public final class MedicalCommands {

    /** Lignes montrées d'un coup (les plus récentes). */
    private static final int SHOWN = 20;
    private static final String KEY = "command.oneforallsurvival.medical.";

    private MedicalCommands() {}

    public static void onRegisterCommands(RegisterCommandsEvent event) {
        register(event.getDispatcher());
    }

    static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        var root = Commands.literal("medical").requires(s -> s.hasPermission(2));
        root.then(Commands.literal("traces")
                .executes(ctx -> traces(ctx, null))
                .then(Commands.argument("joueur", GameProfileArgument.gameProfile())
                        .executes(ctx -> traces(ctx, GameProfileArgument.getGameProfiles(ctx, "joueur")))));
        root.then(Commands.literal("revive")
                .then(Commands.argument("joueur", EntityArgument.player()).executes(MedicalCommands::revive)));
        dispatcher.register(root);
    }

    private static int traces(CommandContext<CommandSourceStack> ctx, Collection<GameProfile> who) {
        CommandSourceStack source = ctx.getSource();
        MinecraftServer server = source.getServer();
        List<AssaultTraces.Trace> lines = new ArrayList<>();
        AssaultTraces all = AssaultTraces.get(server);
        if (who == null) {
            lines.addAll(all.all());
        } else {
            for (GameProfile profile : who) {
                lines.addAll(all.of(profile.getId()));
            }
        }
        if (lines.isEmpty()) {
            source.sendSuccess(() -> Component.translatable(KEY + "traces.none"), false);
            return 0;
        }
        int total = lines.size();
        source.sendSuccess(() -> Component.translatable(KEY + "traces.header", total), false);
        for (int i = total - 1; i >= Math.max(0, total - SHOWN); i--) {
            AssaultTraces.Trace t = lines.get(i);
            String where = t.dimension().toString();
            Component line = t.kind() == AssaultTraces.Kind.DOWNED
                    ? Component.translatable(KEY + "traces.downed", t.gameTime(), name(server, t.aggressor()),
                            name(server, t.victim()), t.damageType(), t.item(), where, t.pos().getX(),
                            t.pos().getY(), t.pos().getZ())
                    : Component.translatable(KEY + "traces.finished", t.gameTime(), name(server, t.aggressor()),
                            name(server, t.victim()), t.hits(), t.damageType(), t.item(), where,
                            t.pos().getX(), t.pos().getY(), t.pos().getZ());
            source.sendSuccess(() -> line, false);
        }
        return total;
    }

    private static int revive(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer patient = EntityArgument.getPlayer(ctx, "joueur");
        if (!DownedService.revive(patient, DownedService.Revival.STAFF)) {
            ctx.getSource().sendFailure(Component.translatable(KEY + "revive.not_downed", patient.getDisplayName()));
            return 0;
        }
        ctx.getSource().sendSuccess(() -> Component.translatable(KEY + "revive.done", patient.getDisplayName()), true);
        return 1;
    }

    private static String name(MinecraftServer server, UUID id) {
        ServerPlayer online = server.getPlayerList().getPlayer(id);
        if (online != null) {
            return online.getGameProfile().getName();
        }
        return server.getProfileCache().get(id).map(GameProfile::getName).orElse(id.toString());
    }
}
