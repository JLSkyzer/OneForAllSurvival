package dev.oneforallsurvival.client.web;

import dev.oneforallsurvival.client.web.mcef.McefProbe;
import net.minecraftforge.fml.ModList;

/**
 * MCEF est-il là et prêt ? La classe de {@code client/web/mcef/} n'est touchée qu'après {@code isLoaded("mcef")}.
 * Propriété de développement {@code oneforallsurvival.web.forceFallback=true} : le navigateur est dit absent.
 */
public final class WebAvailability {

    private static final String FORCE_FALLBACK = "oneforallsurvival.web.forceFallback";

    private static final long RETRY_MS = 5000L;
    private static long lastAttempt = -RETRY_MS;

    private WebAvailability() {}

    public static boolean ready() {
        return failure() == null;
    }

    /**
     * Comme {@link #failure()}, après avoir tenté de démarrer MCEF s'il est chargé mais pas encore initialisé (au plus une
     * tentative toutes les {@value #RETRY_MS} ms). Appelé à l'ouverture d'un document, jamais à chaque image.
     */
    public static synchronized WebFailure ensureReady() {
        WebFailure f = failure();
        if (f == WebFailure.NOT_INITIALIZED) {
            long now = System.currentTimeMillis();
            if (now - lastAttempt >= RETRY_MS) {
                lastAttempt = now;
                McefProbe.tryInitialize();
                f = failure();
            }
        }
        return f;
    }

    /** {@code ABSENT}, {@code NOT_INITIALIZED}, ou {@code null} si le navigateur est prêt. */
    public static WebFailure failure() {
        if (Boolean.getBoolean(FORCE_FALLBACK) || !ModList.get().isLoaded("mcef")) {
            return WebFailure.ABSENT;
        }
        return McefProbe.initialized() ? null : WebFailure.NOT_INITIALIZED;
    }
}
