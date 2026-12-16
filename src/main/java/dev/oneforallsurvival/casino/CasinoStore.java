package dev.oneforallsurvival.casino;

import dev.oneforallsurvival.economy.Coin;
import dev.oneforallsurvival.economy.CoinStore;

/** Le coffre d'un casino, vu comme un {@link CoinStore} : l'écran du coffre dépose, retire et change par {@code CoinActions}. */
public record CasinoStore(CasinoAccounts accounts, String casino) implements CoinStore {

    @Override
    public long count(Coin coin) {
        return accounts.count(casino, coin);
    }

    @Override
    public long room(Coin coin) {
        return accounts.room(casino, coin);
    }

    @Override
    public void add(Coin coin, long count) {
        accounts.add(casino, coin, count);
    }

    @Override
    public boolean remove(Coin coin, long count) {
        return accounts.remove(casino, coin, count);
    }

    @Override
    public boolean groupAll() {
        return accounts.group(casino);
    }

    @Override
    public boolean usesPurses() {
        return true;
    }
}
