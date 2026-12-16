package dev.oneforallsurvival.casino;

import dev.oneforallsurvival.economy.Coin;
import dev.oneforallsurvival.economy.CoinMath;
import dev.oneforallsurvival.economy.InventoryFit;
import dev.oneforallsurvival.economy.PlayerCoins;
import dev.oneforallsurvival.economy.stall.CommerceMath;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

/**
 * Les deux échanges des PNJ du casino (features 112 et 113), sans le réseau : acheter des jetons (les pièces du joueur
 * vont au coffre) et les revendre (le coffre paie). Chacun est tout ou rien : il vérifie tout d'abord, puis engage d'un
 * seul bloc sur le fil du serveur. Le casino ne crée ni ne détruit de pièces.
 */
public final class CasinoTrade {

    public enum Result {
        DONE,
        /** Rien de demandé. */
        NOTHING,
        /** Le joueur n'a pas assez de pièces. */
        NO_COINS,
        /** Le joueur n'a pas assez de jetons. */
        NO_CHIPS,
        /** Ce que le joueur reçoit ne tient pas dans son inventaire. */
        FULL,
        /** Le coffre ne peut pas payer : rien ne bouge, l'alerte de trésorerie part. */
        REFUSED,
        /** Le coffre est plein pour une coupure : rien ne bouge. */
        VAULT_FULL,
        /** Le casino n'existe plus ou le joueur n'est plus là. */
        GONE
    }

    /** @param units la valeur des jetons échangés ; @param price les cuivres échangés */
    public record Outcome(Result result, long units, long price) {}

    private CasinoTrade() {}

    private static Outcome fail(Result result) {
        return new Outcome(result, 0L, 0L);
    }

    /** Les piles de jetons d'un lot (64 au plus par pile). */
    static List<ItemStack> stacks(Map<ChipValue, Long> chips) {
        List<ItemStack> out = new ArrayList<>();
        for (Map.Entry<ChipValue, Long> entry : chips.entrySet()) {
            long left = entry.getValue();
            int max = new ItemStack(entry.getKey().item()).getMaxStackSize();
            while (left > 0L) {
                int size = (int) Math.min(left, max);
                out.add(new ItemStack(entry.getKey().item(), size));
                left -= size;
            }
        }
        return out;
    }

