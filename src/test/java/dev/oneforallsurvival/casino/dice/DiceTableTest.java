package dev.oneforallsurvival.casino.dice;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.oneforallsurvival.casino.dice.DiceTable.Phase;
import dev.oneforallsurvival.casino.dice.DiceTable.Placement;
import dev.oneforallsurvival.casino.dice.DiceTable.Release;
import dev.oneforallsurvival.casino.dice.DiceTable.Round;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.IntSupplier;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;

/** La machine à états du duel : offre, mise égalée, lancers, égalité, abandon, délais, paiement et sauvegarde. */
class DiceTableTest {

    static final UUID P1 = new UUID(0, 1);
    static final UUID P2 = new UUID(0, 2);
    static final UUID P3 = new UUID(0, 3);
    /** offre 120 s, lancer 60 s, égalité 3 s, résultat 5 s. */
    static final DiceTable.Timing T = new DiceTable.Timing(2400, 1200, 60, 100);

    static DiceTable table() {
        return new DiceTable(1, 100, 5);
    }

    /** Une suite de faces imposée. */
    static IntSupplier faces(int... values) {
        Deque<Integer> queue = new ArrayDeque<>();
        for (int v : values) {
            queue.add(v);
        }
        return queue::removeFirst;
    }

    /** P1 défie de 20, P2 accepte : le duel est lancé à l'heure 0. */
    static DiceTable accepted() {
        DiceTable table = table();
        assertEquals(Placement.OK, table.place(P1, 20, 0, T));
        assertEquals(Phase.OFFER, table.phase());
        assertEquals(Placement.OK, table.place(P2, 20, 10, T));
        assertEquals(Phase.ROLLING, table.phase());
        return table;
    }

    @Test
    void firstStakeOpensAnOffer() {
        DiceTable table = table();
        assertEquals(Phase.IDLE, table.phase());
        assertEquals(Placement.OK, table.place(P1, 10, 100, T));
        assertEquals(Phase.OFFER, table.phase());
        assertEquals(10L, table.offered());
        assertEquals(100 + T.offer(), table.deadline());
        assertEquals(0, table.seatOf(P1));
    }

    @Test
    void firstStakeMustBeWithinBounds() {
        DiceTable table = new DiceTable(5, 50, 5);
        assertEquals(Placement.BELOW_MIN, table.place(P1, 4, 0, T));
        assertEquals(Placement.ABOVE_MAX, table.place(P1, 51, 0, T));
        assertEquals(Placement.INVALID, table.place(P1, 0, 0, T));
        assertEquals(Phase.IDLE, table.phase());
        assertEquals(Placement.OK, table.place(P1, 5, 0, T));
        assertEquals(Placement.OK, table.place(P1, 45, 0, T), "le défi se complète jusqu'au maximum");
        assertEquals(Placement.ABOVE_MAX, table.place(P1, 1, 0, T));
    }

    @Test
    void challengerCanClearAndRetractTheOfferBeforeAcceptance() {
        DiceTable table = table();
        table.place(P1, 10, 0, T);
        assertEquals(Release.OK, table.releasable(P1, 5));
        assertEquals(10L, table.clear(P1, 5));
        assertEquals(Phase.IDLE, table.phase());
        assertFalse(table.hasBets());
    }

    @Test
    void acceptorMustMatchTheExactStake() {
        DiceTable table = table();
        table.place(P1, 20, 0, T);
        assertEquals(Placement.OVER_STAKE, table.place(P2, 21, 1, T), "plus que le défi est refusé");
        assertEquals(Placement.OK, table.place(P2, 5, 1, T));
        assertEquals(Phase.OFFER, table.phase(), "5 sur 20 : le duel n'est pas encore accepté");
        assertEquals(Placement.OVER_STAKE, table.place(P2, 16, 2, T), "5 + 16 dépasse 20");
        assertEquals(Placement.OK, table.place(P2, 15, 2, T));
        assertEquals(Phase.ROLLING, table.phase());
        assertEquals(20L, table.seat(1).stake());
        assertEquals(40L, table.pot());
    }

