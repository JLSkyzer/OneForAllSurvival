package dev.oneforallsurvival.casino.dice;

/**
 * Les règles pures du duel de dés (cahier du casino, feature 119) : deux dés à six faces par joueur, le plus grand total gagne le
 * pot, le casino prend une commission sur le pot. Tout est en unités de jeton, sans le monde (JUnit).
 */
public final class DiceRules {

    public static final int FACES = 6;
    /** Tics que dure le roulé des dés sur la table : le client les fait tomber sur les faces tirées au bout de ce temps. */
    public static final int ROLL_TICKS = 36;

    private DiceRules() {}

    public static boolean validFace(int face) {
        return face >= 1 && face <= FACES;
    }

    /** Le total d'un lancer de deux dés. */
    public static int total(int first, int second) {
        return first + second;
    }

    /** Un pourcentage de commission admis : de 0 à 100. */
    public static int clampPercent(int percent) {
        return Math.max(0, Math.min(100, percent));
    }

    /**
     * La commission du casino sur un pot : {@code pot x pourcentage / 100}, arrondie à l'unité de jeton inférieure (un jeton ne se
     * coupe pas). Un petit pot (moins de 20 jetons à 5 %) ne paie donc pas de commission : décision de l'agent, le gérant règle la
     * mise minimale et le pourcentage.
     */
    public static long commission(long pot, int percent) {
        if (pot <= 0L) {
            return 0L;
        }
        return Math.multiplyExact(pot, (long) clampPercent(percent)) / 100L;
    }

    /** Ce que reçoit le gagnant : le pot moins la commission. */
    public static long prize(long pot, int percent) {
        return pot - commission(pot, percent);
    }

    /** Plus grand total : 1 si le premier gagne, -1 si le second gagne, 0 en cas d'égalité (on relance). */
    public static int compare(int firstTotal, int secondTotal) {
        return Integer.compare(firstTotal, secondTotal);
    }
}
