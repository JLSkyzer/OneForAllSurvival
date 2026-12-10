package dev.oneforallsurvival.townhall;

import dev.oneforallsurvival.economy.EconomyConfig;
import java.util.Optional;
import javax.annotation.Nullable;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

/**
 * Les taux fixés par le maire, la taxe sur les ventes (lot M1) et l'impôt sur les coffres-forts et les pièces portées
 * (lot M2) : la valeur en vigueur et celle du lendemain, gardées avec le monde. Tant que rien n'est fixé, le réglage de l'équipe {@code salesTaxPercent} vaut (valeur de départ) ; la valeur
 * du maire entre à la clôture de minuit ({@link TownDay}), et le réglage de l'équipe ne compte alors plus. Toute lecture
 * est bornée par {@code salesTaxMaxPercent}. Fil du serveur.
 */
public final class TownTaxes extends SavedData {

    private static final String KEY = "oneforallsurvival_town_taxes";
    private static final String SALES = "salesTax";
    private static final String NEXT_SALES = "nextSalesTax";
    private static final String WEALTH = "wealthTax";
    private static final String NEXT_WEALTH = "nextWealthTax";

    @Nullable
    private Integer salesPercent;
    @Nullable
    private Integer nextSalesPercent;
    @Nullable
    private Integer wealthPercent;
    @Nullable
    private Integer nextWealthPercent;

    private TownTaxes() {}

    public static TownTaxes get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(TownTaxes::load, TownTaxes::new, KEY);
    }

    /** Des taxes neuves, détachées du monde (essais). */
    public static TownTaxes detached() {
        return new TownTaxes();
    }

    private static int bounded(int percent) {
        return Math.max(0, Math.min(percent, EconomyConfig.salesTaxMaxPercent()));
    }

    /** La taxe des étals en vigueur, en pour cent. */
    public int salesPercent() {
        return bounded(salesPercent != null ? salesPercent : EconomyConfig.salesTaxPercent());
    }

    /** La taxe décidée qui entrera à la prochaine clôture de minuit ; vide si rien n'attend. */
    public Optional<Integer> nextSalesPercent() {
        return Optional.ofNullable(nextSalesPercent).map(TownTaxes::bounded);
    }

    public void setNextSalesPercent(int percent) {
        nextSalesPercent = bounded(percent);
        setDirty();
    }

    private static int boundedWealth(int percent) {
        return Math.max(0, Math.min(percent, EconomyConfig.wealthTaxMaxPercent()));
    }

    /** L'impôt sur les coffres-forts et les pièces portées en vigueur, en pour cent par jour ; 0 tant que rien n'est fixé. */
    public int wealthPercent() {
        return wealthPercent != null ? boundedWealth(wealthPercent) : 0;
    }

    /** Le taux d'impôt qui entrera à la prochaine clôture de minuit ; vide si rien n'attend. */
    public Optional<Integer> nextWealthPercent() {
        return Optional.ofNullable(nextWealthPercent).map(TownTaxes::boundedWealth);
    }

    public void setNextWealthPercent(int percent) {
        nextWealthPercent = boundedWealth(percent);
        setDirty();
    }

    /** Fait entrer les taux du lendemain ; vrai si un taux en vigueur a changé. */
    public boolean applyNext() {
        boolean sales = applyNextSales();
        return applyNextWealth() || sales;
    }

    private boolean applyNextWealth() {
        if (nextWealthPercent == null) {
            return false;
        }
        int before = wealthPercent();
        wealthPercent = boundedWealth(nextWealthPercent);
        nextWealthPercent = null;
        setDirty();
        return wealthPercent != before;
    }

    private boolean applyNextSales() {
        if (nextSalesPercent == null) {
            return false;
        }
        int before = salesPercent();
        salesPercent = bounded(nextSalesPercent);
        nextSalesPercent = null;
        setDirty();
        return salesPercent != before;
    }

    /** Essais seulement : plus rien de fixé, le réglage de l'équipe vaut de nouveau. */
    public void resetForTests() {
        salesPercent = null;
        nextSalesPercent = null;
        wealthPercent = null;
        nextWealthPercent = null;
        setDirty();
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        if (salesPercent != null) {
            tag.putInt(SALES, salesPercent);
        }
        if (nextSalesPercent != null) {
            tag.putInt(NEXT_SALES, nextSalesPercent);
        }
        if (wealthPercent != null) {
            tag.putInt(WEALTH, wealthPercent);
        }
        if (nextWealthPercent != null) {
            tag.putInt(NEXT_WEALTH, nextWealthPercent);
        }
        return tag;
    }

    public static TownTaxes load(CompoundTag tag) {
        TownTaxes taxes = new TownTaxes();
        taxes.salesPercent = tag.contains(SALES) ? bounded(tag.getInt(SALES)) : null;
        taxes.nextSalesPercent = tag.contains(NEXT_SALES) ? bounded(tag.getInt(NEXT_SALES)) : null;
        taxes.wealthPercent = tag.contains(WEALTH) ? boundedWealth(tag.getInt(WEALTH)) : null;
        taxes.nextWealthPercent = tag.contains(NEXT_WEALTH) ? boundedWealth(tag.getInt(NEXT_WEALTH)) : null;
        return taxes;
    }
}
