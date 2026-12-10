package dev.oneforallsurvival.townhall;

import com.mojang.logging.LogUtils;
import dev.oneforallsurvival.economy.Coin;
import dev.oneforallsurvival.economy.CoinMath;
import dev.oneforallsurvival.economy.EconomyConfig;
import dev.oneforallsurvival.economy.EconomyLedger;
import dev.oneforallsurvival.economy.HeldGoods;
import dev.oneforallsurvival.economy.MoneyTransfer;
import dev.oneforallsurvival.economy.PlayerCoins;
import dev.oneforallsurvival.economy.SafeAccounts;
import dev.oneforallsurvival.economy.TreasuryAccount;
import dev.oneforallsurvival.economy.debit.DebitPlan;
import dev.oneforallsurvival.economy.debit.DirectDebit;
import dev.oneforallsurvival.economy.town.TreasuryLedger;
import dev.oneforallsurvival.economy.trade.TradeEscrow;
import dev.oneforallsurvival.economy.trade.TradeService;
import dev.oneforallsurvival.economy.trade.TradeSession;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraftforge.common.UsernameCache;
import net.minecraftforge.event.entity.player.PlayerEvent;
import org.slf4j.Logger;

/**
 * Le prélèvement de l'impôt (lot M2, tâche 1), au profit du trésor : rien n'est créé ni détruit.
 *
 * <p>À la clôture de minuit ({@link TownDay}), un connecté paie sur tout ce qu'il a (pièces portées et bourses,
 * attente, coffre-fort) ; un absent paie sur son coffre et son attente, et ses pièces portées à sa prochaine connexion,
 * un prélèvement par jour manqué (au plus {@code payMaxMissedDays}, comme la paie), le seuil exempté n'étant compté
 * qu'une fois par jour ({@link WealthTax#carriedDue}). La marque {@value #MARK} du joueur dit le dernier jour réglé :
 * un nouveau venu ne paie pas le passé. Les étals, le trésor et les caisses ne sont jamais imposés. Fil du serveur.
 */
public final class TownLevy {

    /** Sous {@link Player#PERSISTED_NBT_TAG} : le dernier jour d'impôt réglé par ce joueur. */
    public static final String MARK = "oneforallsurvival_levy_day";
    private static final String NOTICE = "message.oneforallsurvival.townhall.levy";
    private static final String LEDGER = "Impôt sur les coffres-forts et les pièces portées";
    private static final Logger LOGGER = LogUtils.getLogger();

    private TownLevy() {}

    /** La clôture du jour {@code day}. */
    public static void midnight(MinecraftServer server, LocalDate day, long now) {
        TownTaxes taxes = TownTaxes.get(server);
        int percent = taxes.wealthPercent();
        long exemption = EconomyConfig.wealthTaxExemption();
        TownLevyData data = TownLevyData.get(server);
        TownLevyData.Day entry = data.open(day, percent, exemption);
        SafeAccounts safes = SafeAccounts.get(server);
        HeldGoods held = HeldGoods.get(server);

        Set<UUID> payers = new LinkedHashSet<>();
        if (percent > 0) {
            payers.addAll(safes.owners());
            payers.addAll(held.pendingOwners());
        }
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            payers.add(player.getUUID());
        }

