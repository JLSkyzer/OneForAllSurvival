package dev.oneforallsurvival.casino.roulette;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class RouletteTableTest {

    private static final UUID ALICE = UUID.fromString("00000000-0000-0000-0000-00000000000a");
    private static final UUID BOB = UUID.fromString("00000000-0000-0000-0000-00000000000b");
    private static final long COUNTDOWN = 600L;
    private static final long RESULT = 120L;

    private static RouletteBet straight(int n) {
        return RouletteBet.straight(n).orElseThrow();
    }

    private static RouletteBet simple(RouletteBet.Kind kind) {
        return RouletteBet.simple(kind).orElseThrow();
    }

    private static long paid(RouletteTable.Round round, UUID player) {
        return round.shares().stream().filter(s -> s.player().equals(player)).mapToLong(RouletteTable.Share::paid).sum();
    }

    @Test
    void chaqueJoueurASaCouleurEtLeSecondNeRepoussePasLeDepart() {
        RouletteTable table = new RouletteTable(1, 100);
        table.place(ALICE, straight(17), 10, 1000, COUNTDOWN);
        table.place(BOB, straight(17), 5, 1400, 999);
        assertEquals(1000 + COUNTDOWN, table.deadline(), "le départ est fixé par la première mise");
        assertEquals(0, table.colorOf(ALICE));
        assertEquals(1, table.colorOf(BOB));
        table.clearAll(ALICE, 1450);
        assertEquals(-1, table.colorOf(ALICE));
        assertEquals(1, table.colorOf(BOB), "la couleur ne change pas tant qu'on mise");
        table.place(ALICE, straight(3), 1, 1500, COUNTDOWN);
        assertEquals(0, table.colorOf(ALICE), "la plus petite couleur libre");
        table.refundAll();
        assertEquals(-1, table.colorOf(BOB), "plus de mise, plus de couleur");
    }

    @Test
    void laPremiereMiseOuvreLeCompteAReboursEtLeLancerPaieLeBonMultiple() {
        RouletteTable table = new RouletteTable(1, 100);
        assertEquals(RouletteTable.Phase.IDLE, table.phase());
        assertEquals(RouletteTable.Placement.OK, table.place(ALICE, straight(17), 10, 1000, COUNTDOWN));
        assertEquals(RouletteTable.Phase.BETTING, table.phase());
        assertEquals(1000 + COUNTDOWN, table.deadline());
        assertFalse(table.drawDue(1000 + COUNTDOWN - 1));
        assertTrue(table.drawDue(1000 + COUNTDOWN));
        RouletteTable.Round round = table.close(17, 1000 + COUNTDOWN, RESULT);
        assertEquals(RouletteTable.Phase.RESULT, table.phase());
        assertEquals(10L, round.staked());
        assertEquals(10L * 36L, round.paid(), "35 contre 1 : la mise rendue en plus des 350");
    }

    @Test
    void chaqueTypeDeMisePaieSonMultiple() {
        Object[][] cases = {
                {straight(17), 17, 36L}, {RouletteBet.split(17, 20).orElseThrow(), 20, 18L},
                {RouletteBet.street(5).orElseThrow(), 17, 12L}, {RouletteBet.corner(14).orElseThrow(), 18, 9L},
                {RouletteBet.dozen(2).orElseThrow(), 13, 3L}, {RouletteBet.column(1).orElseThrow(), 34, 3L},
                {simple(RouletteBet.Kind.RED), 19, 2L}, {simple(RouletteBet.Kind.BLACK), 20, 2L},
                {simple(RouletteBet.Kind.EVEN), 2, 2L}, {simple(RouletteBet.Kind.ODD), 3, 2L},
                {simple(RouletteBet.Kind.LOW), 1, 2L}, {simple(RouletteBet.Kind.HIGH), 36, 2L}};
        for (Object[] c : cases) {
            RouletteTable table = new RouletteTable(1, 100);
            RouletteBet bet = (RouletteBet) c[0];
            table.place(ALICE, bet, 1, 0, COUNTDOWN);
            table.close((Integer) c[1], COUNTDOWN, RESULT);
            assertEquals((Long) c[2], paid(table.round(), ALICE), bet.toString());
        }
    }

    @Test
    void uneMisePerdanteNePaieRien() {
        RouletteTable table = new RouletteTable(1, 100);
        table.place(ALICE, straight(5), 10, 0, COUNTDOWN);
        table.place(ALICE, RouletteBet.dozen(3).orElseThrow(), 5, 0, COUNTDOWN);
        table.close(6, COUNTDOWN, RESULT);
        assertEquals(0L, paid(table.round(), ALICE));
        assertEquals(15L, table.round().staked());
    }

    @Test
    void leZeroFaitPerdreToutesLesMisesSimplesLesDouzainesEtLesColonnes() {
        RouletteTable table = new RouletteTable(1, 100);
        for (RouletteBet.Kind kind : RouletteLayout.SIMPLE) {
            table.place(ALICE, simple(kind), 3, 0, COUNTDOWN);
        }
        table.place(ALICE, RouletteBet.dozen(1).orElseThrow(), 3, 0, COUNTDOWN);
        table.place(ALICE, RouletteBet.column(2).orElseThrow(), 3, 0, COUNTDOWN);
        table.place(BOB, straight(0), 2, 0, COUNTDOWN);
        table.place(BOB, RouletteBet.split(0, 2).orElseThrow(), 2, 0, COUNTDOWN);
        table.close(0, COUNTDOWN, RESULT);
        assertEquals(0L, paid(table.round(), ALICE));
        assertEquals(2L * 36L + 2L * 18L, paid(table.round(), BOB), "le plein 0 et le cheval 0-2 paient");
    }

    @Test
    void plusieursJoueursEtPlusieursMisesSurLaMemeCaseS_additionnent() {
        RouletteTable table = new RouletteTable(1, 100);
        table.place(ALICE, straight(7), 5, 0, COUNTDOWN);
        table.place(ALICE, straight(7), 5, 10, COUNTDOWN);
        table.place(BOB, straight(7), 1, 20, COUNTDOWN);
        assertEquals(10L, table.betsOf(ALICE).get(straight(7)));
        assertEquals(2, table.playerCount());
        assertEquals(11L, table.stakedTotal());
        table.close(7, COUNTDOWN, RESULT);
        assertEquals(360L, paid(table.round(), ALICE));
        assertEquals(36L, paid(table.round(), BOB));
    }

    @Test
    void lesBornesRefusentLaMise() {
        RouletteTable table = new RouletteTable(5, 50);
        assertEquals(RouletteTable.Placement.BELOW_MIN, table.place(ALICE, straight(1), 4, 0, COUNTDOWN));
        assertEquals(RouletteTable.Phase.IDLE, table.phase(), "une mise refusée n'ouvre pas le compte à rebours");
        assertFalse(table.hasBets());
        assertEquals(RouletteTable.Placement.OK, table.place(ALICE, straight(1), 30, 0, COUNTDOWN));
        assertEquals(RouletteTable.Placement.ABOVE_MAX, table.place(ALICE, straight(1), 21, 0, COUNTDOWN));
        assertEquals(30L, table.betsOf(ALICE).get(straight(1)), "la mise refusée ne change rien");
        assertEquals(RouletteTable.Placement.OK, table.place(ALICE, straight(1), 20, 0, COUNTDOWN));
        assertEquals(RouletteTable.Placement.INVALID, table.place(ALICE, straight(2), 0, 0, COUNTDOWN));
        assertEquals(RouletteTable.Placement.INVALID, table.place(ALICE, null, 5, 0, COUNTDOWN));
    }

    @Test
    void lePlafondEstParCaseEtParJoueur() {
        RouletteTable table = new RouletteTable(1, 10);
        assertEquals(RouletteTable.Placement.OK, table.place(ALICE, straight(1), 10, 0, COUNTDOWN));
        assertEquals(RouletteTable.Placement.OK, table.place(ALICE, straight(2), 10, 0, COUNTDOWN));
        assertEquals(RouletteTable.Placement.OK, table.place(BOB, straight(1), 10, 0, COUNTDOWN));
        assertEquals(RouletteTable.Placement.ABOVE_MAX, table.place(BOB, straight(1), 1, 0, COUNTDOWN));
    }

    @Test
    void lesMisesSontFermeesApresLeCompteAReboursEtPendantLeResultat() {
        RouletteTable table = new RouletteTable(1, 100);
        table.place(ALICE, straight(1), 5, 0, COUNTDOWN);
        assertEquals(RouletteTable.Placement.CLOSED, table.place(BOB, straight(2), 5, COUNTDOWN, COUNTDOWN));
        assertEquals(0L, table.clearAll(ALICE, COUNTDOWN), "plus de retrait une fois fermé");
        table.close(9, COUNTDOWN, RESULT);
        assertEquals(RouletteTable.Placement.CLOSED, table.place(BOB, straight(2), 5, COUNTDOWN + 1, COUNTDOWN));
        assertEquals(0L, table.clear(ALICE, straight(1), COUNTDOWN + 1));
        assertEquals(5L, table.stakedBy(ALICE));
    }

    @Test
    void retirerSaMiseRendLesUnitesEtAnnuleLeCompteAReboursSiPlusRien() {
        RouletteTable table = new RouletteTable(1, 100);
        table.place(ALICE, straight(1), 5, 0, COUNTDOWN);
        table.place(ALICE, straight(2), 7, 0, COUNTDOWN);
        table.place(BOB, straight(2), 3, 0, COUNTDOWN);
        assertEquals(5L, table.clear(ALICE, straight(1), 100));
        assertEquals(0L, table.clear(ALICE, straight(1), 100), "rien à retirer deux fois");
        assertEquals(RouletteTable.Phase.BETTING, table.phase());
        assertEquals(7L, table.clearAll(ALICE, 100));
        assertEquals(RouletteTable.Phase.BETTING, table.phase(), "Bob a toujours une mise");
        assertEquals(3L, table.clearAll(BOB, 100));
        assertEquals(RouletteTable.Phase.IDLE, table.phase());
        assertEquals(RouletteTable.Placement.OK, table.place(BOB, straight(4), 2, 5000, COUNTDOWN));
        assertEquals(5000 + COUNTDOWN, table.deadline(), "un nouveau compte à rebours repart de la nouvelle mise");
    }

    @Test
    void payerRemetLaTableAuReposEtGardeLHistorique() {
        RouletteTable table = new RouletteTable(1, 100);
        for (int i = 0; i < RouletteTable.HISTORY + 3; i++) {
            long now = i * 10_000L;
            table.place(ALICE, straight(1), 1, now, COUNTDOWN);
            table.close(i % 37, now + COUNTDOWN, RESULT);
            assertFalse(table.settleDue(now + COUNTDOWN + RESULT - 1));
            assertTrue(table.settleDue(now + COUNTDOWN + RESULT));
            RouletteTable.Round round = table.settle();
            assertEquals(i % 37, round.number());
            assertEquals(RouletteTable.Phase.IDLE, table.phase());
            assertFalse(table.hasBets());
        }
        assertEquals(RouletteTable.HISTORY, table.history().size());
        assertEquals((RouletteTable.HISTORY + 2) % 37, table.history().get(0), "le plus récent d'abord");
        assertThrows(IllegalStateException.class, table::settle);
        assertThrows(IllegalStateException.class, () -> table.close(3, 0, 0));
    }

    @Test
    void unNumeroHorsDeLaRoueEstRefuse() {
        RouletteTable table = new RouletteTable(1, 100);
        table.place(ALICE, straight(1), 1, 0, COUNTDOWN);
        assertThrows(IllegalArgumentException.class, () -> table.close(37, COUNTDOWN, RESULT));
        assertThrows(IllegalArgumentException.class, () -> table.close(-1, COUNTDOWN, RESULT));
    }

    @Test
    void refundAllRendToutCeQuiAEteMise() {
        RouletteTable table = new RouletteTable(1, 100);
        table.place(ALICE, straight(1), 5, 0, COUNTDOWN);
        table.place(ALICE, straight(2), 6, 0, COUNTDOWN);
        table.place(BOB, straight(2), 3, 0, COUNTDOWN);
        Map<UUID, Long> back = table.refundAll();
        assertEquals(11L, back.get(ALICE));
        assertEquals(3L, back.get(BOB));
        assertEquals(RouletteTable.Phase.IDLE, table.phase());
        assertFalse(table.hasBets());
    }

    @Test
    void laReprisePendantLeResultatRepayeLesMemesGains() {
        RouletteTable table = new RouletteTable(1, 100);
        table.place(ALICE, straight(4), 2, 0, COUNTDOWN);
        table.close(4, COUNTDOWN, RESULT);
        RouletteTable reloaded = new RouletteTable(1, 100);
        reloaded.restore(table.phase(), table.deadline(), table.winning(), table.history(),
                Map.of(ALICE, new java.util.LinkedHashMap<>(table.betsOf(ALICE))));
        assertEquals(RouletteTable.Phase.RESULT, reloaded.phase());
        assertEquals(72L, paid(reloaded.settle(), ALICE));
    }

    @Test
    void lesGainsSommesNeCreentPasDeJetonsDeTrop() {
        RouletteTable table = new RouletteTable(1, 1000);
        long staked = 0;
        for (int n = 0; n <= 36; n++) {
            table.place(ALICE, straight(n), 1, 0, COUNTDOWN);
            staked++;
        }
        for (int winning = 0; winning <= 36; winning++) {
            RouletteTable copy = new RouletteTable(1, 1000);
            copy.restore(RouletteTable.Phase.BETTING, 0, -1, List.of(), Map.of(ALICE,
                    new java.util.LinkedHashMap<>(table.betsOf(ALICE))));
            RouletteTable.Round round = copy.close(winning, 0, 0);
            assertEquals(staked, round.staked());
            assertEquals(36L, round.paid(), "un plein sur chaque numéro : exactement un gagnant, 36 jetons rendus");
        }
    }
}
