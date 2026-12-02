package dev.oneforallsurvival.phone.client.camera;

/**
 * L'état du viseur de l'appareil photo (lot T4, tâche 5), règle pure : le temps est donné par l'appelant, rien ne touche
 * au jeu. Un seul viseur à la fois ; il vit au plus {@value #MAX_MILLIS} ms (le serveur ferme la session au-delà) ; un
 * déclenchement est refusé pendant qu'une photo se prépare ou part, et trop près du précédent.
 */
public final class CameraMode {

    /** Durée du viseur : cinq minutes, comme la session que le serveur garde ouverte. */
    public static final long MAX_MILLIS = 5L * 60_000L;
    /** Deux déclenchements ne sont jamais plus proches que cela (le serveur freine aussi : 6 photos par minute). */
    public static final long MIN_GAP_MILLIS = 800L;

    /** Ce qui arrive à un appui sur le déclencheur. */
    public enum Shot { TAKEN, BUSY, TOO_SOON, INACTIVE }

    private boolean active;
    private int session;
    private boolean selfie;
    private long since;
    private long lastShot = Long.MIN_VALUE / 2;
    private boolean busy;

    /** Ouvre le viseur sur cette session ; faux s'il est déjà ouvert (un seul à la fois). */
    public boolean enter(int session, boolean selfie, long nowMillis) {
        if (active) {
            return false;
        }
        this.active = true;
        this.session = session;
        this.selfie = selfie;
        this.since = nowMillis;
        this.busy = false;
        return true;
    }

    /** Ferme le viseur (sans effet s'il est fermé). */
    public void exit() {
        active = false;
        busy = false;
    }

    public boolean active() {
        return active;
    }

    /** La session du téléphone que le viseur garde ouverte ; sans sens viseur fermé. */
    public int session() {
        return session;
    }

    public boolean selfie() {
        return selfie;
    }

    /** Bascule photo / selfie ; faux viseur fermé. */
    public boolean toggleSelfie() {
        if (!active) {
            return false;
        }
        selfie = !selfie;
        return true;
    }

    /** Le viseur a-t-il passé sa durée ? */
    public boolean expired(long nowMillis) {
        return active && nowMillis - since >= MAX_MILLIS;
    }

    /** Un appui sur le déclencheur : accepté, la photo se prépare jusqu'à {@link #done()}. */
    public Shot trigger(long nowMillis) {
        if (!active) {
            return Shot.INACTIVE;
        }
        if (busy) {
            return Shot.BUSY;
        }
        if (nowMillis - lastShot < MIN_GAP_MILLIS) {
            return Shot.TOO_SOON;
        }
        busy = true;
        lastShot = nowMillis;
        return Shot.TAKEN;
    }

    /** La photo est partie (ou a échoué) : le déclencheur se libère. */
    public void done() {
        busy = false;
    }

    public boolean busy() {
        return busy;
    }
}
