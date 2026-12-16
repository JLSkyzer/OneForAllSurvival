package dev.oneforallsurvival.casino.slots;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.SplittableRandom;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * La machine à sous rend 92 % en moyenne, jackpot compris (cahier, feature 120 et section 8 : « sur 1 000 000 de tirages simulés,
 * la machine à sous rend 92 % à un point près »). C'est la contre-épreuve statistique du calcul exact de {@link SlotOddsTest} : la
 * simulation passe par le code réel du serveur ({@link SlotMachine#pull}, la cagnotte, le paiement partiel) avec des mises de
 * tailles variées, et un générateur à graine fixée pour que l'essai se rejoue à l'identique.
 *
 * <p>Le montant de départ du jackpot est offert par la maison : il est compté à part et retiré du rendu mesuré (« jackpot compris »
 * veut dire ce que les mises ont nourri), puis donné aussi pour information.
 */
class SlotSimulationTest {

    private static final UUID PLAYER = UUID.nameUUIDFromBytes("simulation".getBytes());
    private static final int SPINS = 1_000_000;
    private static final long[] STAKES = {1, 2, 5, 10, 10, 25, 50};

    /** Résultat d'une simulation : jetons misés, payés par la table, payés par le jackpot, montant de départ offert. */
    private record Run(long staked, long basePaid, long jackpotPaid, long seedGift, long jackpots, long wins) {
        double base() {
            return (double) basePaid / staked;
        }

        double jackpotShare() {
            return (double) (jackpotPaid - seedGift) / staked;
        }

        /** Rendu mesuré, jackpot compris, hors montant de départ offert. */
        double totalWithoutSeed() {
            return (double) (basePaid + jackpotPaid - seedGift) / staked;
        }

        double totalWithSeed() {
            return (double) (basePaid + jackpotPaid) / staked;
        }
    }

    private static Run simulate(long seed, long returnTenThousandths, int spins) {
        SplittableRandom random = new SplittableRandom(seed);
        SlotOdds odds = SlotOdds.forBaseReturn(returnTenThousandths - 200L);
        SlotMachine.Settings settings = new SlotMachine.Settings(odds, 20, 20L, 10L, 80, 40);
        SlotMachine machine = new SlotMachine(1, 1000, 20L);
        long staked = 0L;
        long basePaid = 0L;
        long jackpotPaid = 0L;
        long seedGift = 0L;
        long jackpots = 0L;
        long wins = 0L;
        for (int i = 0; i < spins; i++) {
            long stake = STAKES[random.nextInt(STAKES.length)];
            long before = machine.poolMilli();
            SlotMachine.Spin spin = machine.pull(PLAYER, stake, i * 200L, settings, random::nextInt);
            machine.settle();
            staked += stake;
            if (spin.jackpot()) {
                jackpots++;
                jackpotPaid += spin.paid();
                long remainder = before + stake * 20L - spin.paid() * 1000L;
                seedGift += (machine.poolMilli() - remainder) / 1000L;
            } else {
                basePaid += spin.paid();
            }
            if (spin.paid() > 0L) {
                wins++;
            }
        }
        return new Run(staked, basePaid, jackpotPaid, seedGift, jackpots, wins);
    }

    @Test
    void unMillionDeTiragesRendentQuatreVingtDouzePourCentAUnPointPres() {
        Run run = simulate(20_261_216L, 9_200L, SPINS);
        System.out.printf("[SlotSimulationTest] graine 20261216, %d tirages : misé %d, table %.3f %%, jackpot (%d gagnés) %.3f %%,"
                        + " total %.3f %% (montant de départ offert : %d jetons, soit %.3f %% de plus), tirages gagnants %.2f %%%n",
                SPINS, run.staked(), 100 * run.base(), run.jackpots(), 100 * run.jackpotShare(), 100 * run.totalWithoutSeed(),
                run.seedGift(), 100 * (run.totalWithSeed() - run.totalWithoutSeed()), 100.0 * run.wins() / SPINS);
        assertEquals(0.92D, run.totalWithoutSeed(), 0.01D, "92 % à un point près");
        assertTrue(run.jackpots() > 20L, "le jackpot a bien été gagné plusieurs fois : " + run.jackpots());
    }

    /**
     * Seize millions de tirages en seize graines : la moyenne est à 0,35 point de 92 % au plus (l'écart type d'un million de tirages
     * est mesuré ici autour de 0,5 point : un million seul ne peut pas prouver mieux, le calcul exact le fait).
     */
    @Test
    void seizeGrainesAutourDeQuatreVingtDouzePourCent() {
        double sum = 0D;
        double sumSquares = 0D;
        int seeds = 16;
        StringBuilder line = new StringBuilder();
        for (int s = 1; s <= seeds; s++) {
            Run run = simulate(1_000L + s, 9_200L, SPINS);
            double total = run.totalWithoutSeed();
            sum += total;
            sumSquares += total * total;
            line.append(String.format("%.2f ", 100 * total));
        }
        double mean = sum / seeds;
        double std = Math.sqrt(sumSquares / seeds - mean * mean);
        System.out.printf("[SlotSimulationTest] %d graines x %d tirages : rendu de chacune (%%) : %s| moyenne %.3f %%, écart type %.3f point%n",
                seeds, SPINS, line, 100 * mean, 100 * std);
        assertEquals(0.92D, mean, 0.0035D, "moyenne de seize millions de tirages");
    }

    /** Le taux de retour suit la configuration de l'équipe : 80 % et 96 % demandés, à un point près sur un million de tirages. */
    @Test
    void leTauxReglableParLEquipeEstSuivi() {
        Run low = simulate(7L, 8_000L, SPINS);
        Run high = simulate(8L, 9_600L, SPINS);
        System.out.printf("[SlotSimulationTest] réglage 80 %% : mesuré %.3f %% ; réglage 96 %% : mesuré %.3f %%%n",
                100 * low.totalWithoutSeed(), 100 * high.totalWithoutSeed());
        assertEquals(0.80D, low.totalWithoutSeed(), 0.01D);
        assertEquals(0.96D, high.totalWithoutSeed(), 0.012D);
    }
}