    /** Les jetons que porte le joueur (inventaire, main gauche et armure comprises). */
    public static EnumMap<ChipValue, Long> held(ServerPlayer player) {
        EnumMap<ChipValue, Long> out = new EnumMap<>(ChipValue.class);
        Inventory inventory = player.getInventory();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (!stack.isEmpty()) {
                ChipValue.fromItem(stack.getItem()).ifPresent(v -> out.merge(v, (long) stack.getCount(), Long::sum));
            }
        }
        return out;
    }

    public static void removeChips(ServerPlayer player, Map<ChipValue, Long> chips) {
        Inventory inventory = player.getInventory();
        for (Map.Entry<ChipValue, Long> entry : chips.entrySet()) {
            long left = entry.getValue();
            for (int slot = 0; slot < inventory.getContainerSize() && left > 0L; slot++) {
                ItemStack stack = inventory.getItem(slot);
                if (!stack.isEmpty() && stack.getItem() == entry.getKey().item()) {
                    int moved = (int) Math.min(left, stack.getCount());
                    stack.shrink(moved);
                    left -= moved;
                }
            }
        }
    }

    /** Donne les jetons : dans l'inventaire, le reste (créatif, place disparue) tombe aux pieds du joueur. */
    public static void giveChips(ServerPlayer player, Map<ChipValue, Long> chips) {
        for (ItemStack stack : stacks(chips)) {
            ItemStack rest = stack.copy();
            player.getInventory().add(rest);
            if (!rest.isEmpty()) {
                player.drop(rest, false);
            }
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Achat
    // ---------------------------------------------------------------------------------------------

    /**
     * Le joueur achète ces jetons. Les pièces (prix = unités x prix d'une unité) sont prises dans ses bourses et son
     * inventaire, la monnaie lui est rendue, le paiement est versé au coffre, puis les jetons sont donnés. Si les pièces
     * manquent, si les jetons ne tiennent pas, ou si le coffre est plein, rien n'est pris.
     */
    public static Outcome buy(ServerPlayer player, String casino, Map<ChipValue, Long> wanted) {
        MinecraftServer server = player.server;
        CasinoAccounts accounts = CasinoAccounts.get(server);
        Optional<String> name = accounts.displayName(casino);
        if (name.isEmpty() || player.isRemoved()) {
            return fail(Result.GONE);
        }
        long units;
        long price;
        try {
            units = ChipMath.units(wanted);
            price = ChipMath.price(units, CasinoConfig.chipPrice());
        } catch (ArithmeticException e) {
            return fail(Result.NOTHING);
        }
        if (units <= 0L) {
            return fail(Result.NOTHING);
        }
        if (!PlayerCoins.canPay(player, price)) {
            return fail(Result.NO_COINS);
        }
        if (!InventoryFit.fits(player, stacks(wanted))) {
            return fail(Result.FULL);
        }
        EnumMap<Coin, Long> payment = CoinMath.decompose(price);
        for (Map.Entry<Coin, Long> part : payment.entrySet()) {
            if (part.getValue() > accounts.room(name.get(), part.getKey())) {
                return fail(Result.VAULT_FULL);
            }
        }
        if (!PlayerCoins.take(player, price)) {
            return fail(Result.NO_COINS);
        }
        if (!accounts.deposit(name.get(), payment)) {
            PlayerCoins.giveOrDrop(player, payment);
            return fail(Result.VAULT_FULL);
        }
        giveChips(player, wanted);
        accounts.recordSale(name.get(), units);
        accounts.note(name.get(), new CasinoLedger.Line(System.currentTimeMillis(), player.getUUID(),
                player.getGameProfile().getName(), CasinoLedger.Kind.SALE, price, units + " jetons"));
        CasinoAlerts.evaluate(server, name.get());
        return new Outcome(Result.DONE, units, price);
    }

    // ---------------------------------------------------------------------------------------------
    // Rachat
    // ---------------------------------------------------------------------------------------------

    /**
     * Le joueur revend ces jetons au prix de vente, sans frais. Le coffre paie ; s'il ne peut pas payer la somme entière,
     * la transaction est annulée en entier (aucune pièce ne sort, aucun jeton n'est pris), le joueur le lit et l'alerte de
     * trésorerie part. Pas de rachat partiel.
     */
    public static Outcome redeem(ServerPlayer player, String casino, Map<ChipValue, Long> offered) {
        MinecraftServer server = player.server;
        CasinoAccounts accounts = CasinoAccounts.get(server);
        Optional<String> name = accounts.displayName(casino);
        if (name.isEmpty() || player.isRemoved()) {
            return fail(Result.GONE);
        }
        long units;
        long value;
        try {
            units = ChipMath.units(offered);
            value = ChipMath.price(units, CasinoConfig.chipPrice());
        } catch (ArithmeticException e) {
            return fail(Result.NOTHING);
        }
        if (units <= 0L) {
            return fail(Result.NOTHING);
        }
        EnumMap<ChipValue, Long> have = held(player);
        for (Map.Entry<ChipValue, Long> entry : offered.entrySet()) {
            if (entry.getValue() < 0L || have.getOrDefault(entry.getKey(), 0L) < entry.getValue()) {
                return fail(Result.NO_CHIPS);
            }
        }
        long vault = accounts.total(name.get());
        if (CommerceMath.payFromBox(accounts.balance(name.get()), value, Coin::value).isEmpty()) {
            CasinoAlerts.onRefused(server, name.get(), player.getGameProfile().getName(), units,
                    Math.max(0L, value - vault));
            return new Outcome(Result.REFUSED, units, value);
        }
        List<ItemStack> coins = new ArrayList<>();
        for (Map.Entry<Coin, Long> part : CoinMath.decompose(value).entrySet()) {
            long left = part.getValue();
            int max = new ItemStack(part.getKey().item()).getMaxStackSize();
            while (left > 0L) {
                int size = (int) Math.min(left, max);
                coins.add(new ItemStack(part.getKey().item(), size));
                left -= size;
            }
        }
        // Une fois les jetons retirés, leur place se libère : on ne compte que ce qui est certain.
        if (!InventoryFit.fits(player, coins)) {
            return fail(Result.FULL);
        }
        removeChips(player, offered);
        if (!accounts.payValue(name.get(), value)) {
            giveChips(player, offered);
            return fail(Result.REFUSED);
        }
        PlayerCoins.giveOrDrop(player, CoinMath.decompose(value));
        accounts.recordRedeem(name.get(), units);
        accounts.note(name.get(), new CasinoLedger.Line(System.currentTimeMillis(), player.getUUID(),
                player.getGameProfile().getName(), CasinoLedger.Kind.BUYBACK, value, units + " jetons"));
        CasinoAlerts.evaluate(server, name.get());
        return new Outcome(Result.DONE, units, value);
    }
}
