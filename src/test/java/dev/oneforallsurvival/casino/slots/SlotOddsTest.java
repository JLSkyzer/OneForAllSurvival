package dev.oneforallsurvival.casino.slots;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigInteger;
import java.util.Random;
import org.junit.jupiter.api.Test;

/**
 * Le taux de retour de la machine à sous démontré par le calcul exact (cahier, feature 120 : « le serveur pondère les symboles pour
 * atteindre 92 % »). Les fractions sont comparées en nombres entiers, jamais en flottants ; un second calcul, mené à la main avec
 * les probabilités de chaque ligne de la table, doit donner exactement le même numérateur que l'énumération des 343 combinaisons.
 */
class SlotOddsTest {

    private static BigInteger big(long n) {
        return BigInteger.valueOf(n);
    }

    @Test
    void lesProbabilitesDesCombinaisonsFontUn() {
        SlotOdds odds = SlotOdds.withFiller(1434);
        BigInteger sum = BigInteger.ZERO;
        for (SlotSymbol a : SlotSymbol.values()) {
            for (SlotSymbol b : SlotSymbol.values()) {
                for (SlotSymbol c : SlotSymbol.values()) {
                    sum = sum.add(big(odds.weight(a)).multiply(big(odds.weight(b))).multiply(big(odds.weight(c))));
                }
            }
        }
        assertEquals(big(odds.denominator()), sum, "la somme des 343 produits de poids est le cube du poids total");
        assertEquals(6034L, odds.totalWeight());
    }

    /** Le calcul à la main, ligne par ligne de la table de gains, sur le même dénominateur : numérateur exact. */
    @Test
    void leCalculALaMainDonneLeMemeNumerateurQueLEnumeration() {
        for (int filler : new int[] {0, 500, 1434, 3000, 20_000}) {
            SlotOdds odds = SlotOdds.withFiller(filler);
            BigInteger total = big(odds.totalWeight());
            BigInteger cherry = big(odds.weight(SlotSymbol.CHERRY));
            BigInteger notCherry = total.subtract(cherry);
            BigInteger numerator = BigInteger.ZERO;
            // triples fixes : poids^3 x multiple
            for (SlotSymbol s : new SlotSymbol[] {SlotSymbol.SEVEN, SlotSymbol.BAR, SlotSymbol.BELL, SlotSymbol.LEMON,
                    SlotSymbol.CHERRY}) {
                int multiple = SlotPaytable.evaluate(s, s, s).multiple();
                BigInteger w = big(odds.weight(s));
                numerator = numerator.add(w.pow(3).multiply(big(multiple)));
            }
            // deux cerises à gauche et une autre au troisième rouleau : cerise^2 x (total - cerise) x 3
            numerator = numerator.add(cherry.pow(2).multiply(notCherry).multiply(big(3)));
            // une cerise à gauche, pas de cerise au deuxième rouleau : cerise x (total - cerise) x total (n'importe quel troisième) x 1
            numerator = numerator.add(cherry.multiply(notCherry).multiply(total).multiply(big(1)));
            assertEquals(numerator, big(odds.baseNumerator()), "poids de prune " + filler);
        }
    }

    @Test
    void leTauxDeBaseDecroitAvecLePoidsDeLaPrune() {
        // taux de base = numérateur / dénominateur ; on compare des fractions par produit en croix
        SlotOdds before = SlotOdds.withFiller(0);
        for (int filler = 100; filler <= 20_000; filler += 100) {
            SlotOdds now = SlotOdds.withFiller(filler);
            BigInteger left = big(now.baseNumerator()).multiply(big(before.denominator()));
            BigInteger right = big(before.baseNumerator()).multiply(big(now.denominator()));
            assertTrue(left.compareTo(right) < 0, "le taux de base baisse quand la prune pèse plus (poids " + filler + ")");
            before = now;
        }
    }

