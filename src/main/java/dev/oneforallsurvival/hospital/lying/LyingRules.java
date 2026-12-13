package dev.oneforallsurvival.hospital.lying;

/** Les règles pures de l'état « allongé » (lot M5, tâche 3) : quand le joueur quitte la table, ou le lit. */
public final class LyingRules {

    /** Du milieu du lit à l'oreiller, et de la hauteur d'un œil couché à celle d'une tête posée dessus (en blocs). */
    private static final double PILLOW_REACH = 0.85;
    private static final double PILLOW_DROP = 0.1;

    private LyingRules() {}

    /**
     * De combien déplacer la vue à la première personne d'un patient alité pour qu'il regarde depuis l'oreiller et non
     * depuis le milieu du lit : {@code yaw} est le cap du serveur (du côté des pieds), la tête est à l'opposé.
     */
    public static double[] pillowOffset(float yaw) {
        double head = Math.toRadians(yaw + 180.0);
        return new double[] {-Math.sin(head) * PILLOW_REACH, -PILLOW_DROP, Math.cos(head) * PILLOW_REACH};
    }

    /**
     * Le joueur allongé peut-il se relever (ou est-il relevé de force) ? Trop loin de son point d'ancrage (poussé,
     * téléporté), il est libéré quoi qu'il en soit ; sinon il se relève en s'accroupissant, sauf sous anesthésie.
     */
    public static boolean mayLeave(boolean sneaking, boolean anaesthetised, double distance, double maxDistance) {
        return distance > maxDistance || (sneaking && !anaesthetised);
    }

    /**
     * Ce client doit-il refuser (ou refermer) cet écran ? Sous anesthésie, oui pour tout écran de conteneur (l'inventaire
     * du joueur, l'inventaire créatif, un coffre) et pour les écrans du mod ; le chat, la pause et les options restent.
     */
    public static boolean hidesScreen(boolean anaesthetised, boolean containerScreen, String screenClass) {
        return anaesthetised && (containerScreen || screenClass.startsWith("dev.oneforallsurvival."));
    }
}