    @Test
    void thirdPlayerIsRefusedAndStakeIsLockedOnceTheSecondPlaysIn() {
        DiceTable table = table();
        table.place(P1, 20, 0, T);
        table.place(P2, 5, 1, T);
        assertEquals(Placement.FULL, table.place(P3, 5, 2, T));
        assertEquals(Placement.LOCKED, table.place(P1, 5, 2, T), "le défi ne bouge plus");
        assertEquals(Release.LOCKED, table.releasable(P1, 2));
        assertEquals(0L, table.clear(P1, 2));
        assertEquals(Release.OK, table.releasable(P2, 2), "le second peut encore reprendre ses jetons");
        assertEquals(5L, table.clear(P2, 2));
        assertEquals(Placement.OK, table.place(P3, 20, 3, T), "la place libérée peut être prise par un autre");
        assertEquals(Phase.ROLLING, table.phase());
        assertEquals(P3, table.seat(1).player());
    }

    @Test
    void bettingClosesWhenTheDuelStartsAndWhenTheOfferExpires() {
        DiceTable table = accepted();
        assertEquals(Placement.CLOSED, table.place(P3, 5, 20, T));
        assertEquals(Release.CLOSED, table.releasable(P1, 20));
        DiceTable stale = table();
        stale.place(P1, 10, 0, T);
        assertEquals(Placement.CLOSED, stale.check(P2, 10, T.offer()));
    }

    @Test
    void offerExpiresAndIsRefunded() {
        DiceTable table = table();
        table.place(P1, 10, 0, T);
        assertNull(table.advance(T.offer() - 1, T));
        Round round = table.advance(T.offer(), T);
        assertNotNull(round);
        assertTrue(round.refund());
        assertEquals(10L, round.paid());
        assertEquals(round.staked(), round.paid());
        assertEquals(Phase.IDLE, table.phase());
    }

    @Test
    void higherTotalWinsThePotMinusCommission() {
        DiceTable table = accepted();
        assertTrue(table.throwDice(P1, 20, T, faces(6, 5)));
        assertEquals(Phase.ROLLING, table.phase(), "le second n'a pas lancé");
        assertEquals(11, table.seat(0).total());
        assertTrue(table.throwDice(P2, 30, T, faces(2, 3)));
        assertEquals(Phase.RESULT, table.phase());
        assertEquals(0, table.winner());
        assertFalse(table.forfeited());
        assertFalse(table.settleDue(30 + T.result() - 1));
        assertTrue(table.settleDue(30 + T.result()));
        Round round = table.settle();
        assertFalse(round.refund());
        assertEquals(40L, round.staked());
        assertEquals(2L, round.commission(), "5 % de 40");
        assertEquals(38L, round.paid());
        assertEquals(38L, round.shares().get(0).paid());
        assertEquals(0L, round.shares().get(1).paid());
        assertEquals(0, round.winner());
        assertEquals(round.staked(), round.paid() + round.commission(), "aucune pièce créée ni perdue");
        assertEquals(Phase.IDLE, table.phase());
        assertFalse(table.hasBets());
    }

    @Test
    void secondPlayerCanWin() {
        DiceTable table = accepted();
        table.throwDice(P2, 20, T, faces(6, 6));
        table.throwDice(P1, 21, T, faces(1, 1));
        assertEquals(1, table.winner());
        Round round = table.settle();
        assertEquals(1, round.winner());
        assertEquals(38L, round.shares().get(1).paid());
        assertEquals(0L, round.shares().get(0).paid());
    }

    @Test
    void tieRerollsWithoutPayingAnything() {
        DiceTable table = accepted();
        table.throwDice(P1, 20, T, faces(3, 4));
        table.throwDice(P2, 21, T, faces(6, 1));
        assertEquals(Phase.TIE, table.phase());
        assertEquals(40L, table.pot(), "rien n'est payé");
        assertNull(table.settle());
        assertFalse(table.due(21 + T.tie() - 1));
        assertTrue(table.due(21 + T.tie()));
        assertNull(table.advance(21 + T.tie(), T));
        assertEquals(Phase.ROLLING, table.phase());
        assertEquals(1, table.ties());
        assertFalse(table.seat(0).thrown());
        assertFalse(table.seat(1).thrown());
        assertEquals(21 + T.tie() + T.roll(), table.deadline(), "un nouveau délai de lancer complet");
        long now = 100;
        table.throwDice(P1, now, T, faces(2, 2));
        table.throwDice(P2, now, T, faces(5, 5));
        assertEquals(Phase.RESULT, table.phase());
        assertEquals(1, table.winner());
        Round round = table.settle();
        assertEquals(1, round.ties());
        assertEquals(38L, round.paid());
    }

    @Test
    void tiesCanRepeat() {
        DiceTable table = accepted();
        long now = 10;
        for (int i = 0; i < 3; i++) {
            table.throwDice(P1, now, T, faces(4, 3));
            table.throwDice(P2, now, T, faces(2, 5));
            assertEquals(Phase.TIE, table.phase());
            now += T.tie();
            table.advance(now, T);
        }
        assertEquals(3, table.ties());
        assertEquals(40L, table.pot());
    }

