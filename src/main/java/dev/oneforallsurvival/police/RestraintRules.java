package dev.oneforallsurvival.police;

/**
 * La règle commune des contraintes du policier, sans le jeu : ce qu'un joueur libre, étourdi ou menotté a le droit de
 * faire de ses mains. Une seule table sert l'étourdi (matraque) et le menotté ; {@link PoliceRestraints} la branche sur
 * les événements du serveur. Elle dit aussi ce que la police n'a pas le droit de faire à un joueur à terre.
 */
public final class RestraintRules {

    /** Le degré de contrainte d'un joueur. Le menotté l'emporte sur l'étourdi. */
    public enum Level { FREE, STUNNED, CUFFED }

    /** Les gestes que la contrainte peut refuser. */
    public enum Gesture { USE_ITEM, ATTACK, PLACE, BREAK, OPEN_SCREEN, DROP, SWAP_HANDS, SPRINT }

    /** Lenteur de l'étourdi : sa vitesse de marche perd 80 % (modificateur multiplicatif). */
    public static final double STUNNED_SLOWNESS = 0.8;
    /** Lenteur du menotté : sa vitesse de marche perd 60 %. */
    public static final double CUFFED_SLOWNESS = 0.6;

    private RestraintRules() {}

    /** Le geste est-il permis à ce niveau ? Étourdi : ni usage d'objet, ni coup, ni sprint. Menotté : aucun des huit. */
    public static boolean may(Level level, Gesture gesture) {
        return switch (level) {
            case FREE -> true;
            case STUNNED -> gesture != Gesture.USE_ITEM && gesture != Gesture.ATTACK && gesture != Gesture.SPRINT;
            case CUFFED -> false;
        };
    }

    /** Le niveau d'un joueur : menotté avant étourdi, étourdi avant libre. */
    public static Level levelOf(boolean cuffed, boolean stunned) {
        return cuffed ? Level.CUFFED : stunned ? Level.STUNNED : Level.FREE;
    }

    /** La part de vitesse de marche que le niveau retire (0 libre). */
    public static double slowness(Level level) {
        return switch (level) {
            case FREE -> 0.0;
            case STUNNED -> STUNNED_SLOWNESS;
            case CUFFED -> CUFFED_SLOWNESS;
        };
    }

    /**
     * La police n'a aucun geste sur un joueur à terre (menotter, escorter, fouiller, matraquer) : seul le médecin en a.
     * Décision prudente du lot P1, à confirmer par Killian (voir {@code docs/verifications/lot-p1.md}).
     */
    public static boolean policeMayAct(boolean targetDowned) {
        return !targetDowned;
    }

    /** Un menotté mis à terre est libéré aussitôt : le médecin doit pouvoir le soigner. */
    public static boolean releasesWhenDowned(Level level, boolean downed) {
        return downed && level == Level.CUFFED;
    }
}
