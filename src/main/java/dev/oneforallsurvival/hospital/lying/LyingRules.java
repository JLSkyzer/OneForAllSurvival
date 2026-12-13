package dev.oneforallsurvival.hospital.lying;

/** Les règles pures de l'état « allongé » (lot M5, tâche 3) : quand le joueur quitte la table, ou le lit. */
public final class LyingRules {

    private LyingRules() {}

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
