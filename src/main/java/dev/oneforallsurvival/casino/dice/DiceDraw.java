package dev.oneforallsurvival.casino.dice;

import java.security.SecureRandom;
import java.util.function.IntUnaryOperator;

/**
 * Le tirage d'un dé (cahier du casino, §3) : tiré par le serveur, avec un générateur aléatoire sûr, au moment où le joueur lance,
 * avant toute animation. Le jeu des joueurs ne reçoit que de quoi dessiner. Le générateur est injectable pour les essais (une
 * fonction « un entier de 0 inclus à la borne exclue ») : seul le code du serveur peut le remplacer. Tout dé tiré passe par
 * {@link #nextFace()} : c'est l'endroit où le lot de la triche des jeux (C8) se branchera.
 */
public final class DiceDraw {

    private static final SecureRandom SECURE = new SecureRandom();
    private static final IntUnaryOperator DEFAULT = SECURE::nextInt;

    private static volatile IntUnaryOperator source = DEFAULT;

    private DiceDraw() {}

    /** Une face de 1 à 6, chacune avec la même chance. */
    public static int nextFace() {
        return draw(source);
    }

    /** Un entier de 0 à la borne exclue, du même générateur (la triche des jeux tire avec lui). */
    public static int nextInt(int bound) {
        return source.applyAsInt(bound);
    }

    /** Une face de 1 à 6 tirée avec ce générateur (pour les essais). */
    public static int draw(IntUnaryOperator random) {
        return 1 + random.applyAsInt(DiceRules.FACES);
    }

    /** Remplace le générateur (essais du serveur) ; {@code null} remet le générateur sûr. */
    public static void useSource(IntUnaryOperator replacement) {
        source = replacement == null ? DEFAULT : replacement;
    }
}
