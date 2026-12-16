package dev.oneforallsurvival.casino;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;
import org.junit.jupiter.api.Test;

class CasinoLedgerTest {

    private static CasinoLedger.Line line(long t, CasinoLedger.Kind kind, long amount) {
        return new CasinoLedger.Line(t, UUID.nameUUIDFromBytes(new byte[] {1}), "Robin", kind, amount, "d");
    }

    @Test
    void lesPlusRecentesLignesViennentEnPremier() {
        CasinoLedger ledger = new CasinoLedger();
        for (int i = 0; i < 25; i++) {
            ledger.add(line(i, CasinoLedger.Kind.SALE, i), 100);
        }
        assertEquals(3, ledger.pageCount());
        assertEquals(24L, ledger.page(0).get(0).epochMillis());
        assertEquals(10, ledger.page(0).size());
        assertEquals(5, ledger.page(2).size());
        assertTrue(ledger.page(3).isEmpty());
        assertTrue(ledger.page(-1).isEmpty());
    }

    @Test
    void unVaEtVientDeJetonsNEfface_PasLesTracesDeGestion() {
        CasinoLedger ledger = new CasinoLedger();
        ledger.add(line(0, CasinoLedger.Kind.WITHDRAW, 500), 5);
        ledger.add(line(1, CasinoLedger.Kind.STATUS_ADDED, 0), 5);
        for (int i = 2; i < 40; i++) {
            ledger.add(line(i, CasinoLedger.Kind.SALE, i), 5);
        }
        assertEquals(5, ledger.size());
        assertEquals(2, ledger.latest(CasinoLedger.Kind.WITHDRAW, 10).size() + ledger.latest(CasinoLedger.Kind.STATUS_ADDED, 10).size());
        assertEquals(3, ledger.latest(CasinoLedger.Kind.SALE, 10).size());
    }

    @Test
    void lePlafondEffaceLesPlusAnciennes() {
        CasinoLedger ledger = new CasinoLedger();
        for (int i = 0; i < 12; i++) {
            ledger.add(line(i, CasinoLedger.Kind.SALE, i), 5);
        }
        assertEquals(5, ledger.size());
        assertEquals(7L, ledger.page(0).get(4).epochMillis());
    }

    @Test
    void sauvegardeEtChargementGardentTout() {
        CasinoLedger ledger = new CasinoLedger();
        ledger.add(line(1, CasinoLedger.Kind.BUYBACK, 120), 10);
        ledger.add(new CasinoLedger.Line(2, null, "", CasinoLedger.Kind.ALERT, 5, "Casino X"), 10);
        CasinoLedger back = CasinoLedger.load(ledger.save());
        assertEquals(2, back.size());
        assertNull(back.page(0).get(0).actor());
        assertEquals(CasinoLedger.Kind.ALERT, back.page(0).get(0).kind());
        assertEquals(120L, back.page(0).get(1).amount());
    }

    @Test
    void lesDerniersDUnGenre() {
        CasinoLedger ledger = new CasinoLedger();
        ledger.add(line(1, CasinoLedger.Kind.SALE, 1), 10);
        ledger.add(line(2, CasinoLedger.Kind.BUYBACK, 2), 10);
        ledger.add(line(3, CasinoLedger.Kind.SALE, 3), 10);
        assertEquals(3L, ledger.latest(CasinoLedger.Kind.SALE, 1).get(0).epochMillis());
        assertEquals(2, ledger.latest(CasinoLedger.Kind.SALE, 5).size());
    }
}
