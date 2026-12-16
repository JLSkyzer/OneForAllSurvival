package dev.oneforallsurvival.casino;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.oneforallsurvival.economy.Coin;
import java.util.EnumMap;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;

class CasinoAccountsTest {

    private static final UUID ALICE = UUID.fromString("00000000-0000-0000-0000-00000000000a");
    private static final UUID BOB = UUID.fromString("00000000-0000-0000-0000-00000000000b");

    private static CasinoAccounts withCasino(String name) {
        CasinoAccounts accounts = new CasinoAccounts();
        assertEquals(CasinoAccounts.Created.OK, accounts.create(name));
        return accounts;
    }

    @Test
    void lesNomsValables() {
        assertTrue(CasinoAccounts.validName("Lucky"));
        assertTrue(CasinoAccounts.validName("Le Grand Casino"));
        assertFalse(CasinoAccounts.validName("ab"));
        assertFalse(CasinoAccounts.validName("a".repeat(25)));
        assertFalse(CasinoAccounts.validName(" Lucky"));
        assertFalse(CasinoAccounts.validName("Lucky "));
        assertFalse(CasinoAccounts.validName("Lu§cky"));
        assertFalse(CasinoAccounts.validName("Lu\ncky"));
        assertFalse(CasinoAccounts.validName(null));
    }

    @Test
    void unNomDejaPrisEstRefuseSansEgardALaCasse() {
        CasinoAccounts accounts = withCasino("Lucky");
        assertEquals(CasinoAccounts.Created.EXISTS, accounts.create("LUCKY"));
        assertEquals(CasinoAccounts.Created.BAD_NAME, accounts.create("x"));
        assertEquals("Lucky", accounts.displayName("lucky").orElseThrow());
    }

    @Test
    void lesPiecesDuCoffreEtLePlafond() {
        CasinoAccounts accounts = withCasino("Lucky");
        accounts.add("Lucky", Coin.SILVER, 7);
        assertEquals(7L, accounts.count("Lucky", Coin.SILVER));
        assertTrue(accounts.remove("Lucky", Coin.SILVER, 3));
        assertFalse(accounts.remove("Lucky", Coin.SILVER, 5), "plus que quatre : rien n'est retiré");
        assertEquals(4L, accounts.count("Lucky", Coin.SILVER));
        assertThrows(IllegalArgumentException.class, () -> accounts.add("Lucky", Coin.SILVER, accounts.room("Lucky", Coin.SILVER) + 1));
        assertThrows(IllegalArgumentException.class, () -> accounts.count("Inconnu", Coin.SILVER));
    }

    @Test
    void leCoffrePayeExactementEnCassantDesPieces() {
        CasinoAccounts accounts = withCasino("Lucky");
        accounts.add("Lucky", Coin.GOLD, 1); // 100 cuivres
        long before = accounts.total("Lucky");
        assertTrue(accounts.payValue("Lucky", 30L));
        assertEquals(before - 30L, accounts.total("Lucky"), "le coffre perd exactement la somme payée");
        assertFalse(accounts.payValue("Lucky", before), "il ne reste pas assez : rien ne bouge");
        assertEquals(before - 30L, accounts.total("Lucky"));
    }

    @Test
    void leDepotRefuseUnPlafondDepasseSansRienEcrire() {
        CasinoAccounts accounts = withCasino("Lucky");
        EnumMap<Coin, Long> pay = new EnumMap<>(Coin.class);
        pay.put(Coin.COPPER, 5L);
        pay.put(Coin.SILVER, accounts.room("Lucky", Coin.SILVER) + 1);
        assertFalse(accounts.deposit("Lucky", pay));
        assertEquals(0L, accounts.count("Lucky", Coin.COPPER), "rien d'écrit");
    }

    @Test
    void leStatutEstExclusifEtParCasino() {
        CasinoAccounts accounts = withCasino("Lucky");
        accounts.create("Zeus");
        assertTrue(accounts.addManager(ALICE, "Lucky") instanceof CasinoAccounts.AddManager.Ok);
        assertTrue(accounts.addManager(ALICE, "Lucky") instanceof CasinoAccounts.AddManager.Already);
        assertTrue(accounts.addManager(ALICE, "Zeus") instanceof CasinoAccounts.AddManager.Elsewhere);
        assertTrue(accounts.addManager(BOB, "Absent") instanceof CasinoAccounts.AddManager.NoCasino);
        assertEquals("Lucky", accounts.casinoOf(ALICE).orElseThrow());
        assertTrue(accounts.isManager("Lucky", ALICE));
        assertFalse(accounts.isManager("Zeus", ALICE));
        assertTrue(accounts.removeManager(ALICE, "Lucky"));
        assertFalse(accounts.removeManager(ALICE, "Lucky"));
        assertTrue(accounts.casinoOf(ALICE).isEmpty());
    }

    @Test
    void lesJetonsEnCirculation() {
        CasinoAccounts accounts = withCasino("Lucky");
        accounts.recordSale("Lucky", 100);
        accounts.recordRedeem("Lucky", 30);
        assertEquals(70L, accounts.circulationUnits("Lucky"));
        assertEquals(700L, accounts.circulationValue("Lucky"));
        accounts.recordRound("Lucky", 20, 40);
        assertEquals(90L, accounts.circulationUnits("Lucky"));
        assertEquals(1L, accounts.rounds("Lucky"));
        accounts.recordRedeem("Lucky", 500);
        assertEquals(0L, accounts.circulationValue("Lucky"), "jamais négative");
    }

    @Test
    void lesAvisDesAbsentsSontGardesPuisRendusUneFois() {
        CasinoAccounts accounts = withCasino("Lucky");
        for (int i = 0; i < CasinoAccounts.MAX_NOTICES + 5; i++) {
            accounts.addNotice(ALICE, "{\"text\":\"" + i + "\"}");
        }
        assertEquals(CasinoAccounts.MAX_NOTICES, accounts.pendingNotices(ALICE));
        assertEquals(CasinoAccounts.MAX_NOTICES, accounts.takeNotices(ALICE).size());
        assertTrue(accounts.takeNotices(ALICE).isEmpty());
    }

    @Test
    void sauvegardeEtChargementRetrouventTout() {
        CasinoAccounts accounts = withCasino("Le Grand Casino");
        accounts.add("Le Grand Casino", Coin.GOLD, 3);
        accounts.addManager(ALICE, "Le Grand Casino");
        accounts.recordSale("Le Grand Casino", 40);
        accounts.recordRound("Le Grand Casino", 4, 6);
        accounts.note("Le Grand Casino", new CasinoLedger.Line(9L, ALICE, "Alice", CasinoLedger.Kind.SALE, 400L, "40"));
        accounts.alert("Le Grand Casino").onShortage(1L, 250L);
        accounts.addNotice(BOB, "{\"text\":\"x\"}");
        CasinoAccounts back = CasinoAccounts.load(accounts.save(new CompoundTag()));
        String n = "Le Grand Casino";
        assertEquals(3L, back.count(n, Coin.GOLD));
        assertTrue(back.isManager(n, ALICE));
        assertEquals(40L, back.sold(n));
        assertEquals(6L, back.paid(n));
        assertEquals(1, back.ledger(n).size());
        assertTrue(back.alert(n).isShort());
        assertEquals(250L, back.alert(n).refusedNeed());
        assertEquals(1, back.pendingNotices(BOB));
    }
}