        long total = 0L;
        int count = 0;
        for (UUID payer : payers) {
            ServerPlayer online = server.getPlayerList().getPlayer(payer);
            if (online != null && online.hasDisconnected()) {
                online = null;
            }
            long taken = 0L;
            if (percent > 0) {
                if (online != null) {
                    gather(online);
                }
                EnumMap<Coin, Long> carried = online == null ? null : PlayerCoins.held(online);
                long base = sum(value(carried), sum(value(held.pendingCoins(payer)), safes.total(payer)));
                taken = take(server, payer, online, carried, true, WealthTax.due(value(carried), exemption, percent) + WealthTax.due(base - value(carried), exemption, percent)); // MUTATION
                if (online == null) {
                    data.base(entry, payer, base, taken);
                }
                if (taken > 0L) {
                    data.note(payer, now, taken);
                    record(server, payer, taken, percent);
                    total = sum(total, taken);
                    count++;
                    if (online != null) {
                        tell(online, taken, percent);
                    }
                }
            }
            if (online != null) {
                mark(online, day.toEpochDay());
            }
        }
        if (total > 0L) {
            TreasuryAccount.get(server).credit(CoinMath.decompose(total), TreasuryLedger.Kind.LEVY, null, "",
                    LEDGER + " (" + percent + " %), " + count + " contribuable(s)");
            LOGGER.info("Mairie : impot du {} a {} % : {} cuivres de {} contribuable(s)", day, percent, total, count);
        }
        data.close(entry, total, safes.totalMass());
    }

    /**
     * À la connexion, avant toute livraison : les jours manqués, du plus ancien au plus récent, sur les seules pièces
     * portées (le coffre et l'attente ont été imposés à chaque minuit).
     */
    public static void onLoggedIn(ServerPlayer player) {
        MinecraftServer server = player.server;
        // Une garde d'échange laissée par un arrêt brutal revient d'abord : elle compte dans les pièces portées.
        TradeEscrow.recover(player);
        TownLevyData data = TownLevyData.get(server);
        Long since = mark(player);
        if (since != null) {
            List<TownLevyData.Day> missed = new ArrayList<>();
            for (TownLevyData.Day day : data.days()) {
                if (day.date().toEpochDay() > since) {
                    missed.add(day);
                }
            }
            int skipped = Math.max(0, missed.size() - Math.max(1, EconomyConfig.payMaxMissedDays()));
            for (TownLevyData.Day day : missed.subList(skipped, missed.size())) {
                catchUp(player, data, day);
            }
        }
        mark(player, data.lastEpochDay());
    }

    /** Un jour manqué : la part des pièces portées, et l'avis de tout ce que ce jour a coûté. */
    private static void catchUp(ServerPlayer player, TownLevyData data, TownLevyData.Day day) {
        if (day.percent() <= 0) {
            return;
        }
        MinecraftServer server = player.server;
        UUID uuid = player.getUUID();
        TownLevyData.Base base = day.base(uuid);
        EnumMap<Coin, Long> carried = PlayerCoins.held(player);
        long owed = WealthTax.carriedDue(base.base(), base.taken(), value(carried), day.exemption(), day.percent());
        long taken = take(server, uuid, player, carried, false, owed);
        if (taken > 0L) {
            data.note(uuid, System.currentTimeMillis(), taken);
            record(server, uuid, taken, day.percent());
            TreasuryAccount.get(server).credit(CoinMath.decompose(taken), TreasuryLedger.Kind.LEVY, uuid,
                    player.getGameProfile().getName(), LEDGER + " (" + day.percent() + " %), à la connexion");
        }
        long cost = sum(base.taken(), taken);
        if (cost > 0L) {
            tell(player, cost, day.percent());
        }
    }

    /** Ramène sur le joueur les pièces posées ailleurs : échange en cours, curseur, grille de l'inventaire. */
    private static void gather(ServerPlayer player) {
        TradeSession session = TradeService.sessionOf(player.getUUID());
        if (session != null) {
            TradeService.cancel(session, TradeService.CancelReason.LEVY);
        }
        if (player.containerMenu != player.inventoryMenu) {
            player.closeContainer();
        }
        // Sans autre écran : fermer seulement s'il y a quelque chose à ramener (un « fermer » ferme aussi le tchat).
        if (!player.inventoryMenu.getCarried().isEmpty() || gridHolds(player.inventoryMenu)) {
            player.closeContainer();
        }
    }

    private static boolean gridHolds(InventoryMenu menu) {
        for (int slot = InventoryMenu.CRAFT_SLOT_START; slot < InventoryMenu.CRAFT_SLOT_END; slot++) {
            if (menu.getSlot(slot).hasItem()) {
                return true;
            }
        }
        return false;
    }

    /**
     * Retire {@code amount} cuivres, monnaie rendue : des pièces portées ({@code carried}), et si {@code everywhere}
     * aussi de l'attente et du coffre-fort. L'appelant verse au trésor ce qui est rendu.
     *
     * @return ce qui a été pris (0 si la somme est nulle ou introuvable)
     */
    private static long take(MinecraftServer server, UUID payer, @Nullable ServerPlayer online,
            @Nullable EnumMap<Coin, Long> carried, boolean everywhere, long amount) {
        HeldGoods held = HeldGoods.get(server);
        SafeAccounts safes = SafeAccounts.get(server);
        EnumMap<Coin, Long> none = new EnumMap<>(Coin.class);
        DebitPlan plan = DebitPlan.plan(carried, everywhere ? held.pendingCoins(payer) : none,
                everywhere ? safes.balance(payer) : none, amount).orElse(null);
        if (plan == null) {
            return 0L;
        }
        if (!plan.fromHeld().isEmpty()) {
            PlayerCoins.remove(online, plan.fromHeld());
        }
        if (!plan.fromPending().isEmpty()) {
            held.takeCoins(payer, plan.fromPending());
        }
        for (Map.Entry<Coin, Long> part : plan.fromSafe().entrySet()) {
            safes.withdraw(payer, part.getKey(), part.getValue());
        }
        DirectDebit.giveChange(server, payer, online, plan);
        return amount;
    }

    private static void record(MinecraftServer server, UUID payer, long amount, int percent) {
        String name = UsernameCache.getLastKnownUsername(payer);
        EconomyLedger.get(server).transferred(MoneyTransfer.WEALTH_TAX, amount, payer,
                "impot " + percent + " % de " + (name != null ? name : payer.toString()));
    }

    private static void tell(ServerPlayer player, long amount, int percent) {
        player.sendSystemMessage(Component.translatable(NOTICE, CoinMath.format(amount), percent));
    }

    @Nullable
    private static Long mark(ServerPlayer player) {
        CompoundTag persisted = player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        return persisted.contains(MARK, Tag.TAG_LONG) ? persisted.getLong(MARK) : null;
    }

    private static void mark(ServerPlayer player, long epochDay) {
        CompoundTag persisted = player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        persisted.putLong(MARK, epochDay);
        player.getPersistentData().put(Player.PERSISTED_NBT_TAG, persisted);
    }

    private static long value(@Nullable EnumMap<Coin, Long> coins) {
        return coins == null ? 0L : SafeAccounts.saturatedValue(coins);
    }

    private static long sum(long a, long b) {
        long total = a + b;
        return total < 0L ? Long.MAX_VALUE : total;
    }

    /** Branché sur le bus de Forge : avant la livraison de l'attente et avant les factures. */
    public static void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            onLoggedIn(player);
        }
    }
}