    @Test
    void aPlayerCannotThrowTwiceNorBeforeNorAfter() {
        DiceTable table = table();
        assertFalse(table.throwDice(P1, 0, T, faces(1, 1)), "personne à la table");
        table.place(P1, 20, 0, T);
        assertFalse(table.throwDice(P1, 1, T, faces(1, 1)), "offre pas encore acceptée");
        table.place(P2, 20, 2, T);
        assertTrue(table.throwDice(P1, 3, T, faces(1, 2)));
        assertFalse(table.throwDice(P1, 4, T, faces(6, 6)), "un seul lancer par tour");
        assertEquals(3, table.seat(0).total());
        assertFalse(table.throwDice(P3, 4, T, faces(6, 6)), "un tiers ne lance pas");
        assertFalse(table.throwDice(P2, 2 + T.roll(), T, faces(1, 1)), "après le délai");
    }

    @Test
    void invalidFaceIsRefusedByTheTable() {
        DiceTable table = accepted();
        assertThrows(IllegalStateException.class, () -> table.throwDice(P1, 20, T, faces(7, 1)));
    }

    @Test
    void nobodyThrowingRefundsBothStakes() {
        DiceTable table = accepted();
        assertNull(table.advance(table.deadline() - 1, T));
        Round round = table.advance(table.deadline(), T);
        assertNotNull(round);
        assertTrue(round.refund());
        assertEquals(40L, round.paid());
        assertEquals(20L, round.shares().get(0).paid());
        assertEquals(20L, round.shares().get(1).paid());
        assertEquals(Phase.IDLE, table.phase());
    }

    @Test
    void thePlayerWhoDidNotThrowForfeitsAtTheTimeout() {
        DiceTable table = accepted();
        table.throwDice(P2, 50, T, faces(1, 1));
        assertNull(table.advance(table.deadline(), T));
        assertEquals(Phase.RESULT, table.phase());
        assertTrue(table.forfeited());
        assertEquals(1, table.winner());
        Round round = table.settle();
        assertTrue(round.forfeit());
        assertEquals(1, round.winner());
        assertEquals(2L, round.commission(), "la commission s'applique aussi à un abandon");
        assertEquals(38L, round.shares().get(1).paid());
        assertEquals(0L, round.shares().get(0).paid());
    }

    @Test
    void aTimeoutAfterATieRoundForfeitsTheSlowPlayer() {
        DiceTable table = accepted();
        table.throwDice(P1, 20, T, faces(3, 3));
        table.throwDice(P2, 20, T, faces(2, 4));
        table.advance(20 + T.tie(), T);
        table.throwDice(P1, 200, T, faces(1, 2));
        table.advance(table.deadline(), T);
        assertEquals(Phase.RESULT, table.phase());
        assertEquals(0, table.winner());
        assertTrue(table.forfeited());
    }

    @Test
    void disconnectedPlayerForfeitsAtOnce() {
        DiceTable table = accepted();
        assertNull(table.abandon(Set.of(P1, P2), 30, T));
        assertNull(table.abandon(Set.of(P1), 30, T));
        assertEquals(Phase.RESULT, table.phase());
        assertEquals(0, table.winner());
        assertTrue(table.forfeited());
    }

    @Test
    void disconnectedAfterThrowingDoesNotForfeit() {
        DiceTable table = accepted();
        table.throwDice(P2, 30, T, faces(6, 6));
        assertNull(table.abandon(Set.of(P1), 31, T));
        assertEquals(Phase.ROLLING, table.phase(), "P2 a lancé : son départ ne lui coûte rien, P1 peut lancer");
        table.throwDice(P1, 32, T, faces(1, 1));
        assertEquals(1, table.winner());
    }

    @Test
    void bothGoneWithoutThrowingRefunds() {
        DiceTable table = accepted();
        Round round = table.abandon(Set.of(), 30, T);
        assertNotNull(round);
        assertTrue(round.refund());
        assertEquals(40L, round.paid());
    }

    @Test
    void anOfferWhoseChallengerLeftIsRefunded() {
        DiceTable table = table();
        table.place(P1, 12, 0, T);
        assertNull(table.abandon(Set.of(P1), 5, T));
        Round round = table.abandon(Set.of(), 5, T);
        assertNotNull(round);
        assertTrue(round.refund());
        assertEquals(12L, round.paid());
    }

