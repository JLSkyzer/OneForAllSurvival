package dev.oneforallsurvival.casino;

import dev.oneforallsurvival.economy.Coin;
import dev.oneforallsurvival.economy.CoinAccountMenu;
import dev.oneforallsurvival.economy.CoinActions;
import dev.oneforallsurvival.economy.CoinActions.Result;
import dev.oneforallsurvival.economy.CoinRequest;
import dev.oneforallsurvival.economy.SafeBlock;
import java.util.Locale;
import java.util.Optional;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.NetworkEvent;

/**
 * Client vers serveur : une opération ({@link CoinRequest}) sur le coffre du casino en {@code pos}. Le serveur revalide
 * tout, comme au coffre-fort : joueur en ligne, demande conforme, distance, bloc du coffre noté, droit (gérant ou équipe),
 * écran de ce coffre ouvert. Ce qui change la valeur du coffre est noté au registre du casino (dépôt, retrait) et relit
 * la trésorerie ({@link CasinoAlerts#evaluate}) ; le change ne note rien.
 */
public record CasinoVaultActionPacket(BlockPos pos, CoinRequest request) {

    public void encode(FriendlyByteBuf buf) {
        buf.writeBlockPos(pos);
        request.encode(buf);
    }

    public static CasinoVaultActionPacket decode(FriendlyByteBuf buf) {
        return new CasinoVaultActionPacket(buf.readBlockPos(), CoinRequest.decode(buf));
    }

    public static void handle(CasinoVaultActionPacket packet, Supplier<NetworkEvent.Context> context) {
        ServerPlayer sender = context.get().getSender();
        if (sender == null) {
            return;
        }
        Result result = apply(sender, packet);
        if (CoinActions.isTold(result)) {
            sender.displayClientMessage(
                    Component.translatable(SafeBlock.MESSAGE + result.name().toLowerCase(Locale.ROOT)), true);
        }
        if (sender.containerMenu instanceof CoinAccountMenu menu) {
            menu.broadcastChanges();
        }
    }

    /** Le contrôle, l'opération et les notes, sans le réseau. */
    public static Result apply(ServerPlayer player, CasinoVaultActionPacket packet) {
        MinecraftServer server = player.server;
        if (player.connection == null || !player.connection.isAcceptingMessages()
                || server.getPlayerList().getPlayer(player.getUUID()) != player) {
            return Result.GONE;
        }
        CoinRequest request = packet.request;
        Optional<Coin> coin = request == null ? Optional.empty() : request.coinIfValid();
        if (coin.isEmpty()) {
            return Result.BAD_REQUEST;
        }
        ServerLevel level = player.serverLevel();
        BlockPos pos = packet.pos;
        if (pos == null || !level.isLoaded(pos)
                || player.distanceToSqr(Vec3.atCenterOf(pos)) > CasinoVaultBlock.MAX_DISTANCE_SQR) {
            return Result.TOO_FAR;
        }
        Optional<String> casino = CasinoVaultBlock.noted(level, pos);
        if (!level.getBlockState(pos).is(CasinoRegistry.VAULT.get()) || casino.isEmpty()) {
            return Result.NO_SAFE;
        }
        if (!CasinoRules.mayOpen(player, casino.get())) {
            return Result.NOT_ALLOWED;
        }
        if (!(player.containerMenu instanceof CasinoVaultMenu menu) || !menu.pos().equals(pos) || !menu.stillValid(player)) {
            return Result.NOT_OPEN;
        }
        CasinoAccounts accounts = CasinoAccounts.get(server);
        long before = accounts.total(casino.get());
        Result result = CoinActions.apply(player, new CasinoStore(accounts, casino.get()), request.action(), coin.get(),
                request.amount(), request.all());
        if (result == Result.DONE) {
            long delta = accounts.total(casino.get()) - before;
            if (delta != 0L) {
                accounts.note(casino.get(), new CasinoLedger.Line(System.currentTimeMillis(), player.getUUID(),
                        player.getGameProfile().getName(), delta > 0L ? CasinoLedger.Kind.DEPOSIT
                                : CasinoLedger.Kind.WITHDRAW, Math.abs(delta), ""));
                CasinoAlerts.evaluate(server, casino.get());
            }
        }
        return result;
    }
}
