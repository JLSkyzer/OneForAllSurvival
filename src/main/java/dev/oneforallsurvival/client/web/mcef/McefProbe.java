package dev.oneforallsurvival.client.web.mcef;

import com.cinemamod.mcef.MCEF;

/** Seul accès de {@code WebAvailability} à MCEF ; appelé seulement une fois {@code isLoaded("mcef")} vérifié. */
public final class McefProbe {

    private McefProbe() {}

    /**
     * Démarre MCEF maintenant s'il ne l'est pas encore (il le fait seul en fin de chargement des ressources, une fois
     * Chromium présent). {@code MCEF.initialize()} rend faux, sans lever, si Chromium manque ou si CEF refuse.
     */
    public static boolean tryInitialize() {
        try {
            return MCEF.isInitialized() || MCEF.initialize();
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
    }

    public static boolean initialized() {
        try {
            return MCEF.isInitialized();
        } catch (LinkageError e) {
            return false;
        }
    }
}