    @Test
    void refundAllGivesBackEveryStake() {
        DiceTable table = accepted();
        Map<UUID, Long> back = table.refundAll();
        assertEquals(20L, back.get(P1));
        assertEquals(20L, back.get(P2));
        assertEquals(Phase.IDLE, table.phase());
        assertFalse(table.hasBets());
    }

    @Test
    void commissionIsFixedWhenTheOfferOpens() {
        DiceTable table = table();
        table.place(P1, 100, 0, T);
        table.setPercent(20);
        assertEquals(5, table.lockedPercent(), "un changement en cours d'offre n'atteint pas le duel annoncé");
        table.place(P2, 100, 1, T);
        table.throwDice(P1, 2, T, faces(6, 6));
        table.throwDice(P2, 2, T, faces(1, 1));
        Round round = table.settle();
        assertEquals(5, round.percent());
        assertEquals(10L, round.commission());
        assertEquals(190L, round.paid());
        assertEquals(20, table.percent());
        table.place(P1, 100, 5, T);
        assertEquals(20, table.lockedPercent(), "le duel suivant prend la nouvelle commission");
    }

    @Test
    void zeroCommissionPaysTheWholePot() {
        DiceTable table = new DiceTable(1, 100, 0);
        table.place(P1, 10, 0, T);
        table.place(P2, 10, 0, T);
        table.throwDice(P1, 1, T, faces(5, 5));
        table.throwDice(P2, 1, T, faces(1, 2));
        Round round = table.settle();
        assertEquals(0L, round.commission());
        assertEquals(20L, round.paid());
    }

    @Test
    void settleDoesNothingOutsideTheResult() {
        DiceTable table = accepted();
        assertNull(table.settle());
        assertEquals(Phase.ROLLING, table.phase());
    }

    @Test
    void tagRoundTripKeepsADuelInProgress() {
        DiceTable table = accepted();
        table.throwDice(P1, 30, T, faces(4, 6));
        CompoundTag tag = table.toTag();
        DiceTable back = DiceTable.fromTag(tag);
        assertEquals(Phase.ROLLING, back.phase());
        assertEquals(40L, back.pot());
        assertEquals(table.deadline(), back.deadline());
        assertTrue(back.seat(0).thrown());
        assertEquals(10, back.seat(0).total());
        assertEquals(30L, back.seat(0).thrownAt());
        assertFalse(back.seat(1).thrown());
        assertEquals(P1, back.seat(0).player());
        assertEquals(5, back.percent());
        assertEquals(1L, back.min());
        assertEquals(100L, back.max());
        back.throwDice(P2, 40, T, faces(1, 2));
        assertEquals(0, back.winner());
    }

    @Test
    void tagRoundTripKeepsAResultAndAPendingOffer() {
        DiceTable table = accepted();
        table.throwDice(P1, 30, T, faces(6, 6));
        table.throwDice(P2, 31, T, faces(1, 1));
        DiceTable back = DiceTable.fromTag(table.toTag());
        assertEquals(Phase.RESULT, back.phase());
        assertEquals(0, back.winner());
        assertEquals(38L, back.settle().paid());
        DiceTable offer = table();
        offer.place(P1, 7, 3, T);
        DiceTable offerBack = DiceTable.fromTag(offer.toTag());
        assertEquals(Phase.OFFER, offerBack.phase());
        assertEquals(7L, offerBack.offered());
    }

    @Test
    void anIncoherentTagBecomesARefundableOffer() {
        DiceTable table = accepted();
        CompoundTag tag = table.toTag();
        // Un second joueur dont la mise ne correspond plus : le duel ne peut pas être « lancé ».
        tag.getList("seats", 10).getCompound(1).putLong("stake", 7L);
        DiceTable back = DiceTable.fromTag(tag);
        assertEquals(Phase.OFFER, back.phase());
        assertTrue(back.due(0), "l'offre est échue : le prochain tic rembourse");
        Round round = back.advance(0, T);
        assertTrue(round.refund());
        assertEquals(27L, round.paid());
        DiceTable empty = DiceTable.fromTag(new CompoundTag());
        assertEquals(Phase.IDLE, empty.phase());
    }

    @Test
    void settingTheBoundsKeepsThemConsistent() {
        DiceTable table = table();
        table.setLimits(5, 3);
        assertEquals(5L, table.min());
        assertEquals(5L, table.max());
        table.setLimits(0, 10);
        assertEquals(1L, table.min());
    }
}
