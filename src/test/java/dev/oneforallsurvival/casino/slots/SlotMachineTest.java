package dev.oneforallsurvival.casino.slots;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;
import java.util.UUID;
import java.util.function.IntUnaryOperator;
import org.junit.jupiter.api.Test;

/** L'état d'une machine à sous : la mise, la cagnotte qui grossit, le tirage, le paiement et la sauvegarde. */
class SlotMachineTest {

    private static final UUID PLAYER = UUID.nameUUIDFromBytes("joueur".getBytes());
    private static final SlotOdds ODDS = SlotOdds.withFiller(1434);

    private static SlotMachine.Settings settings(long seed, long fullStake) {
        return new SlotMachine.Settings(ODDS, 20, seed, fullStake, 80, 40);
    }

    /** Un générateur qui rend d'abord ces jets puis des zéros : on choisit les symboles tirés. */
    private static IntUnaryOperator script(int... rolls) {
        int[] i = {0};
        return bound -> i[0] < rolls.length ? rolls[i[0]++] % bound : 0;
    }

    /** Le jet qui fait tomber ce symbole sur un rouleau. */
    private static int roll(SlotSymbol symbol) {
        int cursor = 0;
        for (SlotSymbol s : SlotSymbol.values()) {
            if (s == symbol) {
                return cursor;
            }
            cursor += ODDS.weight(s);
        }
        throw new IllegalStateException();
    }

    private static IntUnaryOperator triple(SlotSymbol a, SlotSymbol b, SlotSymbol c) {
        // trois jets de symbole, puis trois jets de case de bande (zéro)
        return script(roll(a), roll(b), roll(c), 0, 0, 0);
    }

    @Test
    void uneMachineNeuveCommenceAuMontantDeDepart() {
        SlotMachine machine = new SlotMachine(1, 100, 20);
        assertEquals(20L, machine.poolUnits());
        assertEquals(SlotMachine.Phase.IDLE, machine.phase());
        assertEquals(1L, machine.min());
        assertEquals(100L, machine.max());
    }

    @Test
    void laMiseDoitEtreDansLesBornesEtLaMachineLibre() {
        SlotMachine machine = new SlotMachine(2, 50, 0);
        assertEquals(SlotMachine.Placement.BELOW_MIN, machine.check(1));
        assertEquals(SlotMachine.Placement.OK, machine.check(2));
        assertEquals(SlotMachine.Placement.OK, machine.check(50));
        assertEquals(SlotMachine.Placement.ABOVE_MAX, machine.check(51));
        assertNull(machine.pull(PLAYER, 1, 0L, settings(0, 10), new Random(1)::nextInt), "mise trop basse : rien ne tourne");
        assertEquals(SlotMachine.Phase.IDLE, machine.phase());
        assertNotNull(machine.pull(PLAYER, 10, 0L, settings(0, 10), new Random(1)::nextInt));
        assertEquals(SlotMachine.Placement.BUSY, machine.check(10));
        assertNull(machine.pull(PLAYER, 10, 5L, settings(0, 10), new Random(1)::nextInt), "une machine qui tourne refuse");
    }

    @Test
    void chaqueMiseNourritLaCagnotteDeDeuxPourCent() {
        SlotMachine machine = new SlotMachine(1, 1000, 0);
        // tour perdant : prune prune prune
        SlotMachine.Spin spin = machine.pull(PLAYER, 100, 0L, settings(0, 10), triple(SlotSymbol.PLUM, SlotSymbol.PLUM,
                SlotSymbol.PLUM));
        assertEquals(0L, spin.paid());
        assertEquals(2_000L, machine.poolMilli(), "2 % de 100 jetons = 2 jetons = 2 000 millièmes");
        assertEquals(2L, machine.poolUnits());
        machine.settle();
        machine.pull(PLAYER, 1, 100L, settings(0, 10), triple(SlotSymbol.PLUM, SlotSymbol.PLUM, SlotSymbol.PLUM));
        assertEquals(2_020L, machine.poolMilli(), "une petite mise ne perd pas ses 2 % : 20 millièmes de jeton");
        assertEquals(2L, machine.poolUnits(), "affichée en jetons entiers");
    }

