package dev.oneforallsurvival.mine;

import com.mojang.brigadier.CommandDispatcher;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import dev.oneforallsurvival.OneForAllSurvival;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * {@code /mine reset} (équipe, niveau 2) déclenche le reset à chaud, {@code /mine status} (équipe) montre l'état,
 * {@code /mine enter} (équipe) entre sans portail, {@code /mine leave} (tous) ramène hors de la mine.
 */
@Mod.EventBusSubscriber(modid = OneForAllSurvival.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class MineCommands {

    private MineCommands() {}

    @SubscribeEvent
    public static void onRegister(RegisterCommandsEvent event) {
        CommandDispatcher<CommandSourceStack> d = event.getDispatcher();
        d.register(Commands.literal("mine")
                .then(Commands.literal("reset").requires(s -> s.hasPermission(2)).executes(c -> {
                    MineWorld.requestReset();
                    c.getSource().sendSuccess(() -> Component.translatable("command.oneforallsurvival.mine.reset"), true);
                    return 1;
                }))
                .then(Commands.literal("status").requires(s -> s.hasPermission(2)).executes(c -> {
                    var server = c.getSource().getServer();
                    MineSavedData data = MineSavedData.get(server);
                    String next = DateTimeFormatter.ofPattern("dd/MM HH:mm").format(
                            MineWorld.nextReset().atZone(MineWorld.zone));
                    c.getSource().sendSuccess(() -> Component.translatable("command.oneforallsurvival.mine.status",
                            data.generation(), data.seed(), MineWorld.playersInMine(server).size(), next), false);
                    return 1;
                }))
                .then(Commands.literal("enter").requires(s -> s.hasPermission(2)).executes(c -> {
                    ServerPlayer p = c.getSource().getPlayerOrException();
                    var pos = p.blockPosition();
                    if (!MineKeys.isMine(p.level())) {
                        MineWorld.later(() -> MineWorld.enterNow(p, pos));
                    }
                    return 1;
                }))
                .then(Commands.literal("leave").executes(c -> {
                    ServerPlayer p = c.getSource().getPlayerOrException();
                    if (!MineKeys.isMine(p.level())) {
                        c.getSource().sendFailure(Component.translatable("command.oneforallsurvival.mine.not_inside"));
                        return 0;
                    }
                    MineWorld.later(() -> MineWorld.leaveNow(p));
                    return 1;
                })));
    }
}
