package dev.oneforallsurvival.phone.client.camera;

/**
 * La cadence d'une prise d'images, règle pure : une image est due toutes les {@code 1000 / fps} ms, jamais deux à la fois
 * (une prise en cours bloque la suivante) et jamais en rafale pour rattraper un retard (la suivante est due un intervalle
 * après le <b>départ</b> de la précédente). Le temps est donné.
 */
public final class FramePacer {

    private final long intervalMillis;
    private long next = Long.MIN_VALUE;
    private boolean busy;

    public FramePacer(int fps) {
        this.intervalMillis = 1000L / Math.max(1, fps);
    }

    public long intervalMillis() {
        return intervalMillis;
    }

    /** Une image est-elle due à cet instant ? */
    public boolean due(long nowMillis) {
        return !busy && (next == Long.MIN_VALUE || nowMillis >= next || nowMillis < next - 10 * intervalMillis);
    }

    /** La prise part : la suivante est due un intervalle plus tard, et aucune autre ne part d'ici là. */
    public void started(long nowMillis) {
        busy = true;
        next = nowMillis + intervalMillis;
    }

    /** La prise est revenue (réussie ou non). */
    public void finished() {
        busy = false;
    }

    public boolean busy() {
        return busy;
    }

    public void reset() {
        busy = false;
        next = Long.MIN_VALUE;
    }
}
