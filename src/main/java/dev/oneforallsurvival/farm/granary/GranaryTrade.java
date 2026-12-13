package dev.oneforallsurvival.farm.granary;

import dev.oneforallsurvival.economy.CoinMath;
import dev.oneforallsurvival.economy.CommerceDelivery;
import dev.oneforallsurvival.economy.EconomyLedger;
import dev.oneforallsurvival.economy.MoneyTransfer;
import dev.oneforallsurvival.economy.TreasuryAccount;
import dev.oneforallsurvival.economy.quest.QuestProgress;
import dev.oneforallsurvival.economy.town.TreasuryLedger;
import dev.oneforallsurvival.townhall.RecordAuthor;
import dev.oneforallsurvival.townhall.RecordSubject;
import dev.oneforallsurvival.townhall.TownHall;
import java.util.Optional;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * Les mouvements d'un joueur au grenier, côté ville : le dépôt net compte pour la quête « Livrer » et se paie au prix
 * fixé, par le trésor ; un retrait est à rendre avant tout nouveau paiement.
 */
public final class GranaryTrade {

    public static final String MESSAGE = GranaryBlock.MESSAGE;

    private GranaryTrade() {}

    public static void withdrawn(ServerPlayer player, Item item, int count) {
        GranaryCompression.Base base = GranaryCompression.of(player.server, item);
        GranaryMarket.get(player.server).took(player.getUUID(), id(base.item()), count * base.factor());
    }

    public static void deposited(ServerPlayer player, Item item, int count) {
        MinecraftServer server = player.server;
        GranaryMarket market = GranaryMarket.get(server);
        String id = id(item);
        // La dette se tient en unités de base : du blé sorti en bottes reste à rendre, et inversement.
        GranaryCompression.Base base = GranaryCompression.of(server, item);
        int net = market.gave(player.getUUID(), id(base.item()), count * base.factor()) / base.factor();
        if (net <= 0) {
            return;
        }
        QuestProgress.deliver(player, new ItemStack(item, net));
        GranaryMarket.Offer offer = market.offer(id).orElse(null);
        if (offer == null) {
            return;
        }
        TreasuryAccount treasury = TreasuryAccount.get(server);
        int units = GranaryMarket.affordable(net, offer, treasury.total());
        if (units <= 0) {
            if (offer.remaining() > 0) {
                player.displayClientMessage(Component.translatable(MESSAGE + "treasury_empty"), true);
            }
            return;
        }
        long amount = units * offer.price();
        if (!treasury.payValue(amount)) {
            return;
        }
        market.bought(id, units);
        CommerceDelivery.payToSafeFirst(server, player.getUUID(), amount);
        String name = player.getGameProfile().getName();
        String what = units + " × " + id;
        treasury.note(new TreasuryLedger.Line(System.currentTimeMillis(), player.getUUID(), name,
                TreasuryLedger.Kind.SPEND, amount, "Grenier : " + what));
        EconomyLedger.get(server).transferred(MoneyTransfer.GRANARY_BUY, amount, player.getUUID(), name + " : " + what);
        player.sendSystemMessage(Component.translatable(MESSAGE + "bought", units, item.getDescription(),
                CoinMath.format(amount)));
    }

    /** Qui fixe les prix : le maire ou l'équipe. */
    public static boolean canSetPrices(ServerPlayer player) {
        return GranaryAccess.staff(player) || !(player instanceof net.minecraftforge.common.util.FakePlayer)
                && dev.oneforallsurvival.role.RoleGate.isMayor(player);
    }

    /** Fixe (ou remplace) l'offre et l'inscrit au registre public. {@code item} doit être accepté par le grenier. */
    public static boolean setOffer(MinecraftServer server, RecordAuthor author, Item item, long price, int quantity,
            String reason) {
        if (price < 1L || price > GranaryMarket.MAX_PRICE || quantity < 1 || quantity > GranaryMarket.MAX_QUANTITY
                || !GranaryBlockEntity.accepts(new ItemStack(item))) {
            return false;
        }
        GranaryMarket market = GranaryMarket.get(server);
        String id = id(item);
        String before = market.offer(id).map(o -> Long.toString(o.price())).orElse("0");
        market.setOffer(id, new GranaryMarket.Offer(price, quantity));
        TownHall.decided(server, author, RecordSubject.GRANARY_PRICE, id, before, Long.toString(price), quantity, reason);
        return true;
    }

    public static boolean removeOffer(MinecraftServer server, RecordAuthor author, String id, String reason) {
        GranaryMarket market = GranaryMarket.get(server);
        Optional<GranaryMarket.Offer> offer = market.offer(id);
        if (offer.isEmpty() || !market.removeOffer(id)) {
            return false;
        }
        TownHall.decided(server, author, RecordSubject.GRANARY_PRICE, id, Long.toString(offer.get().price()), "0", 0,
                reason);
        return true;
    }

    private static String id(Item item) {
        return BuiltInRegistries.ITEM.getKey(item).toString();
    }
}
