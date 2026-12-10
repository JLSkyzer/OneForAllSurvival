package dev.oneforallsurvival.townhall;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.oneforallsurvival.economy.EconomyConfig;
import java.util.Optional;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;

/** La taxe sur les ventes du maire : valeur de départ, entrée au lendemain, bornes à la relecture. */
class TownTaxesTest {

    @Test
    void laConfigVautTantQueRienNEstFixe() {
        TownTaxes taxes = TownTaxes.detached();
        assertEquals(EconomyConfig.salesTaxPercent(), taxes.salesPercent());
        assertEquals(Optional.empty(), taxes.nextSalesPercent());
        assertFalse(taxes.applyNext(), "rien n'attend");
    }

    @Test
    void leLendemainEntreALaCloture() {
        TownTaxes taxes = TownTaxes.detached();
        taxes.setNextSalesPercent(5);
        assertEquals(0, taxes.salesPercent(), "rien ne change le jour même");
        assertEquals(Optional.of(5), taxes.nextSalesPercent());
        assertTrue(taxes.applyNext());
        assertEquals(5, taxes.salesPercent());
        assertEquals(Optional.empty(), taxes.nextSalesPercent());
        assertFalse(taxes.applyNext(), "une seule fois");
        assertEquals(5, taxes.salesPercent());
    }

    @Test
    void laTaxeEstBornee() {
        TownTaxes taxes = TownTaxes.detached();
        taxes.setNextSalesPercent(99);
        assertEquals(Optional.of(EconomyConfig.salesTaxMaxPercent()), taxes.nextSalesPercent());
        taxes.setNextSalesPercent(-3);
        assertEquals(Optional.of(0), taxes.nextSalesPercent());
    }

    @Test
    void seRelitDuDisque() {
        TownTaxes taxes = TownTaxes.detached();
        taxes.setNextSalesPercent(7);
        taxes.applyNext();
        taxes.setNextSalesPercent(3);
        CompoundTag tag = taxes.save(new CompoundTag());
        TownTaxes relu = TownTaxes.load(tag);
        assertEquals(7, relu.salesPercent());
        assertEquals(Optional.of(3), relu.nextSalesPercent());

        tag.putInt("salesTax", 500);
        tag.putInt("nextSalesTax", 500);
        TownTaxes trop = TownTaxes.load(tag);
        assertEquals(20, trop.salesPercent());
        assertEquals(Optional.of(20), trop.nextSalesPercent());

        assertEquals(Optional.empty(), TownTaxes.load(new CompoundTag()).nextSalesPercent());
    }
}
