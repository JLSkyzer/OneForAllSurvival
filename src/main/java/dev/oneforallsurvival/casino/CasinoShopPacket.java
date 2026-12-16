package dev.oneforallsurvival.casino;

import java.util.EnumMap;
import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraftforge.network.NetworkEvent;

/**
 * Client vers serveur : « j'achète » (PNJ vendeur) ou « je revends » (PNJ racheteur) ces jetons, par valeur. Le serveur
 * ne croit rien : joueur en ligne, écran de ce PNJ ouvert, PNJ vivant et à portée, relié à un casino qui existe, nombres
 * bornés. Le résultat est dit au joueur et rendu à l'écran.
 */
public record CasinoShopPacket(int npcId, int ones, int fives, int twentyFives) {

    public void encode(FriendlyByteBuf buf) {
        buf.writeInt(npcId);
        buf.writeInt(ones);
        buf.writeInt(fives);
        buf.writeInt(twentyFives);
    }

    public static CasinoShopPacket decode(FriendlyByteBuf buf) {
        return new CasinoShopPacket(buf.readInt(), buf.readInt(), buf.readInt(), buf.readInt());
    }

    public static void handle(CasinoShopPacket packet, Supplier<NetworkEvent.Context> context) {
        ServerPlayer sender = context.get().getSender();
        if (sender != null) {
            apply(sender, packet);
        }
    }

    /** Le contrôle et l'échange, sans le réseau ; vide si le paquet n'a rien à faire (client menteur ou parti). */
    public static java.util.Optional<CasinoTrade.Outcome> apply(ServerPlayer player, CasinoShopPacket packet) {
        MinecraftServer server = player.server;
        if (player.connection == null || !player.connection.isAcceptingMessages()
                || server.getPlayerList().getPlayer(player.getUUID()) != player) {
            return java.util.Optional.empty();
        }
        if (!(player.containerMenu instanceof CasinoShopMenu menu) || menu.npcId() != packet.npcId
                || !menu.stillValid(player)) {
            return java.util.Optional.empty();
        }
        Entity entity = player.level().getEntity(packet.npcId);
        if (!(entity instanceof CasinoNpcEntity npc) || npc.casino() == null) {
            return java.util.Optional.empty();
        }
        int max = CasinoConfig.shopMaxPerValue();
        EnumMap<ChipValue, Long> chips = new EnumMap<>(ChipValue.class);
        chips.put(ChipValue.ONE, (long) Math.max(0, Math.min(max, packet.ones)));
        chips.put(ChipValue.FIVE, (long) Math.max(0, Math.min(max, packet.fives)));
        chips.put(ChipValue.TWENTY_FIVE, (long) Math.max(0, Math.min(max, packet.twentyFives)));
        chips.values().removeIf(n -> n <= 0L);
        CasinoTrade.Outcome outcome = npc.kind() == CasinoNpcEntity.BUYER
                ? CasinoTrade.redeem(player, npc.casino(), chips)
                : CasinoTrade.buy(player, npc.casino(), chips);
        menu.setResult(outcome.result());
        String key = "message.oneforallsurvival.casino." + (npc.kind() == CasinoNpcEntity.BUYER ? "redeem." : "buy.")
                + outcome.result().name().toLowerCase(java.util.Locale.ROOT);
        player.displayClientMessage(Component.translatable(key, outcome.units(),
                dev.oneforallsurvival.economy.CoinMath.format(outcome.price())), true);
        menu.broadcastChanges();
        return java.util.Optional.of(outcome);
    }
}
