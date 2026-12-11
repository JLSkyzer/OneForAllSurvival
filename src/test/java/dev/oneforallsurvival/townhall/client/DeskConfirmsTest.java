package dev.oneforallsurvival.townhall.client;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.oneforallsurvival.townhall.desk.DeskAction;
import org.junit.jupiter.api.Test;

class DeskConfirmsTest {

    @Test
    void changerDeResponsableSeConfirmeToujours() {
        assertTrue(DeskConfirms.needed(DeskAction.SUPPLIER_OWNER, 0L, 0L));
        assertTrue(DeskConfirms.needed(DeskAction.OPERATOR_OWNER, 0L, 0L));
    }

    @Test
    void baisserUnPlafondSeConfirmePasLeMonter() {
        for (DeskAction cap : new DeskAction[] {DeskAction.POWER_CAP, DeskAction.PHONE_CAP}) {
            assertTrue(DeskConfirms.needed(cap, 10L, 9L), cap + " baisse");
            assertFalse(DeskConfirms.needed(cap, 10L, 10L), cap + " égal");
            assertFalse(DeskConfirms.needed(cap, 10L, 11L), cap + " hausse");
        }
    }

    @Test
    void monterUnTauxSeConfirmePasLeBaisser() {
        for (DeskAction tax : new DeskAction[] {DeskAction.SALES_TAX, DeskAction.POWER_TAX, DeskAction.PHONE_TAX,
                DeskAction.WEALTH_TAX}) {
            assertTrue(DeskConfirms.needed(tax, 4L, 5L), tax + " hausse");
            assertFalse(DeskConfirms.needed(tax, 4L, 4L), tax + " égal");
            assertFalse(DeskConfirms.needed(tax, 4L, 0L), tax + " baisse");
        }
    }

    @Test
    void unPrixOuUneAmendeNeSeConfirmePas() {
        assertFalse(DeskConfirms.needed(DeskAction.FINE, 500L, 900L));
        assertFalse(DeskConfirms.needed(DeskAction.SUPPLIER_PRICE, 5L, 1L));
    }
}
