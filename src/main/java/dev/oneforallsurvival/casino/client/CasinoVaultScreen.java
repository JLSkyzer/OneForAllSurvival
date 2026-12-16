package dev.oneforallsurvival.casino.client;

import dev.oneforallsurvival.bench.BenchNetwork;
import dev.oneforallsurvival.casino.CasinoVaultActionPacket;
import dev.oneforallsurvival.casino.CasinoVaultMenu;
import dev.oneforallsurvival.economy.CoinRequest;
import dev.oneforallsurvival.economy.client.CoinAccountScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

/** L'écran du coffre du casino : l'écran commun des pièces ({@link CoinAccountScreen}), ses demandes vont dans un {@link CasinoVaultActionPacket}. */
public final class CasinoVaultScreen extends CoinAccountScreen<CasinoVaultMenu> {

    public CasinoVaultScreen(CasinoVaultMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
    }

    @Override
    protected void send(CoinRequest request) {
        BenchNetwork.CHANNEL.sendToServer(new CasinoVaultActionPacket(menu.pos(), request));
    }
}