    @Test
    void leMultipleDeLaTablePayeLaMiseFoisLeMultiple() {
        SlotMachine machine = new SlotMachine(1, 1000, 0);
        SlotMachine.Spin spin = machine.pull(PLAYER, 7, 0L, settings(0, 10), triple(SlotSymbol.BAR, SlotSymbol.BAR,
                SlotSymbol.BAR));
        assertEquals(80, spin.multiple());
        assertEquals(7L * 80L, spin.paid());
        assertFalse(spin.jackpot());
        assertEquals(SlotSymbol.BAR, spin.symbols()[0]);
        for (int reel = 0; reel < 3; reel++) {
            assertEquals(SlotSymbol.BAR, SlotReels.symbolAt(spin.stops()[reel]), "la case d'arrêt montre le symbole tiré");
        }
    }

    @Test
    void troisDiamantsPaientToutLaCagnotteAUneMiseEntiere() {
        SlotMachine machine = new SlotMachine(1, 1000, 20);
        // la cagnotte monte a 20 + 2 % de 1000 = 40 jetons, puis part en entier (mise >= 10)
        SlotMachine.Spin spin = machine.pull(PLAYER, 1000, 0L, settings(20, 10), triple(SlotSymbol.DIAMOND,
                SlotSymbol.DIAMOND, SlotSymbol.DIAMOND));
        assertTrue(spin.jackpot());
        assertEquals(40L, spin.paid());
        assertEquals(20L, machine.poolUnits(), "la cagnotte repart du montant de départ");
    }

    @Test
    void uneMisePlusPetiteQueLaMiseEntiereGagneSaPartProportionnelle() {
        SlotMachine machine = new SlotMachine(1, 1000, 0);
        machine.pull(PLAYER, 500, 0L, settings(0, 10), triple(SlotSymbol.PLUM, SlotSymbol.PLUM, SlotSymbol.PLUM));
        machine.settle();
        long before = machine.poolMilli(); // 500 x 20 = 10 000 millièmes = 10 jetons
        assertEquals(10_000L, before);
        // mise de 5 (la moitie de la mise entiere de 10) : contribution 100 millièmes -> cagnotte 10 100 ; gagne la moitié
        SlotMachine.Spin spin = machine.pull(PLAYER, 5, 10L, settings(0, 10), triple(SlotSymbol.DIAMOND, SlotSymbol.DIAMOND,
                SlotSymbol.DIAMOND));
        assertTrue(spin.jackpot());
        assertEquals(5L, spin.paid(), "la moitié de 10,1 jetons, arrondie au jeton inférieur");
        assertEquals(10_100L - 5_000L, machine.poolMilli(), "le reste de la cagnotte y reste");
    }

    @Test
    void laCagnotteNeDescendJamaisSousLeMontantDeDepart() {
        SlotMachine machine = new SlotMachine(1, 1000, 50);
        machine.pull(PLAYER, 10, 0L, settings(50, 10), triple(SlotSymbol.DIAMOND, SlotSymbol.DIAMOND, SlotSymbol.DIAMOND));
        assertTrue(machine.poolMilli() >= 50_000L, "au moins le montant de départ : " + machine.poolMilli());
    }

    @Test
    void leTourFiniAPayerSeulementApresLaFinDeLAffichage() {
        SlotMachine machine = new SlotMachine(1, 100, 0);
        SlotMachine.Spin spin = machine.pull(PLAYER, 5, 100L, settings(0, 10), triple(SlotSymbol.CHERRY, SlotSymbol.PLUM,
                SlotSymbol.PLUM));
        assertEquals(100L + 80L + 40L, spin.settleAt());
        assertFalse(machine.settleDue(219L));
        assertTrue(machine.settleDue(220L));
        SlotMachine.Settlement done = machine.settle();
        assertNotNull(done);
        assertEquals(5L, done.staked());
        assertEquals(5L, done.paid(), "une cerise rend la mise");
        assertEquals(SlotMachine.Phase.IDLE, machine.phase());
        assertNull(machine.settle(), "on ne paie pas deux fois");
        assertEquals(spin.stops()[0], machine.lastStops()[0], "les rouleaux restent sur leurs cases");
    }

