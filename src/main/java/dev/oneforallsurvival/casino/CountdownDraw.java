package dev.oneforallsurvival.casino;

import java.util.Random;

/**
 * Le délai avant le départ automatique d'une table de jeu (roulette, blackjack) : tiré au hasard entre deux bornes en
 * secondes, à la première mise. Sans Minecraft (JUnit). Le hasard ne décide ici que de l'instant du départ, jamais d'un gain.
 */
public final class CountdownDraw {

    private CountdownDraw() {}

    /** Un délai en tics dans [min, max] secondes, bornes comprises ; un maximum sous le minimum vaut le minimum. */
    public static long ticks(int minSeconds, int maxSeconds, Random random) {
        long low = Math.max(1, minSeconds) * 20L;
        long high = Math.max(low, Math.max(1, maxSeconds) * 20L);
        return low + random.nextInt((int) (high - low) + 1);
    }
}
