package dev.oneforallsurvival.casino.roulette;

import java.security.SecureRandom;
import java.util.function.IntUnaryOperator;

/**
 * Le tirage du numéro (cahier du casino, §3) : tiré par le serveur, avec un générateur aléatoire sûr, au moment du lancer,
 * avant toute animation. Le jeu des joueurs ne reçoit que de quoi le dessiner. Le générateur est injectable pour les essais
 * (une fonction « un entier de 0 inclus à la borne exclue ») : seul le code du serveur peut le remplacer.
 */
public final class RouletteDraw {

    private static final SecureRandom SECURE = new SecureRandom();
    private static final IntUnaryOperator DEFAULT = SECURE::nextInt;

    private static volatile IntUnaryOperator source = DEFAULT;

    private RouletteDraw() {}

    /** Un numéro de 0 à 36, chacun avec la même chance. */
    public static int next() {
        return draw(source);
    }

    /** La graine du dessin d'un lancer (vitesse de départ, tours, chocs) : elle n'influe pas sur le numéro. */
    public static int nextSeed() {
        return SECURE.nextInt();
    }

    /** Un entier de 0 à la borne exclue, du même générateur (la triche des jeux tire avec lui). */
    public static int nextInt(int bound) {
        return source.applyAsInt(bound);
    }

    /** Un numéro de 0 à 36 tiré avec ce générateur (pour les essais). */
    public static int draw(IntUnaryOperator random) {
        return random.applyAsInt(RouletteBet.NUMBERS);
    }

    /** Remplace le générateur (essais du serveur) ; {@code null} remet le générateur sûr. */
    public static void useSource(IntUnaryOperator replacement) {
        source = replacement == null ? DEFAULT : replacement;
    }
}