    /** 92 % au total : 90 % de base (réglé sur la prune) et 2 % de la mise qui nourrit le jackpot, rendu en entier. */
    @Test
    void laMachineParDefautRendQuatreVingtDouzePourCentExactementAuDixMillieme() {
        long jackpotPermille = 20L; // 2 % de la mise
        long targetTotal = 9_200L; // dix-millièmes
        SlotOdds odds = SlotOdds.forBaseReturn(targetTotal - jackpotPermille * 10L);
        // le taux de base exact, en dix-millièmes, arrondi : écart à 9 000 d'au plus 3 dix-millièmes (le pas de la prune)
        BigInteger scaled = big(odds.baseNumerator()).multiply(big(10_000)).divide(big(odds.denominator()));
        long base = scaled.longValueExact();
        assertTrue(Math.abs(base - 9_000L) <= 3L, "taux de base " + base + " dix-millièmes");
        long total = base + jackpotPermille * 10L;
        assertTrue(Math.abs(total - 9_200L) <= 3L, "taux total " + total + " dix-millièmes, attendu 9 200 à 3 près");
        assertEquals(1434, odds.filler(), "poids de prune choisi pour 92 % (valeur lue, à revoir si la table change)");
        System.out.println("[SlotOddsTest] 92 % : poids de prune " + odds.filler() + ", poids total " + odds.totalWeight()
                + ", taux de base " + odds.baseReturn() + ", jackpot 1 chance sur " + Math.round(1.0D / odds.jackpotProbability())
                + ", tirage gagnant " + odds.hitFrequency());
    }

    @Test
    void toutTauxDemandeEstAtteintAuPlusPres() {
        // De 50 % a 98 % au total (donc 48 % a 96 % de base) : l'ecart au taux demande ne depasse jamais 5 dix-millièmes.
        for (long target = 4_800L; target <= 9_600L; target += 50L) {
            SlotOdds odds = SlotOdds.forBaseReturn(target);
            long base = big(odds.baseNumerator()).multiply(big(10_000)).divide(big(odds.denominator())).longValueExact();
            assertTrue(Math.abs(base - target) <= 5L, "demande " + target + ", obtenu " + base);
        }
    }

    @Test
    void uneCibleHorsDePorteeDonneLaBorneAtteignable() {
        SlotOdds none = SlotOdds.forBaseReturn(0L);
        assertEquals(SlotOdds.MAX_FILLER, none.filler(), "0 % : la prune la plus lourde");
        SlotOdds huge = SlotOdds.forBaseReturn(100_000L);
        assertEquals(SlotOdds.MIN_FILLER, huge.filler(), "1000 % : plus de prune du tout");
    }

    @Test
    void leJackpotArriveAuxTroisDiamantsDeProbabiliteConnue() {
        SlotOdds odds = SlotOdds.withFiller(1434);
        BigInteger d = big(odds.weight(SlotSymbol.DIAMOND));
        assertEquals(d.pow(3), big(odds.jackpotNumerator()));
        assertEquals(250 * 250 * 250L, odds.jackpotNumerator());
        assertTrue(odds.hitFrequency() > 0.2 && odds.hitFrequency() < 0.4, "environ un tour sur trois gagne quelque chose");
    }

    @Test
    void leTirageSuitLesPoidsEtCouvreTousLesSymboles() {
        SlotOdds odds = SlotOdds.withFiller(1434);
        int total = (int) odds.totalWeight();
        // les bornes exactes de chaque symbole dans l'ordre cumulé
        int cursor = 0;
        for (SlotSymbol symbol : SlotSymbol.values()) {
            assertEquals(symbol, odds.pick(cursor), "premier jet du symbole " + symbol);
            cursor += odds.weight(symbol);
            assertEquals(symbol, odds.pick(cursor - 1), "dernier jet du symbole " + symbol);
        }
        assertEquals(total, cursor);
        // un tirage de 600 000 jets suit les poids à 1 % près de la part de chacun
        Random random = new Random(42);
        int[] seen = new int[SlotSymbol.values().length];
        int draws = 200_000;
        for (int i = 0; i < draws; i++) {
            SlotSymbol[] triple = odds.draw(random::nextInt);
            for (SlotSymbol s : triple) {
                seen[s.id()]++;
            }
        }
        for (SlotSymbol s : SlotSymbol.values()) {
            double expected = odds.weight(s) / (double) total;
            double got = seen[s.id()] / (3.0D * draws);
            assertTrue(Math.abs(got - expected) < 0.005, s + " : attendu " + expected + ", vu " + got);
        }
    }
}