    @Test
    void unTourEnCoursSurvitAUneSauvegarde() {
        SlotMachine machine = new SlotMachine(2, 80, 20);
        SlotMachine.Spin spin = machine.pull(PLAYER, 30, 1234L, settings(20, 10), triple(SlotSymbol.SEVEN, SlotSymbol.SEVEN,
                SlotSymbol.SEVEN));
        SlotMachine back = SlotMachine.fromTag(machine.toTag(), 1, 100, 20);
        assertEquals(machine.poolMilli(), back.poolMilli());
        assertEquals(2L, back.min());
        assertEquals(80L, back.max());
        assertEquals(SlotMachine.Phase.SPINNING, back.phase());
        SlotMachine.Spin same = back.spin();
        assertEquals(PLAYER, same.player());
        assertEquals(30L, same.stake());
        assertEquals(spin.paid(), same.paid());
        assertEquals(30L * 200L, same.paid());
        assertEquals(spin.settleAt(), same.settleAt());
        assertEquals(java.util.Arrays.toString(spin.stops()), java.util.Arrays.toString(same.stops()));
        assertEquals(java.util.Arrays.toString(spin.symbols()), java.util.Arrays.toString(same.symbols()));
        SlotMachine.Settlement done = back.settle();
        assertEquals(6_000L, done.paid(), "le tour est payé après le redémarrage");
    }

    @Test
    void uneMachineAuRepos_SurvitAUneSauvegardeAvecSesCases() {
        SlotMachine machine = new SlotMachine(1, 100, 20);
        machine.pull(PLAYER, 10, 0L, settings(20, 10), triple(SlotSymbol.BELL, SlotSymbol.LEMON, SlotSymbol.PLUM));
        SlotMachine.Spin spin = machine.spin();
        machine.settle();
        SlotMachine back = SlotMachine.fromTag(machine.toTag(), 1, 100, 20);
        assertEquals(SlotMachine.Phase.IDLE, back.phase());
        assertEquals(java.util.Arrays.toString(spin.stops()), java.util.Arrays.toString(back.lastStops()));
        assertEquals(machine.poolMilli(), back.poolMilli());
    }

    /** La cagnotte ne se perd ni ne se crée : tout ce qui y entre sort au jackpot, au montant de départ près. */
    @Test
    void laCagnotteEstConserveeSurUneLongueSerie() {
        Random random = new Random(11);
        SlotOdds likely = SlotOdds.withFiller(0); // le jackpot revient souvent : beaucoup de paiements partiels
        SlotMachine machine = new SlotMachine(1, 1000, 5);
        SlotMachine.Settings settings = new SlotMachine.Settings(likely, 20, 5, 10, 80, 40);
        long contributions = 0L;
        long jackpotPaidMilli = 0L;
        long topUps = 0L;
        long jackpots = 0L;
        for (int i = 0; i < 200_000; i++) {
            long stake = 1 + random.nextInt(40);
            long before = machine.poolMilli();
            SlotMachine.Spin spin = machine.pull(PLAYER, stake, i * 200L, settings, random::nextInt);
            machine.settle();
            contributions += stake * 20L;
            if (spin.jackpot()) {
                jackpots++;
                jackpotPaidMilli += spin.paid() * 1000L;
                long remainder = before + stake * 20L - spin.paid() * 1000L;
                topUps += machine.poolMilli() - remainder;
            } else {
                assertEquals(before + stake * 20L, machine.poolMilli(), "hors jackpot la cagnotte ne fait que grossir");
            }
        }
        assertTrue(jackpots > 10, "assez de jackpots pour que l'essai compte : " + jackpots);
        assertEquals(5_000L + contributions + topUps - jackpotPaidMilli, machine.poolMilli(),
                "départ + mises versées + compléments du montant de départ - jackpots payés = cagnotte");
        assertTrue(topUps >= 0L);
    }
}
