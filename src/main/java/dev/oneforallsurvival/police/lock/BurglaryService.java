package dev.oneforallsurvival.police.lock;

import dev.oneforallsurvival.economy.Coin;
import dev.oneforallsurvival.economy.CoinMath;
import dev.oneforallsurvival.economy.EconomyClock;
import dev.oneforallsurvival.economy.PlayerCoins;
import dev.oneforallsurvival.economy.SafeAccounts;
import dev.oneforallsurvival.economy.SafeBlockEntity;
import dev.oneforallsurvival.economy.TreasuryAccount;
import dev.oneforallsurvival.economy.stall.MarketStallBlockEntity;
import dev.oneforallsurvival.economy.stall.StallLedger;
import dev.oneforallsurvival.economy.town.TreasuryLedger;
import dev.oneforallsurvival.police.PoliceAction;
import dev.oneforallsurvival.police.PoliceJournal;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.EnumMap;
import java.util.function.BooleanSupplier;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import net.minecraft.Util;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraftforge.network.NetworkHooks;

/**
 * Cambrioler le coffre-fort, l'étal ou le trésor (lot P3). Le voleur ne reçoit que ce qu'il peut porter, le reste ne
 * bouge pas ; rien ne le nomme dans les registres que lit la victime. La marque de forçage reste jusqu'à ce qu'on passe
 * une serrure sur le meuble.
 */
public final class BurglaryService {

    static final String MESSAGE = "message.oneforallsurvival.breakin.";
    private static final long VIEW_MILLIS = 60_000L;
    private static final DateTimeFormatter TIME =
            DateTimeFormatter.ofPattern("dd/MM HH:mm", Locale.ROOT).withZone(ZoneId.systemDefault());

    private BurglaryService() {}

    static void burgle(ServerPlayer thief, BlockPos pos, LockpickRules.Target target) {
        ServerLevel level = thief.serverLevel();
        LockStore store = LockStore.get(level);
        switch (target) {
            case SAFE -> safe(thief, level, store, pos);
            case STALL -> stall(thief, level, store, pos);
            case TREASURY -> treasury(thief, level, store, pos);
            default -> {
                return;
            }
        }
        LockSync.changed(level, pos);
    }

    private static void safe(ServerPlayer thief, ServerLevel level, LockStore store, BlockPos pos) {
        if (!(level.getBlockEntity(pos) instanceof SafeBlockEntity safe) || safe.owner() == null) {
            return;
        }
        UUID owner = safe.owner();
        SafeAccounts accounts = SafeAccounts.get(level.getServer());
        EnumMap<Coin, Long> taken = new EnumMap<>(Coin.class);
        for (Map.Entry<Coin, Long> entry : accounts.balance(owner).entrySet()) {
            long entered = PlayerCoins.receive(thief, entry.getKey(), entry.getValue());
            if (entered > 0L && accounts.withdraw(owner, entry.getKey(), entered)) {
                taken.put(entry.getKey(), entered);
            }
        }
        long value = CoinMath.valueOf(taken);
        store.breach(pos, 0L, EconomyClock.now(), value);
        PoliceJournal.record(thief.createCommandSourceStack(), owner, "", PoliceAction.BREAK_IN,
                "coffre-fort, " + value + " cuivres");
        thief.displayClientMessage(Component.translatable(MESSAGE + "taken", value), true);
    }

    private static void stall(ServerPlayer thief, ServerLevel level, LockStore store, BlockPos pos) {
        if (!(level.getBlockEntity(pos) instanceof MarketStallBlockEntity stall)) {
            return;
        }
        EnumMap<Coin, Long> taken = new EnumMap<>(Coin.class);
        for (Map.Entry<Coin, Long> entry : stall.cash().entrySet()) {
            long entered = PlayerCoins.receive(thief, entry.getKey(), entry.getValue());
            if (entered > 0L && stall.removeCash(entry.getKey(), entered)) {
                taken.put(entry.getKey(), entered);
            }
        }
        long value = CoinMath.valueOf(taken);
        stall.ledger().add(new StallLedger.Line(EconomyClock.now(), Util.NIL_UUID, "", StallLedger.Kind.BREAK_IN, "", 0,
                -value));
        stall.setChanged();
        store.breach(pos, 0L, EconomyClock.now(), value);
        PoliceJournal.record(thief.createCommandSourceStack(), stall.owner(), stall.ownerName(),
                PoliceAction.BREAK_IN, "étal, " + value + " cuivres");
        BlockPos at = stall.getBlockPos();
        openStock(thief, stall, () -> store.isBreached(at));
    }

    /** La vue en retrait seul du stock d'un étal, pour une minute. */
    public static void openStock(ServerPlayer player, MarketStallBlockEntity stall, BooleanSupplier still) {
        long until = System.currentTimeMillis() + VIEW_MILLIS;
        NetworkHooks.openScreen(player, new SimpleMenuProvider(
                (id, inventory, p) -> new BurglaryStockMenu(id, inventory, stall, until, still),
                Component.translatable("container.oneforallsurvival.stall.forced")));
    }

    private static void treasury(ServerPlayer thief, ServerLevel level, LockStore store, BlockPos pos) {
        TreasuryAccount account = TreasuryAccount.get(level.getServer());
        EnumMap<Coin, Long> taken = new EnumMap<>(Coin.class);
        for (Map.Entry<Coin, Long> entry : account.balance().entrySet()) {
            long entered = PlayerCoins.receive(thief, entry.getKey(), entry.getValue());
            if (entered > 0L && account.remove(entry.getKey(), entered)) {
                taken.put(entry.getKey(), entered);
            }
        }
        long value = CoinMath.valueOf(taken);
        // Aucune ligne au registre : le trou entre le solde attendu et le contenu se découvre.
        store.breach(pos, value, EconomyClock.now(), value);
        PoliceJournal.record(thief.createCommandSourceStack(), Util.NIL_UUID, "trésor", PoliceAction.BREAK_IN,
                "trésor, " + value + " cuivres");
        thief.displayClientMessage(Component.translatable(MESSAGE + "taken", value), true);
    }

    /** Ce que lit, à l'ouverture, qui a le droit sur un meuble forcé. */
    public static void tell(ServerPlayer player, BlockPos pos) {
        LockStore store = LockStore.get(player.serverLevel());
        if (!store.isBreached(pos)) {
            return;
        }
        player.sendSystemMessage(Component.translatable(MESSAGE + "trace"));
        for (LockStore.BreakIn entry : store.breakIns(pos)) {
            player.sendSystemMessage(Component.translatable(MESSAGE + "line",
                    TIME.format(Instant.ofEpochMilli(entry.time())), entry.value()));
        }
        if (store.missing(pos) > 0L) {
            player.sendSystemMessage(Component.translatable(MESSAGE + "missing", store.missing(pos)));
        }
    }

    /** La marque s'efface ; au trésor, le manque entre alors au registre. */
    public static boolean repair(ServerPlayer player, ServerLevel level, BlockPos pos) {
        LockStore store = LockStore.get(level);
        if (!store.isBreached(pos)) {
            return false;
        }
        long missing = store.missing(pos);
        if (missing > 0L) {
            TreasuryAccount.get(level.getServer()).note(new TreasuryLedger.Line(EconomyClock.now(), player.getUUID(),
                    player.getGameProfile().getName(), TreasuryLedger.Kind.SHORTFALL, -missing, "effraction"));
        }
        store.repair(pos);
        LockSync.changed(level, pos);
        return true;
    }
}
